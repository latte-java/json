/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Proves the generated {@code fromJSON(bytes, JSONParserConfig)} overload is reachable and that the caps it carries
 * actually govern typed-field parsing -- not just the dynamic {@code AnyObjectObserver} path covered by
 * {@link org.lattejava.json.tests.JSONParserHardeningTest}.
 *
 * <p>The fixture module is {@code demo.simple}, so runtime helpers split across two module-level packages:
 * {@code JSONParser} lands in {@code demo.simple.internal}, while the config vocabulary
 * ({@code JSONParserConfig}, {@code DuplicateKeyPolicy}) lands in the exportable {@code demo.simple.json}. Both are
 * distinct from a companion's {@code <type-package>.internal}, where {@code demo.internal.UserJSON} lives.
 *
 * @author Brian Pontarelli
 */
public class HardenedParserCodegenTest {

  private static ProcessorHarness.Result simple;

  @BeforeClass
  public void compileOnce() throws Exception {
    simple = ProcessorHarness.compile("simple");
    assertTrue(simple.success(), "fixture compile must succeed; " + simple.diagnostics());
  }

  private static Object enumConstant(Class<?> enumClass, String name) {
    for (Object constant : enumClass.getEnumConstants()) {
      if (constant.toString().equals(name)) {
        return constant;
      }
    }
    throw new AssertionError("No enum constant [" + name + "] on [" + enumClass + "]");
  }

  /** Builds a {@code demo.simple.json.JSONParserConfig} by applying {@code caps} (setter name to value) to a builder. */
  private static Object config(URLClassLoader loader, Map<String, Object> caps) throws Exception {
    Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");
    Object builder = configClass.getMethod("builder").invoke(null);
    for (var cap : caps.entrySet()) {
      if (cap.getValue() instanceof String policyName) {
        Class<?> policyClass = loader.loadClass("demo.simple.json.DuplicateKeyPolicy");
        builder = builder.getClass().getMethod(cap.getKey(), policyClass)
                         .invoke(builder, enumConstant(policyClass, policyName));
      } else {
        builder = builder.getClass().getMethod(cap.getKey(), int.class).invoke(builder, cap.getValue());
      }
    }
    return builder.getClass().getMethod("build").invoke(builder);
  }

  /** Invokes {@code demo.internal.UserJSON.fromJSON(byte[], JSONParserConfig)}, unwrapping the reflection wrapper. */
  private static Object parse(URLClassLoader loader, String json, Object config) throws Throwable {
    Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");
    Method fromJSON = loader.loadClass("demo.internal.UserJSON").getMethod("fromJSON", byte[].class, configClass);
    try {
      return fromJSON.invoke(null, json.getBytes(StandardCharsets.UTF_8), config);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  private static void assertParseFails(URLClassLoader loader, String json, Object config, String needle) {
    Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, json, config));
    assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException", thrown.toString());
    assertTrue(thrown.getMessage().contains(needle), thrown.getMessage());
  }

  @Test
  public void injectedConfigRejectsDuplicateTypedField() throws Exception {
    // Use case: A companion given the reject policy refuses a repeated declared key.
    try (var loader = (URLClassLoader) simple.loader()) {
      assertParseFails(loader, """
          {
            "name": "Alice",
            "age": 30,
            "name": "Bob",
            "email": "a@x.io"
          }""",
          config(loader, Map.of("duplicateKeyPolicy", "REJECT")), "Duplicate JSON key [name]");
    }
  }

  @Test
  public void injectedConfigAppliesKeepFirstToTypedField() throws Throwable {
    // Use case: A companion given the keep-first policy binds the first value of a repeated declared key.
    try (var loader = (URLClassLoader) simple.loader()) {
      Object user = parse(loader, """
          {
            "name": "Alice",
            "age": 30,
            "name": "Bob",
            "email": "a@x.io"
          }""",
          config(loader, Map.of("duplicateKeyPolicy", "KEEP_FIRST")));
      assertEquals(loader.loadClass("demo.User").getMethod("name").invoke(user), "Alice");
    }
  }

  @Test
  public void injectedConfigEnforcesMaxNumberLengthOnTypedField() throws Exception {
    // Use case: A companion given a number length cap rejects a longer number on a declared member.
    try (var loader = (URLClassLoader) simple.loader()) {
      assertParseFails(loader, """
          {
            "name": "Alice",
            "age": 123456,
            "email": "a@x.io"
          }""",
          config(loader, Map.of("maxNumberLength", 3)), "maxNumberLength");
    }
  }

  @Test
  public void capsApplyToKeysTheCompanionDoesNotKnow() throws Exception {
    // Use case: Keys the companion does not declare count toward the member cap, so a document padded with unknown keys
    // is rejected.
    try (var loader = (URLClassLoader) simple.loader()) {
      StringBuilder json = new StringBuilder("""
          {"name":"Alice","age":30,"email":"a@x.io\"""");
      for (int i = 0; i < 50; i++) {
        json.append(",\"unknown").append(i).append("\":1");
      }
      json.append('}');
      assertParseFails(loader, json.toString(), config(loader, Map.of("maxObjectMembers", 5)), "maxObjectMembers");
    }
  }

  @Test
  public void duplicateRejectionAppliesToKeysTheCompanionDoesNotKnow() throws Exception {
    // Use case: A repeated key the companion does not declare is still refused under the reject policy.
    try (var loader = (URLClassLoader) simple.loader()) {
      assertParseFails(loader, """
          {
            "name": "Alice",
            "age": 30,
            "email": "a@x.io",
            "extra": 1,
            "extra": 2
          }""",
          config(loader, Map.of("duplicateKeyPolicy", "REJECT")), "Duplicate JSON key [extra]");
    }
  }

  @Test
  public void defaultFromJSONStillWorksWithoutAnExplicitConfig() throws Exception {
    // Use case: The overload that takes no config parses a document under the default config.
    try (var loader = (URLClassLoader) simple.loader()) {
      byte[] json = """
          {
            "name": "Alice",
            "age": 30,
            "email": "a@x.io"
          }""".getBytes(StandardCharsets.UTF_8);
      Object user = loader.loadClass("demo.internal.UserJSON")
                          .getMethod("fromJSON", byte[].class)
                          .invoke(null, (Object) json);
      assertEquals(loader.loadClass("demo.User").getMethod("name").invoke(user), "Alice");
    }
  }
}
