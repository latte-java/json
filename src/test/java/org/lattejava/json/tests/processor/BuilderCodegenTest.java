/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class BuilderCodegenTest {
  static ProcessorHarness.Result builders;

  private static Object parse(ClassLoader loader, String json) throws Exception {
    return loader.loadClass("demo.internal.TokenJSON").getMethod("fromJSON", String.class).invoke(null, json);
  }

  @Test
  public void aBuilderMethodFailurePropagatesUnchanged() throws Exception {
    try (var loader = (URLClassLoader) builders.loader()) {
      var e = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "x-y": 1
          }"""));
      assertEquals(e.getCause().getClass(), IllegalArgumentException.class);
      assertEquals(e.getCause().getMessage(), "Claim [x-y] is reserved");
    }
  }

  @Test
  public void anAbsentOrNullKeyClearsTheBuilderDefault() throws Exception {
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      // The builder defaults kind; a parsed value reflects the document alone, so writing with nulls omitted and
      // reading back cannot resurrect the default.
      assertNull(t.getMethod("kind").invoke(parse(loader, """
          {"id":"a"}""")));
      assertNull(t.getMethod("kind").invoke(parse(loader, """
          {
            "id": "a",
            "kind": null
          }""")));
    }
  }

  @BeforeClass
  public void compileOnce() throws Exception {
    builders = ProcessorHarness.compile("builders");
    assertTrue(builders.success(), builders.diagnostics().toString());
  }

  @Test
  public void ignoredFluentMethodIsNotAMember() throws Exception {
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Object o = parse(loader, """
          {
            "id": "a",
            "from": "z"
          }""");
      assertEquals(((Map<?, ?>) t.getMethod("claims").invoke(o)).get("from"), "z");
    }
  }

  @Test
  public void readsThroughTheBuilderAndRoundTrips() throws Exception {
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      String json = """
          {"count":3,"id":"a","kind":"k","tag_list":["x","y"],"n":42,"o":{"k":"v"}}""";
      Object o = parse(loader, json);
      assertEquals(t.getMethod("count").invoke(o), 3);
      assertEquals(t.getMethod("id").invoke(o), "a");
      assertEquals(t.getMethod("kind").invoke(o), "k");
      assertEquals(t.getMethod("tags").invoke(o), List.of("x", "y"));
      assertEquals(t.getMethod("claims").invoke(o), Map.of("n", 42L, "o", Map.of("k", "v")));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void wrongTypedMemberIsRejected() throws Exception {
    try (var loader = (URLClassLoader) builders.loader()) {
      var e = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {"id":7}"""));
      assertEquals(e.getCause().getMessage(), "Key [id] of type [Token] cannot be read from a JSON number");
    }
  }
}
