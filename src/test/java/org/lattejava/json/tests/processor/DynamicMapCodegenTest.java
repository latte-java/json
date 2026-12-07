/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class DynamicMapCodegenTest {
  static ProcessorHarness.Result dyn;

  @BeforeClass
  public void compileOnce() throws Exception {
    dyn = ProcessorHarness.compile("dynamicmap");
    assertTrue(dyn.success(), dyn.diagnostics().toString());
  }

  @Test
  public void capturesNaturalShapesAndRoundTrips() throws Exception {
    // Use case: A dynamic map member reads values of every JSON shape as natural Java values and writes them back
    // unchanged.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      String json = """
          {"id":"a","prefs":{"s":"x","n":42,"b":true,"obj":{"k":"v"},"arr":[1,2]}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("id").invoke(o), "a");
      var prefs = (java.util.Map<?, ?>) t.getMethod("prefs").invoke(o);
      assertEquals(prefs.get("s"), "x");
      assertEquals(prefs.get("n"), 42L);
      assertEquals(prefs.get("b"), Boolean.TRUE);
      assertTrue(prefs.get("obj") instanceof java.util.LinkedHashMap, "nested object -> LinkedHashMap");
      assertEquals(((java.util.Map<?, ?>) prefs.get("obj")).get("k"), "v");
      assertTrue(prefs.get("arr") instanceof java.util.ArrayList, "nested array -> ArrayList");
      assertEquals(((java.util.List<?>) prefs.get("arr")), java.util.List.of(1L, 2L));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void preservesInsertionOrder() throws Exception {
    // Use case: A dynamic map keeps its keys in document order.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      Object o = j.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "id": "a",
                "prefs": {
                  "z": 1,
                  "y": 2,
                  "x": 3
                }
              }""");
      var prefs = (java.util.Map<?, ?>) t.getMethod("prefs").invoke(o);
      assertEquals(new java.util.ArrayList<>(prefs.keySet()), java.util.List.of("z", "y", "x"));
    }
  }

  @Test
  public void emptyDynamicMapRoundTrips() throws Exception {
    // Use case: An empty object reads as an empty map and is written back as an empty object.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"id":"a","prefs":{}}""");
      assertTrue(((java.util.Map<?, ?>) t.getMethod("prefs").invoke(o)).isEmpty());
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","prefs":{}}""");
    }
  }

  @Test
  public void omitNullsTrueDropsNullEntryOnSerialize() throws Exception {
    // Use case: A null entry is captured on read and dropped on write when nulls are omitted.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");      // omitNulls defaults to true
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      Object o = j.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"id":"a","prefs":{"k":null,"j":1}}""");
      var prefs = (java.util.Map<?, ?>) t.getMethod("prefs").invoke(o);
      assertTrue(prefs.containsKey("k") && prefs.get("k") == null, "null entry captured on read");
      // serialize drops the null entry under omitNulls=true
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","prefs":{"j":1}}""");
    }
  }

  @Test
  public void omitNullsFalseKeepsNullEntryAndNesting() throws Exception {
    // Use case: With nulls kept, null entries in the map and inside a nested object survive the round trip.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Keep");
      Class<?> j = loader.loadClass("demo.internal.KeepJSON");
      // null entry at top level and inside a nested object both survive under omitNulls=false
      String json = """
          {"data":{"k":null,"obj":{"q":null}}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void wholeMapNullOmittedUnderOmitNullsTrue() throws Exception {
    // Use case: An absent map member is null and is left out of the written document when nulls are omitted.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");      // omitNulls=true
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"id":"a"}""");
      assertNull(t.getMethod("prefs").invoke(o), "absent map field is null");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a"}""");
    }
  }

  @Test
  public void wholeMapNullWrittenUnderOmitNullsFalse() throws Exception {
    // Use case: An absent map member is written as null when nulls are kept.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Keep");          // omitNulls=false
      Class<?> j = loader.loadClass("demo.internal.KeepJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, "{}");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"data":null}""");
    }
  }

  @Test
  public void usesNamingStrategyWireKey() throws Exception {
    // Use case: A dynamic map member is read and written under the key its naming strategy produces.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Snake");
      Class<?> j = loader.loadClass("demo.internal.SnakeJSON");
      String json = """
          {"user_prefs":{"a":1}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var prefs = (java.util.Map<?, ?>) t.getMethod("userPrefs").invoke(o);
      assertEquals(prefs.get("a"), 1L);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void coexistsWithCatchAll() throws Exception {
    // Use case: A declared dynamic map takes its own key and the catch-all takes the unknown keys, with no leak between
    // them.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Mixed");
      Class<?> j = loader.loadClass("demo.internal.MixedJSON");
      // "meta" is the known dynamic-map key (nested); "x" and "y" are unknown -> catch-all (spread)
      String json = """
          {"meta":{"a":1},"x":7,"y":"z"}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var meta = (java.util.Map<?, ?>) t.getMethod("meta").invoke(o);
      assertEquals(meta.get("a"), 1L);
      var extras = (java.util.Map<?, ?>) t.getMethod("extras").invoke(o);
      assertEquals(extras.get("x"), 7L);
      assertEquals(extras.get("y"), "z");
      assertFalse(extras.containsKey("meta"), "known dynamic-map key must not leak into the catch-all");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void scalarAtDynamicMapKeyIsRejected() throws Exception {
    // Use case: A scalar at a dynamic map key fails the parse as a type mismatch, even on a lenient type.
    try (var loader = (URLClassLoader) dyn.loader()) {
      Class<?> t = loader.loadClass("demo.Settings");
      Class<?> j = loader.loadClass("demo.internal.SettingsJSON");
      // A known key carrying the wrong JSON type is an error even on a lenient type: leniency is about keys the
      // type does not declare, and dropping the value would bind an invalid document as an absent member.
      var e = expectThrows(InvocationTargetException.class,
          () -> j.getMethod("fromJSON", String.class).invoke(null, """
              {
                "id": "a",
                "prefs": 5
              }"""));
      assertEquals(e.getCause().getMessage(), "Key [prefs] of type [Settings] cannot be read from a JSON number");
    }
  }
}
