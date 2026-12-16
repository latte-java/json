/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class DeepCollectionsCodegenTest {
  static ProcessorHarness.Result deep;

  @BeforeClass
  public void compileOnce() throws Exception {
    deep = ProcessorHarness.compile("deepcollections");
    assertTrue(deep.success(), deep.diagnostics().toString());
  }

  @Test
  public void mapOfListOfDomainRoundTrips() throws Exception {
    // Use case: A map of lists of annotated records binds each element, keeps key order and empty lists, and is written
    // back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Catalog");
      Class<?> j = loader.loadClass("demo.internal.CatalogJSON");
      String json = """
          {"byCategory":{"tools":[{"sku":"a"},{"sku":"b"}],"toys":[]},"grid":[]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);

      // Verify the list elements bound to records.
      var byCategory = (java.util.Map<?, ?>) t.getMethod("byCategory").invoke(o);
      var tools = (java.util.List<?>) byCategory.get("tools");
      assertEquals(tools.size(), 2);
      Class<?> product = loader.loadClass("demo.Product");
      assertEquals(product.getMethod("sku").invoke(tools.get(0)), "a");
      assertEquals(product.getMethod("sku").invoke(tools.get(1)), "b");

      // Verify the empty list and the key order.
      assertTrue(((java.util.List<?>) byCategory.get("toys")).isEmpty());
      assertEquals(new java.util.ArrayList<>(byCategory.keySet()), java.util.List.of("tools", "toys"));

      // Write it back.
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void listOfListRoundTrips() throws Exception {
    // Use case: A list of string lists binds to nested lists and is written back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Catalog");
      Class<?> j = loader.loadClass("demo.internal.CatalogJSON");
      String json = """
          {"byCategory":{},"grid":[["x"],["y","z"]]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var grid = (java.util.List<?>) t.getMethod("grid").invoke(o);
      assertEquals(grid, java.util.List.of(java.util.List.of("x"), java.util.List.of("y", "z")));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void enumKeyedSetValuesRoundTrip() throws Exception {
    // Use case: A map keyed by an enum with set values binds each key to its constant and each value to an
    // insertion-ordered set, and is written back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Warehouse");
      Class<?> j = loader.loadClass("demo.internal.WarehouseJSON");
      String json = """
          {"stock":{"EAST":[{"sku":"a"},{"sku":"b"}]},"index":{},"series":{},"shapes":{}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var stock = (java.util.Map<?, ?>) t.getMethod("stock").invoke(o);
      Class<?> region = loader.loadClass("demo.Region");
      Object east = Enum.valueOf(region.asSubclass(Enum.class), "EAST");
      var set = (java.util.Set<?>) stock.get(east);
      assertTrue(set instanceof java.util.LinkedHashSet, "Set value -> LinkedHashSet");
      assertEquals(set.size(), 2);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void mapInMapWithObjectLeavesRoundTrips() throws Exception {
    // Use case: A map of maps whose leaves are annotated records binds the leaf through its companion and is written
    // back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Warehouse");
      Class<?> j = loader.loadClass("demo.internal.WarehouseJSON");
      String json = """
          {"stock":{},"index":{"a":{"x":{"sku":"s1"}}},"series":{},"shapes":{}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var index = (java.util.Map<?, ?>) t.getMethod("index").invoke(o);
      var inner = (java.util.Map<?, ?>) index.get("a");
      Class<?> product = loader.loadClass("demo.Product");
      assertEquals(product.getMethod("sku").invoke(inner.get("x")), "s1");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void threeLevelsWithTimeKeysAndNarrowingRoundTrip() throws Exception {
    // Use case: A map of lists of maps keyed by an instant binds the key to its type and narrows the number to the
    // declared boxed type, and is written back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Warehouse");
      Class<?> j = loader.loadClass("demo.internal.WarehouseJSON");
      String json = """
          {"stock":{},"index":{},"series":{"cpu":[{"2026-06-12T00:00:00Z":42}]},"shapes":{}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var series = (java.util.Map<?, ?>) t.getMethod("series").invoke(o);
      var list = (java.util.List<?>) series.get("cpu");
      var inner = (java.util.Map<?, ?>) list.getFirst();
      Object v = inner.get(java.time.Instant.parse("2026-06-12T00:00:00Z"));
      assertEquals(v, 42);
      assertTrue(v instanceof Integer, "narrowed to Integer, not Long");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void polymorphicLeavesInNestedListRoundTrip() throws Exception {
    // Use case: Polymorphic values inside a nested list each bind to the subtype their discriminator names and are
    // written back unchanged.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Warehouse");
      Class<?> j = loader.loadClass("demo.internal.WarehouseJSON");
      String json = """
          {"stock":{},"index":{},"series":{},"shapes":{"g":[{"type":"Circle","radius":1},{"type":"Square",\
          "side":2}]}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var shapes = (java.util.Map<?, ?>) t.getMethod("shapes").invoke(o);
      var g = (java.util.List<?>) shapes.get("g");
      assertEquals(g.get(0).getClass().getSimpleName(), "Circle");
      assertEquals(g.get(1).getClass().getSimpleName(), "Square");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void nullMapEntryDroppedUnderOmitNullsTrue() throws Exception {
    // Use case: A null value inside a nested map is kept on the parsed value and dropped on output when the type omits
    // nulls.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Catalog");
      Class<?> j = loader.loadClass("demo.internal.CatalogJSON");
      String json = """
          {"byCategory":{"a":null,"b":[]},"grid":[]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var byCategory = (java.util.Map<?, ?>) t.getMethod("byCategory").invoke(o);
      assertTrue(byCategory.containsKey("a") && byCategory.get("a") == null);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"byCategory":{"b":[]},"grid":[]}""");
    }
  }

  @Test
  public void nullEntriesAndElementsKeptUnderOmitNullsFalse() throws Exception {
    // Use case: A null map value and a null list element both survive a round trip when the type keeps nulls.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Keep");
      Class<?> j = loader.loadClass("demo.internal.KeepJSON");
      String json = """
          {"data":{"a":null,"b":[1,null]}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void nullArrayElementsAlwaysWrittenEvenWithOmitNullsTrue() throws Exception {
    // Use case: A null element of a nested list is written even when the type omits nulls, since dropping it would
    // shift positions.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Catalog");
      Class<?> j = loader.loadClass("demo.internal.CatalogJSON");
      String json = """
          {"byCategory":{},"grid":[["x",null]]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void wholeMemberNullFollowsFieldConvention() throws Exception {
    // Use case: A deep-collection member the document omits is null on the parsed value, and is left out or written as
    // null according to the type's omit-nulls setting.
    try (var loader = (URLClassLoader) deep.loader()) {
      // A type that omits nulls leaves the member out.
      Class<?> tc = loader.loadClass("demo.Catalog");
      Class<?> jc = loader.loadClass("demo.internal.CatalogJSON");
      Object oc = jc.getMethod("fromJSON", String.class).invoke(null, "{}");
      assertNull(tc.getMethod("byCategory").invoke(oc));
      assertEquals(jc.getMethod("toJSON", tc).invoke(null, oc), "{}");

      // A type that keeps nulls writes the member as null.
      Class<?> tk = loader.loadClass("demo.Keep");
      Class<?> jk = loader.loadClass("demo.internal.KeepJSON");
      Object ok = jk.getMethod("fromJSON", String.class).invoke(null, "{}");
      assertEquals(jk.getMethod("toJSON", tk).invoke(null, ok), """
          {"data":null}""");
    }
  }

  @Test
  public void namingStrategyAppliesToWireKeyOnly() throws Exception {
    // Use case: The naming strategy renames the member's own wire key and leaves the keys inside the map untouched.
    try (var loader = (URLClassLoader) deep.loader()) {
      Class<?> t = loader.loadClass("demo.Snake");
      Class<?> j = loader.loadClass("demo.internal.SnakeJSON");
      String json = """
          {"deep_data":{"someKey":[1]}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      var data = (java.util.Map<?, ?>) t.getMethod("deepData").invoke(o);
      assertEquals(data.get("someKey"), java.util.List.of(1));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }
}
