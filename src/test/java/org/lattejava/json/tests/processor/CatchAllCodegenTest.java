/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class CatchAllCodegenTest {
  static ProcessorHarness.Result catchall;

  @BeforeClass
  public void compileOnce() throws Exception {
    catchall = ProcessorHarness.compile("catchall");
    assertTrue(catchall.success(), catchall.diagnostics().toString());
  }

  /** Parses a {@code Response} under the named duplicate-key policy. */
  private static Object parse(ClassLoader loader, String json, String policy) throws Exception {
    Class<?> policyClass = loader.loadClass("demo.catchall.json.DuplicateKeyPolicy");
    Class<?> configClass = loader.loadClass("demo.catchall.json.JSONParserConfig");
    Object builder = configClass.getMethod("builder").invoke(null);
    Object value = Arrays.stream(policyClass.getEnumConstants()).filter(c -> c.toString().equals(policy)).findFirst().orElseThrow();
    builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, value);
    Object config = builder.getClass().getMethod("build").invoke(builder);
    return loader.loadClass("demo.internal.ResponseJSON").getMethod("fromJSON", String.class, configClass).invoke(null, json, config);
  }

  @Test(dataProvider = "writeMethods")
  public void aFailedWriteReturnsTheWriterToTheThread(String method) throws Exception {
    // Use case: When a generated write method fails part way, the thread's cached writer is released, so the next
    // acquire gets the same writer back.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Class<?> j = loader.loadClass("demo.internal.ResponseJSON");
      Class<?> writer = loader.loadClass("demo.catchall.internal.JSONWriter");
      Method acquire = writer.getMethod("acquire", boolean.class);

      // Learn which writer this thread caches.
      Object cached = acquire.invoke(null, true);
      writer.getMethod("release").invoke(cached);

      // Write a value whose catch-all holds a type the writer cannot serialize.
      Object unwritable = t.getConstructor(String.class, int.class, Map.class).newInstance("a", 7, Map.of("bad", new Object()));
      var e = expectThrows(InvocationTargetException.class, () -> j.getMethod(method, t).invoke(null, unwritable));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(e.getCause().getMessage().contains("Unsupported catch-all value type"), e.getCause().getMessage());

      // The cached writer is free again and still usable.
      Object next = acquire.invoke(null, true);
      assertSame(next, cached);
      writer.getMethod("beginObject").invoke(next);
      writer.getMethod("endObject").invoke(next);
      assertEquals(writer.getMethod("finishString").invoke(next), "{}");
    }
  }

  @Test
  public void aRepeatedKeyIsRejectedUnderTheRejectPolicy() throws Exception {
    // Use case: Under the reject policy a record with a catch-all refuses a repeated key, whether the record declares
    // it or it lands in the catch-all.
    try (var loader = (URLClassLoader) catchall.loader()) {
      // A declared key.
      var declared = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "id": "b"
          }""", "REJECT"));
      assertEquals(declared.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(declared.getCause().getMessage().contains("Duplicate JSON key [id]"), declared.getCause().getMessage());

      // A catch-all key.
      var unknown = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "n": 1,
            "n": 2
          }""", "REJECT"));
      assertEquals(unknown.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(unknown.getCause().getMessage().contains("Duplicate JSON key [n]"), unknown.getCause().getMessage());
    }
  }

  @Test
  public void aRepeatedKeyKeepsItsFirstValueUnderTheKeepFirstPolicy() throws Exception {
    // Use case: Under the keep-first policy a record with a catch-all keeps the first value of a repeated key,
    // declared or catch-all.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Object o = parse(loader, """
          {
            "id": "a",
            "n": 1,
            "id": "b",
            "n": 2
          }""", "KEEP_FIRST");
      assertEquals(t.getMethod("id").invoke(o), "a");
      assertEquals(t.getMethod("extras").invoke(o), Map.of("n", 1L));
    }
  }

  @Test
  public void aRepeatedKeyKeepsItsLastValueByDefault() throws Exception {
    // Use case: With no config a record with a catch-all keeps the last value of a repeated key, declared or
    // catch-all.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Object o = loader.loadClass("demo.internal.ResponseJSON").getMethod("fromJSON", String.class).invoke(null, """
          {
            "id": "a",
            "n": 1,
            "id": "b",
            "n": 2
          }""");
      assertEquals(t.getMethod("id").invoke(o), "b");
      assertEquals(t.getMethod("extras").invoke(o), Map.of("n", 2L));
    }
  }

  @Test
  public void capturesUnknownsAtNaturalShapes() throws Exception {
    // Use case: Unknown keys of every JSON shape land in the catch-all as natural Java values, and declared keys stay
    // out of it.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Class<?> j = loader.loadClass("demo.internal.ResponseJSON");
      String json = """
          {
            "id": "a",
            "code": 7,
            "s": "x",
            "n": 42,
            "b": true,
            "z": null,
            "obj": {"k": "v"},
            "arr": [1, 2]
          }""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("id").invoke(o), "a");
      assertEquals(t.getMethod("code").invoke(o), 7);
      var extras = (java.util.Map<?, ?>) t.getMethod("extras").invoke(o);
      assertEquals(extras.get("s"), "x");
      assertEquals(extras.get("n"), 42L);
      assertEquals(extras.get("b"), Boolean.TRUE);
      assertTrue(extras.containsKey("z") && extras.get("z") == null, "null entry must be captured");
      assertTrue(extras.get("obj") instanceof java.util.LinkedHashMap, "nested object -> LinkedHashMap");
      assertEquals(((java.util.Map<?, ?>) extras.get("obj")).get("k"), "v");
      assertTrue(extras.get("arr") instanceof java.util.ArrayList, "nested array -> ArrayList");
      assertEquals(((java.util.List<?>) extras.get("arr")), java.util.List.of(1L, 2L));
      // id/code are NOT captured into the catch-all
      assertFalse(extras.containsKey("id"));
      assertFalse(extras.containsKey("code"));
    }
  }

  @Test
  public void spreadsAndRoundTrips() throws Exception {
    // Use case: Catch-all entries are written at the top level after the declared members, so the document round trips.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Class<?> j = loader.loadClass("demo.internal.ResponseJSON");
      String json = """
          {"id":"a","code":7,"s":"x","n":42,"b":true,"obj":{"k":"v"},"arr":[1,2]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      // named fields first, then the catch-all entries spread at top level in insertion order
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void emptyCatchAllAddsNoKeys() throws Exception {
    // Use case: An empty catch-all contributes nothing to the written document.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Response");
      Class<?> j = loader.loadClass("demo.internal.ResponseJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"id":"a","code":7}""");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","code":7}""");
    }
  }

  @Test
  public void omitNullsFalseKeepsNullInArrayNestedObject() throws Exception {
    // Use case: With nulls kept, a null inside an object nested in a catch-all array survives the round trip.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> t = loader.loadClass("demo.Loose");
      Class<?> j = loader.loadClass("demo.internal.LooseJSON");
      // a null member of an object nested inside a catch-all array must survive under omitNulls=false
      String json = """
          {"arr":[{"k":null}],"z":null}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  /** The generated methods that acquire a writer. */
  @DataProvider
  public Object[][] writeMethods() {
    return new Object[][]{{"toJSON"}, {"toJSONBytes"}, {"toPrettyString"}};
  }

  /** A known key of {@code Response(String id, int code, extras)} carrying a JSON type its member cannot read. */
  @DataProvider
  public Object[][] wrongTypedKnownKeys() {
    return new Object[][]{
        {"""
            {"id":7}""", "Key [id] of type [Response] cannot be read from a JSON number"},
        {"""
            {"id":true}""", "Key [id] of type [Response] cannot be read from a JSON boolean"},
        {"""
            {
              "id": {"a": 1}
            }""", "Key [id] of type [Response] cannot be read from a JSON object"},
        {"""
            {
              "id": ["a"]
            }""", "Key [id] of type [Response] cannot be read from a JSON array"},
        {"""
            {"code":"7"}""", "Key [code] of type [Response] cannot be read from a JSON string"}
    };
  }

  @Test(dataProvider = "wrongTypedKnownKeys")
  public void wrongTypedKnownKeyIsRejectedNotCaptured(String json, String message) throws Exception {
    // Use case: A declared key given a JSON type its member cannot read fails the parse instead of landing in the
    // catch-all.
    try (var loader = (URLClassLoader) catchall.loader()) {
      Class<?> j = loader.loadClass("demo.internal.ResponseJSON");
      var e = expectThrows(InvocationTargetException.class, () -> j.getMethod("fromJSON", String.class).invoke(null, json));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertEquals(e.getCause().getMessage(), message);
    }
  }
}
