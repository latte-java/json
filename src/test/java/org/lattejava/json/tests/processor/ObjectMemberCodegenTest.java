/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class ObjectMemberCodegenTest {
  static ProcessorHarness.Result objects;

  @BeforeClass
  public void compileOnce() throws Exception {
    objects = ProcessorHarness.compile("objectmember");
    assertTrue(objects.success(), objects.diagnostics().toString());
  }

  /** A JSON value, the Java value an {@code Object} member reads it as, and that value's class. */
  @DataProvider
  public Object[][] values() {
    Map<String, Object> nested = new LinkedHashMap<>();
    nested.put("k", "v");
    nested.put("n", List.of(1L, Map.of("a", true)));
    return new Object[][]{
        {"\"text\"", "text", String.class},
        {"\"héllo ✓\"", "héllo ✓", String.class},
        {"42", 42L, Long.class},
        {"-7", -7L, Long.class},
        {"123456789012345678901234567890", new BigInteger("123456789012345678901234567890"), BigInteger.class},
        {"1.5", new BigDecimal("1.5"), BigDecimal.class},
        {"true", true, Boolean.class},
        {"false", false, Boolean.class},
        {"""
            {"k":"v","n":[1,{"a":true}]}""", nested, LinkedHashMap.class},
        {"{}", Map.of(), LinkedHashMap.class},
        {"""
            [1,"x",false,{"k":"v"},[2]]""", List.of(1L, "x", false, Map.of("k", "v"), List.of(2L)), ArrayList.class},
        {"[]", List.of(), ArrayList.class},
    };
  }

  @Test(dataProvider = "values")
  public void readsAnyJSONValueAndRoundTrips(String value, Object expected, Class<?> expectedClass) throws Exception {
    // Use case: An Object member reads any JSON value at its natural Java shape, the same shapes a dynamic map holds,
    // and writes it back unchanged.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.AuditEntry");
      Class<?> j = loader.loadClass("demo.internal.AuditEntryJSON");
      String json = """
          {"id":"a","newValue":{{value}}}""".replace("{{value}}", value);
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      Object newValue = t.getMethod("newValue").invoke(o);
      assertEquals(newValue, expected);
      assertSame(newValue.getClass(), expectedClass);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void twoObjectMembersTakeDifferentShapes() throws Exception {
    // Use case: Two Object members on one type each hold whatever shape their own key carries.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.AuditEntry");
      Class<?> j = loader.loadClass("demo.internal.AuditEntryJSON");
      String json = """
          {"id":"a","newValue":{"name":"new"},"oldValue":"old"}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("newValue").invoke(o), Map.of("name", "new"));
      assertEquals(t.getMethod("oldValue").invoke(o), "old");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void nullAndAbsentReadAsNullAndAreOmitted() throws Exception {
    // Use case: A null or absent Object member reads as null and is left out of the written document when nulls are
    // omitted.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.AuditEntry");
      Class<?> j = loader.loadClass("demo.internal.AuditEntryJSON");

      // The key is present and null.
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {
            "id": "a",
            "newValue": null
          }""");
      assertNull(t.getMethod("newValue").invoke(o));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a"}""");

      // The key is absent.
      o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"id":"a"}""");
      assertNull(t.getMethod("newValue").invoke(o));
    }
  }

  @Test
  public void nullIsWrittenWhenNullsAreKept() throws Exception {
    // Use case: A null Object member is written as null when nulls are kept, and nulls inside its value survive too.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.Kept");
      Class<?> j = loader.loadClass("demo.internal.KeptJSON");

      // A null member round-trips as null.
      String json = """
          {"value":null}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertNull(t.getMethod("value").invoke(o));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);

      // Null entries nested in an object value round-trip.
      json = """
          {"value":{"a":null,"b":[null]}}""";
      o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void coexistsWithCatchAll() throws Exception {
    // Use case: An Object member takes its own key whatever its shape and the catch-all takes only the unknown keys.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.Caught");
      Class<?> j = loader.loadClass("demo.internal.CaughtJSON");
      String json = """
          {"value":[1,{"a":"b"}],"x":7,"y":{"z":true}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("value").invoke(o), List.of(1L, Map.of("a", "b")));
      var extras = (Map<?, ?>) t.getMethod("extras").invoke(o);
      assertEquals(extras, Map.of("x", 7L, "y", Map.of("z", true)));
      assertFalse(extras.containsKey("value"), "the declared Object key must not leak into the catch-all");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void writesJavaValuesTheDynamicMapWriterAccepts() throws Exception {
    // Use case: An Object member set in Java is written through the same value writer as a dynamic map, and a value
    // that writer does not accept is rejected.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass("demo.Kept");
      Class<?> j = loader.loadClass("demo.internal.KeptJSON");
      Constructor<?> ctor = t.getConstructor(Object.class);

      // Values a parse never produces, such as an Integer or a Double, are written.
      assertEquals(j.getMethod("toJSON", t).invoke(null, ctor.newInstance(7)), """
          {"value":7}""");
      assertEquals(j.getMethod("toJSON", t).invoke(null, ctor.newInstance(2.5d)), """
          {"value":2.5}""");

      // A type outside the dynamic writer's list is rejected.
      var e = expectThrows(InvocationTargetException.class,
          () -> j.getMethod("toJSON", t).invoke(null, ctor.newInstance(UUID.randomUUID())));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertEquals(e.getCause().getMessage(), "Unsupported catch-all value type [class java.util.UUID]");
    }
  }

  /** Each non-record target: the type, its companion, the Object member's accessor, and a document to read. */
  @DataProvider
  public Object[][] targets() {
    return new Object[][]{
        {"demo.Holder", "demo.internal.HolderJSON", "getValue", """
            {"value":{"a":[1,"b"]}}"""},
        {"demo.Pair", "demo.internal.PairJSON", "getValue", """
            {"id":"p","value":{"a":[1,"b"]}}"""},
        {"demo.Built", "demo.internal.BuiltJSON", "value", """
            {"value":{"a":[1,"b"]}}"""},
        {"demo.Event", "demo.internal.EventJSON", "value", """
            {"type":"changed","value":{"a":[1,"b"]}}"""},
    };
  }

  @Test(dataProvider = "targets")
  public void everyTargetReadsAndWritesAnObjectMember(String type, String companion, String accessor, String json)
      throws Exception {
    // Use case: Beans, constructor classes, builder classes, and sealed subtypes each read an Object member at its
    // natural shape and write it back unchanged.
    try (var loader = (URLClassLoader) objects.loader()) {
      Class<?> t = loader.loadClass(type);
      Class<?> j = loader.loadClass(companion);
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(o.getClass().getMethod(accessor).invoke(o), Map.of("a", List.of(1L, "b")));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }
}
