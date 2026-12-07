/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * A repeated discriminator key is rejected under every duplicate-key policy. The subtype is chosen by a scan-ahead
 * over the first occurrence, so accepting the document would leave the discriminator resolving to its first
 * occurrence while every other key resolves per policy.
 *
 * @author Brian Pontarelli
 */
public class PolyDuplicateDiscriminatorTest {

  private static ProcessorHarness.Result poly;

  @BeforeClass
  public void compileOnce() throws Exception {
    poly = ProcessorHarness.compile("poly");
    assertTrue(poly.success(), poly.diagnostics().toString());
  }

  private static Object config(URLClassLoader loader, String policyName) throws Exception {
    Class<?> configClass = loader.loadClass("demo.poly.json.JSONParserConfig");
    Class<?> policyClass = loader.loadClass("demo.poly.json.DuplicateKeyPolicy");
    Object policy = Arrays.stream(policyClass.getEnumConstants())
                          .filter(c -> c.toString().equals(policyName))
                          .findFirst()
                          .orElseThrow();
    Object builder = configClass.getMethod("builder").invoke(null);
    builder = builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, policy);
    return builder.getClass().getMethod("build").invoke(builder);
  }

  private static Object parse(URLClassLoader loader, String json, String policyName) throws Throwable {
    Class<?> configClass = loader.loadClass("demo.poly.json.JSONParserConfig");
    Method fromJSON = loader.loadClass("demo.internal.OwnerJSON").getMethod("fromJSON", String.class, configClass);
    try {
      return fromJSON.invoke(null, json, config(loader, policyName));
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  @DataProvider
  public Object[][] policies() {
    return new Object[][]{{"KEEP_FIRST"}, {"KEEP_LAST"}, {"REJECT"}};
  }

  @Test(dataProvider = "policies")
  public void repeatedDiscriminatorRejected(String policy) throws Exception {
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "petType": "Dog",
              "petType": "kitty",
              "name": "Rex",
              "packSize": 3
            }
          }""";
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, json, policy));
      assertTrue(thrown.getMessage().contains("Duplicate discriminator key [petType]"), thrown.getMessage());
    }
  }

  @Test(dataProvider = "policies")
  public void repeatedDiscriminatorRejectedEvenWhenBothOccurrencesAgree(String policy) throws Exception {
    // Agreeing values still resolve to one occurrence and discard the other, which is the disagreement this
    // rejection exists to remove; there is no reading under which the second occurrence is meaningful.
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "petType": "Dog",
              "petType": "Dog",
              "name": "Rex",
              "packSize": 3
            }
          }""";
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, json, policy));
      assertTrue(thrown.getMessage().contains("Duplicate discriminator key [petType]"), thrown.getMessage());
    }
  }

  @Test(dataProvider = "policies")
  public void singleDiscriminatorStillBinds(String policy) throws Throwable {
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "petType": "Dog",
              "name": "Rex",
              "packSize": 3
            }
          }""";
      assertEquals(parse(loader, json, policy).toString(), "Owner[name=Sam, pet=Dog[name=Rex, packSize=3]]");
    }
  }

  @Test(dataProvider = "policies")
  public void discriminatorRepeatedInASiblingObjectIsNotADuplicate(String policy) throws Throwable {
    // The seen flag is per object body, so each element of a polymorphic list carries its own discriminator.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> configClass = loader.loadClass("demo.poly.json.JSONParserConfig");
      Method fromJSON = loader.loadClass("demo.internal.KennelJSON").getMethod("fromJSON", String.class, configClass);
      String json = """
          {
            "name": "Acme",
            "pets": [
              {
                "petType": "Dog",
                "name": "Rex",
                "packSize": 3
              },
              {
                "petType": "kitty",
                "name": "Whiskers",
                "lives": 9
              }
            ]
          }""";
      Object parsed = fromJSON.invoke(null, json, config(loader, policy));
      assertTrue(parsed.toString().contains("Rex") && parsed.toString().contains("Whiskers"), parsed.toString());
    }
  }
}
