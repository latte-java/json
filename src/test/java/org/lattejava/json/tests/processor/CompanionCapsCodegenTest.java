/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Drives every {@code JSONParserConfig} cap through a generated companion, at the limit and one over.
 */
public class CompanionCapsCodegenTest {
  private static ProcessorHarness.Result collectionPolicy;

  /** Parses a {@code Claims} with one cap set, unwrapping the reflection wrapper. */
  private static Object parse(URLClassLoader loader, String json, String cap, int value) throws Throwable {
    Class<?> configClass = loader.loadClass("demo.collectionpolicy.json.JSONParserConfig");
    Object builder = configClass.getMethod("builder").invoke(null);
    builder.getClass().getMethod(cap, int.class).invoke(builder, value);
    Object config = builder.getClass().getMethod("build").invoke(builder);
    Method fromJSON = loader.loadClass("demo.internal.ClaimsJSON").getMethod("fromJSON", String.class, configClass);
    try {
      return fromJSON.invoke(null, json, config);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  @Test(dataProvider = "caps")
  public void aCapAdmitsADocumentAtTheLimitAndRejectsOneOver(String cap, int value, String atLimit, String over,
                                                           String message) throws Throwable {
    // Use case: A cap passed to a generated companion admits a document exactly at the limit and rejects one past it
    // with an error naming the cap.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      // Exactly at the limit.
      assertEquals(loader.loadClass("demo.Claims").getMethod("iss").invoke(parse(loader, atLimit, cap, value)), "i");

      // One over.
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, over, cap, value));
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException", thrown.toString());
      assertTrue(thrown.getMessage().contains(message), thrown.getMessage());
    }
  }

  /** Cap setter, its value, a document exactly at the limit, a document one over, and the error for the latter. */
  @DataProvider
  public Object[][] caps() {
    return new Object[][]{
        {"maxArrayElements", 2, """
            {
              "aud": ["a", "b"],
              "iss": "i"
            }""", """
            {
              "aud": ["a", "b", "c"],
              "iss": "i"
            }""", "Array exceeds maxArrayElements [2]"},
        {"maxNestingDepth", 2, """
            {
              "dynamic": {"k": "v"},
              "iss": "i"
            }""", """
            {
              "dynamic": {
                "k": {}
              },
              "iss": "i"
            }""", "Maximum nesting depth [2] exceeded"},
        {"maxNumberLength", 3, """
            {
              "dynamic": {"n": 123},
              "iss": "i"
            }""", """
            {
              "dynamic": {"n": 1234},
              "iss": "i"
            }""", "Number digit-run exceeds maxNumberLength [3]"},
        {"maxObjectMembers", 2, """
            {
              "aud": "a",
              "iss": "i"
            }""", """
            {
              "aud": "a",
              "iss": "i",
              "unknown": 1
            }""", "Object exceeds maxObjectMembers [2]"}
    };
  }

  @BeforeClass
  public void compileOnce() throws Exception {
    collectionPolicy = ProcessorHarness.compile("collectionpolicy");
    assertTrue(collectionPolicy.success(), "fixture compile must succeed; " + collectionPolicy.diagnostics());
  }
}
