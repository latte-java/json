/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class UnknownKeyPolicyTest {
  @Test
  public void lenientByDefaultDropsUnknownScalarKeys() throws Exception {
    // Use case: A lenient type ignores unknown scalar keys and binds the declared ones.
    var r = ProcessorHarness.compile("simple");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object parsed = userJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "name": "Z",
                "age": 1,
                "email": "z@z",
                "extra": "ignored",
                "more": 5
              }""");
      assertEquals(userClass.getMethod("name").invoke(parsed), "Z");
      assertEquals(userClass.getMethod("age").invoke(parsed), 1);
      assertEquals(userClass.getMethod("email").invoke(parsed), "z@z");
    }
  }

  @Test
  public void lenientSkipAcceptsValidLiteralsAndNumbers() throws Exception {
    // Use case: Well-formed literals and numbers under unknown keys are skipped and the declared keys still bind.
    var r = ProcessorHarness.compile("simple");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object parsed = userJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "name": "Z",
                "f1": true,
                "f2": false,
                "f3": null,
                "age": 1,
                "f4": -12.5e3,
                "email": "z@z"
              }""");
      assertEquals(userClass.getMethod("name").invoke(parsed), "Z");
      assertEquals(userClass.getMethod("age").invoke(parsed), 1);
      assertEquals(userClass.getMethod("email").invoke(parsed), "z@z");
    }
  }

  @Test(dataProvider = "malformedUnknownValues")
  public void lenientSkipRejectsMalformedSkippedValues(String value) throws Exception {
    // Use case: A malformed literal or number under an unknown key fails the parse even though the value would be
    // skipped.
    var r = ProcessorHarness.compile("simple");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      String json = """
          {
            "name": "Z",
            "junk": {{value}},
            "age": 1,
            "email": "z@z"
          }""".replace("{{value}}", value);
      var e = expectThrows(InvocationTargetException.class,
          () -> userJson.getMethod("fromJSON", String.class).invoke(null, json));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
    }
  }

  /** A value for an unknown key that is not valid JSON: a misspelled or truncated literal, or a malformed number. */
  @DataProvider
  public Object[][] malformedUnknownValues() {
    return new Object[][]{
        {"trXX"},
        {"nul"},
        {"1.2.3"},
        {"--5"},
        {"01"}
    };
  }

  @Test
  public void lenientSkipsUnknownCompoundValues() throws Exception {
    // Use case: Nested objects and arrays under unknown keys are skipped and the declared keys still bind.
    var r = ProcessorHarness.compile("simple");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object parsed = userJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "name": "Z",
                "mystery": {
                  "a": 1,
                  "deep": {
                    "b": [2, 3]
                  }
                },
                "age": 1,
                "things": [
                  1,
                  {"x": "y"},
                  [true, null]
                ],
                "email": "z@z"
              }""");
      assertEquals(userClass.getMethod("name").invoke(parsed), "Z");
      assertEquals(userClass.getMethod("age").invoke(parsed), 1);
      assertEquals(userClass.getMethod("email").invoke(parsed), "z@z");
    }
  }

  @Test
  public void strictAcceptsExplicitNullForKnownNullableField() throws Exception {
    // Use case: A strict type accepts an explicit null for a declared nullable member.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sc = loader.loadClass("demo.StrictUser");
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      Object parsed = sj.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "name": null,
                "age": 1
              }""");
      assertNull(sc.getMethod("name").invoke(parsed),
          "explicit null for known nullable String field must set null, not throw");
      assertEquals(sc.getMethod("age").invoke(parsed), 1);
    }
  }

  @Test(dataProvider = "compoundValues")
  public void strictRejectsUnknownCompoundKey(String value) throws Exception {
    // Use case: A strict type rejects an unknown key holding an object or array with an error naming the key.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      String json = """
          {
            "name": "Z",
            "age": 1,
            "surprise": {{value}}
          }""".replace("{{value}}", value);
      var e = expectThrows(InvocationTargetException.class,
          () -> sj.getMethod("fromJSON", String.class).invoke(null, json));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertTrue(e.getCause().getMessage().contains("Unknown JSON key [surprise] for type [StrictUser]"), e.getCause().getMessage());
    }
  }

  /** An object and an array, each the value of a key a strict type does not declare. */
  @DataProvider
  public Object[][] compoundValues() {
    return new Object[][]{
        {"""
            {"a": 1}"""},
        {"[1, 2]"}
    };
  }

  @Test
  public void strictRejectsUnknownKey() throws Exception {
    // Use case: A strict type rejects an unknown scalar key with an error naming the key.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> sj.getMethod("fromJSON", String.class).invoke(null, """
              {
                "name": "Z",
                "age": 1,
                "surprise": true
              }"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Unknown JSON key [surprise] for type [StrictUser]");
    }
  }

  @Test
  public void strictAcceptsExactKeys() throws Exception {
    // Use case: A strict type binds a document that holds exactly its declared keys.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sc = loader.loadClass("demo.StrictUser");
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      Object parsed = sj.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "name": "Z",
                "age": 1
              }""");
      assertEquals(sc.getMethod("name").invoke(parsed), "Z");
      assertEquals(sc.getMethod("age").invoke(parsed), 1);
    }
  }

  @Test
  public void strictReportsAWrongTypedKnownKeyAsAMismatchNotAnUnknownKey() throws Exception {
    // Use case: A strict type reports a declared key of the wrong JSON type as a type mismatch, not as an unknown key.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> sj.getMethod("fromJSON", String.class).invoke(null, """
              {
                "name": "Z",
                "age": "old"
              }"""));
      assertEquals(e.getCause().getMessage(), "Key [age] of type [StrictUser] cannot be read from a JSON string");
    }
  }

  /** A JSON value of each kind a strict type reports through a different callback. */
  @DataProvider
  public Object[][] unknownKeyValues() {
    return new Object[][]{{"1"}, {"{}"}, {"[]"}};
  }

  @Test(dataProvider = "unknownKeyValues")
  public void strictBoundsAnUnknownKeyInTheError(String value) throws Exception {
    // Use case: A very long unknown key is quoted by a strict type only up to the display limit, whatever its value.
    var r = ProcessorHarness.compile("strict");
    assertTrue(r.success(), r.diagnostics().toString());
    try (var loader = (URLClassLoader) r.loader()) {
      Class<?> sj = loader.loadClass("demo.internal.StrictUserJSON");
      String json = """
          {"{{key}}":{{value}}}""".replace("{{key}}", "K".repeat(5000)).replace("{{value}}", value);
      var e = expectThrows(InvocationTargetException.class,
          () -> sj.getMethod("fromJSON", String.class).invoke(null, json));
      assertEquals(e.getCause().getMessage(), "Unknown JSON key [" + "K".repeat(100) + "...] for type [StrictUser]");
    }
  }
}
