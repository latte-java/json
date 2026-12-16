/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class ListCodegenTest {
  static ProcessorHarness.Result coll;

  @BeforeClass
  public void compileOnce() throws Exception {
    coll = ProcessorHarness.compile("collections");
    assertTrue(coll.success(),
        "collections fixture must compile; diagnostics: " + coll.diagnostics());
  }

  @Test(dataProvider = "companions")
  public void companionsGenerated(String companion) {
    // Use case: Each annotated type in the fixture gets a compiled companion class.
    assertTrue(java.nio.file.Files.exists(coll.outputDir().resolve("demo/internal/" + companion + ".class")),
        "expected companion [" + companion + "]");
  }

  @DataProvider
  public Object[][] companions() {
    return new Object[][]{{"ListsJSON"}, {"SetsJSON"}, {"MapsJSON"}};
  }

  @Test
  public void roundTripsLists() throws Exception {
    // Use case: Lists of strings, boxed integers and UUIDs bind element by element and are written back unchanged.
    try (var loader = (URLClassLoader) coll.loader()) {
      Class<?> lists = loader.loadClass("demo.Lists");
      Class<?> listsJson = loader.loadClass("demo.internal.ListsJSON");
      String json = """
          {"tags":["a","b"],"nums":[1,2,3],"ids":["00000000-0000-0000-0000-000000000001"]}""";
      Object o = listsJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(lists.getMethod("tags").invoke(o), java.util.List.of("a", "b"));
      assertEquals(lists.getMethod("nums").invoke(o), java.util.List.of(1, 2, 3));
      assertEquals(listsJson.getMethod("toJSON", lists).invoke(null, o), json);
    }
  }

  @Test
  public void emptyListRoundTrips() throws Exception {
    // Use case: An empty array binds to an empty list and is written back as an empty array.
    try (var loader = (URLClassLoader) coll.loader()) {
      Class<?> lists = loader.loadClass("demo.Lists");
      Class<?> listsJson = loader.loadClass("demo.internal.ListsJSON");
      Object o = listsJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"tags":[],"nums":[],"ids":[]}""");
      assertEquals(lists.getMethod("tags").invoke(o), java.util.List.of());
      assertEquals(listsJson.getMethod("toJSON", lists).invoke(null, o),
          """
              {"tags":[],"nums":[],"ids":[]}""");
    }
  }

  @Test
  public void nullNumericElementIsPreserved() throws Exception {
    // Use case: A null element in a list of boxed numbers survives a round trip in its position.
    try (var loader = (URLClassLoader) coll.loader()) {
      Class<?> lists = loader.loadClass("demo.Lists");
      Class<?> listsJson = loader.loadClass("demo.internal.ListsJSON");
      String json = """
          {"tags":[],"nums":[1,null,3],"ids":[]}""";
      Object o = listsJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(listsJson.getMethod("toJSON", lists).invoke(null, o), json);
    }
  }

  @Test
  public void nullListOmittedByDefault() throws Exception {
    // Use case: A null list member is left out of the output.
    try (var loader = (URLClassLoader) coll.loader()) {
      Class<?> lists = loader.loadClass("demo.Lists");
      Class<?> listsJson = loader.loadClass("demo.internal.ListsJSON");
      Object o = lists.getConstructor(java.util.List.class, java.util.List.class, java.util.List.class)
          .newInstance(java.util.List.of("x"), null, null);
      assertEquals(listsJson.getMethod("toJSON", lists).invoke(null, o), """
          {"tags":["x"]}""");
    }
  }
}
