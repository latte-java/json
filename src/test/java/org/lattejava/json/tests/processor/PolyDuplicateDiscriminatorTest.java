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

  @DataProvider
  public Object[][] discriminatorSpellings() {
    List<Object[]> cases = new ArrayList<>();
    for (Object[] row : policies()) {
      cases.add(new Object[]{row[0], "petType", "petType"});
      cases.add(new Object[]{row[0], "petType", "pet\\u0054ype"});
      cases.add(new Object[]{row[0], "pet\\u0054ype", "petType"});
    }
    return cases.toArray(Object[][]::new);
  }

  @Test(dataProvider = "discriminatorSpellings")
  public void repeatedDiscriminatorRejected(String policy, String first, String second) throws Exception {
    // Use case: Every policy rejects a repeated discriminator even when one spelling uses a Unicode escape.
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "{{first}}": "Dog",
              "{{second}}": "kitty",
              "name": "Rex",
              "packSize": 3
            }
          }""".replace("{{first}}", first).replace("{{second}}", second);
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, json, policy));
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException");
      int position = json.indexOf(" \"kitty\"");
      assertEquals(thrown.getMessage(), "Duplicate discriminator key [petType] at path [$.pet.petType] position [" + position + "]");
    }
  }

  @Test(dataProvider = "policies")
  public void repeatedDiscriminatorRejectedEvenWhenBothOccurrencesAgree(String policy) throws Exception {
    // Use case: A repeated discriminator is rejected under every policy even when both occurrences name the same
    // subtype.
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
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(thrown.getMessage().contains("Duplicate discriminator key [petType]"), thrown.getMessage());
    }
  }

  @Test(dataProvider = "policies")
  public void singleDiscriminatorStillBinds(String policy) throws Throwable {
    // Use case: A document with one discriminator binds to its subtype under every policy.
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
      String expected = "Owner[name=Sam, pet=Dog[name=Rex, packSize=3]]";
      assertEquals(parse(loader, json, policy).toString(), expected);
      assertEquals(parse(loader, json.replace("petType", "pet\\u0054ype"), policy).toString(), expected);
    }
  }

  @Test
  public void subtypeMemberRepeatedIsRejectedUnderTheRejectPolicy() throws Exception {
    // Use case: Under the reject policy a polymorphic subtype refuses a repeated key of its own.
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "petType": "Dog",
              "name": "Rex",
              "name": "Max",
              "packSize": 3
            }
          }""";
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, json, "REJECT"));
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(thrown.getMessage().contains("Duplicate JSON key [name]"), thrown.getMessage());
    }
  }

  @Test(dataProvider = "subtypeDuplicateResolutions")
  public void subtypeMemberRepeatedResolvesByPolicy(String policy, String expected) throws Throwable {
    // Use case: A repeated key inside a polymorphic subtype resolves to its first value under keep-first and its last
    // under keep-last.
    try (var loader = (URLClassLoader) poly.loader()) {
      String json = """
          {
            "name": "Sam",
            "pet": {
              "petType": "Dog",
              "name": "Rex",
              "name": "Max",
              "packSize": 3
            }
          }""";
      assertEquals(parse(loader, json, policy).toString(), expected);
    }
  }

  /** Policy, and the owner a repeated subtype key resolves to under it. */
  @DataProvider
  public Object[][] subtypeDuplicateResolutions() {
    return new Object[][]{
        {"KEEP_FIRST", "Owner[name=Sam, pet=Dog[name=Rex, packSize=3]]"},
        {"KEEP_LAST", "Owner[name=Sam, pet=Dog[name=Max, packSize=3]]"}
    };
  }

  @Test(dataProvider = "policies")
  public void discriminatorRepeatedInASiblingObjectIsNotADuplicate(String policy) throws Throwable {
    // Use case: Each element of a polymorphic list carries its own discriminator without being flagged as a duplicate.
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
      assertEquals(parsed.toString(),
          "Kennel[name=Acme, pets=[Dog[name=Rex, packSize=3], Cat[name=Whiskers, lives=9]]]");
    }
  }
}
