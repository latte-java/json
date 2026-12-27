/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class ObserverReuseCodegenTest {
  private static ProcessorHarness.Result reuse;

  @BeforeClass
  public void compileOnce() throws Exception {
    reuse = ProcessorHarness.compile("reuse");
    assertTrue(reuse.success(), "fixture compile must succeed; " + reuse.diagnostics());
  }

  @DataProvider
  public Object[][] arrays() {
    return new Object[][]{
        {"""
            {"beans":[{"count":7,"name":"a"},{},{"count":8}]}""", """
            {"beans":[{"count":7,"name":"a"},{"count":0},{"count":8}]}"""},
        {"""
            {"builts":[{"count":7,"name":"a"},{},{"name":"b"}]}""", """
            {"builts":[{"count":7,"name":"a"},{"count":0},{"count":0,"name":"b"}]}"""},
        {"""
            {"ctors":[{"count":7,"name":"a"},{},{"name":"b"}]}""", """
            {"ctors":[{"name":"a","count":7},{"count":0},{"name":"b","count":0}]}"""},
        {"""
            {"extras":[{"name":"a","x":1,"y":[2]},{},{"z":3}]}""", """
            {"extras":[{"name":"a","x":1,"y":[2]},{},{"z":3}]}"""},
        {"""
            {"recs":[{"name":"a","count":7,"flag":true,"ratio":0.5,"tags":["t"]},{},{"name":"b"}]}""", """
            {"recs":[{"name":"a","count":7,"flag":true,"ratio":0.5,"tags":["t"]},{"count":0,"flag":false,"ratio":0.0},\
            {"name":"b","count":0,"flag":false,"ratio":0.0}]}"""}
    };
  }

  @Test(dataProvider = "arrays")
  public void elementDoesNotInheritMembersFromTheElementBeforeIt(String json, String expected) throws Exception {
    // Use case: Each object in an array starts from its defaults, so a member it leaves out is not filled from the
    // element read before it, and an earlier element keeps its own values.
    try (var loader = (URLClassLoader) reuse.loader()) {
      Class<?> type = loader.loadClass("demo.internal.HolderJSON");
      Object holder = type.getMethod("fromJSON", String.class).invoke(null, json);
      Method toJSON = Arrays.stream(type.getMethods()).filter(m -> m.getName().equals("toJSON")).findFirst().orElseThrow();
      assertEquals(toJSON.invoke(null, holder), expected);
    }
  }

  @Test
  public void rawTextOfEachElementIsItsOwn() throws Exception {
    // Use case: A member holding the verbatim text of its object gets the text of its own array element.
    String json = """
        {"texts":[{"name":"a"},{},{"name":"c"}]}""";
    try (var loader = (URLClassLoader) reuse.loader()) {
      Object holder = loader.loadClass("demo.internal.HolderJSON").getMethod("fromJSON", String.class).invoke(null, json);
      List<?> texts = (List<?>) holder.getClass().getMethod("texts").invoke(holder);
      List<String> seen = new ArrayList<>();
      for (Object text : texts) {
        seen.add(text.getClass().getMethod("name").invoke(text) + "=" + text.getClass().getMethod("text").invoke(text));
      }

      assertEquals(seen, List.of("""
          a={"name":"a"}""", "null={}", """
          c={"name":"c"}"""));
    }
  }
}
