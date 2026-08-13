/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/** Proves the generated {@code fromJSON(bytes, JSONParser)} overload is reachable and that a caller-supplied,
 * capped {@link org.lattejava.json.JSONParser} actually governs typed-field parsing -- not just the dynamic
 * {@code AnyObjectObserver} path covered by {@link org.lattejava.json.tests.JSONParserHardeningTest}.
 *
 * <p>The fixture module is {@code demo.simple}, so runtime helpers split across two module-level packages:
 * {@code JSONParser} lands in {@code demo.simple.internal}, while the config vocabulary
 * ({@code JSONParserConfig}, {@code DuplicateKeyPolicy}) lands in the exportable {@code demo.simple.json}. Both are
 * distinct from a companion's {@code <type-package>.internal}, where {@code demo.internal.UserJSON} lives. */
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

  private static Object configWithPolicy(URLClassLoader loader, String policyName) throws Exception {
    Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");
    Class<?> policyClass = loader.loadClass("demo.simple.json.DuplicateKeyPolicy");
    Object builder = configClass.getMethod("builder").invoke(null);
    Object policy = enumConstant(policyClass, policyName);
    builder = builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, policy);
    return builder.getClass().getMethod("build").invoke(builder);
  }

  @Test
  public void injectedParserRejectsDuplicateTypedField() throws Exception {
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      Class<?> parserClass = loader.loadClass("demo.simple.internal.JSONParser");
      Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");

      Object config = configWithPolicy(loader, "REJECT");
      Object parser = parserClass.getConstructor(configClass).newInstance(config);

      byte[] json = "{\"name\":\"Alice\",\"age\":30,\"name\":\"Bob\",\"email\":\"a@x.io\"}"
          .getBytes(StandardCharsets.UTF_8);

      Method fromJSON = userJson.getMethod("fromJSON", byte[].class, parserClass);
      var invocationException = expectThrows(InvocationTargetException.class,
          () -> fromJSON.invoke(null, json, parser));
      Throwable cause = invocationException.getCause();
      assertEquals(cause.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(cause.getMessage().contains("Duplicate JSON key [name]"), cause.getMessage());
    }
  }

  @Test
  public void injectedParserAppliesKeepFirstToTypedField() throws Exception {
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      Class<?> parserClass = loader.loadClass("demo.simple.internal.JSONParser");
      Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");

      Object config = configWithPolicy(loader, "KEEP_FIRST");
      Object parser = parserClass.getConstructor(configClass).newInstance(config);

      byte[] json = "{\"name\":\"Alice\",\"age\":30,\"name\":\"Bob\",\"email\":\"a@x.io\"}"
          .getBytes(StandardCharsets.UTF_8);

      Method fromJSON = userJson.getMethod("fromJSON", byte[].class, parserClass);
      Object user = fromJSON.invoke(null, json, parser);
      assertEquals(userClass.getMethod("name").invoke(user), "Alice");
    }
  }

  @Test
  public void injectedParserEnforcesMaxNumberLengthOnTypedField() throws Exception {
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      Class<?> parserClass = loader.loadClass("demo.simple.internal.JSONParser");
      Class<?> configClass = loader.loadClass("demo.simple.json.JSONParserConfig");

      Object builder = configClass.getMethod("builder").invoke(null);
      builder = builder.getClass().getMethod("maxNumberLength", int.class).invoke(builder, 3);
      Object config = builder.getClass().getMethod("build").invoke(builder);
      Object parser = parserClass.getConstructor(configClass).newInstance(config);

      byte[] json = "{\"name\":\"Alice\",\"age\":123456,\"email\":\"a@x.io\"}".getBytes(StandardCharsets.UTF_8);

      Method fromJSON = userJson.getMethod("fromJSON", byte[].class, parserClass);
      var invocationException = expectThrows(InvocationTargetException.class,
          () -> fromJSON.invoke(null, json, parser));
      assertTrue(invocationException.getCause().getMessage().contains("maxNumberLength"),
          invocationException.getCause().getMessage());
    }
  }

  @Test
  public void defaultFromJSONStillWorksWithoutAnExplicitParser() throws Exception {
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      byte[] json = "{\"name\":\"Alice\",\"age\":30,\"email\":\"a@x.io\"}".getBytes(StandardCharsets.UTF_8);
      Object user = userJson.getMethod("fromJSON", byte[].class).invoke(null, (Object) json);
      assertEquals(userClass.getMethod("name").invoke(user), "Alice");
    }
  }
}
