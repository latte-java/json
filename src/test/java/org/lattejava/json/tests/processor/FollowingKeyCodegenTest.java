/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class FollowingKeyCodegenTest {
  private static ProcessorHarness.Result following;

  @BeforeClass
  public void compileOnce() throws Exception {
    following = ProcessorHarness.compile("following");
    assertTrue(following.success(), "fixture compile must succeed; " + following.diagnostics());
  }

  @DataProvider
  public Object[][] documents() {
    return new Object[][]{
        // A primitive member is always written, so only the members after it carry their comma.
        {"demo.internal.MixedJSON", """
            {"first":"a","count":1,"last":"b"}"""},
        {"demo.internal.MixedJSON", """
            {"count":1,"last":"b"}"""},
        {"demo.internal.MixedJSON", """
            {"first":"a","count":1}"""},
        {"demo.internal.MixedJSON", """
            {"count":1}"""},
        {"demo.internal.MixedBeanJSON", """
            {"count":1,"first":"a","last":"b"}"""},
        {"demo.internal.MixedBeanJSON", """
            {"count":1,"last":"b"}"""},
        {"demo.internal.MixedBeanJSON", """
            {"count":1}"""},
        // No member is always written, so any of them can be the first.
        {"demo.internal.NullableJSON", """
            {"first":"a","last":"b"}"""},
        {"demo.internal.NullableJSON", """
            {"last":"b"}"""},
        {"demo.internal.NullableJSON", """
            {"first":"a"}"""},
        {"demo.internal.NullableJSON", """
            {}"""},
        // Nulls are written, so every member after the first is always preceded by one.
        {"demo.internal.NullsJSON", """
            {"first":"a","last":"b"}"""},
        {"demo.internal.NullsJSON", """
            {"first":null,"last":"b"}"""},
        {"demo.internal.NullsJSON", """
            {"first":null,"last":null}"""},
        // The discriminator is always written first.
        {"demo.internal.ShapeJSON", """
            {"type":"leaf","first":"a","last":"b"}"""},
        {"demo.internal.ShapeJSON", """
            {"type":"leaf","last":"b"}"""},
        {"demo.internal.ShapeJSON", """
            {"type":"leaf"}"""}
    };
  }

  @Test(dataProvider = "documents")
  public void membersAreSeparatedWhicheverOfThemAreWritten(String companion, String json) throws Exception {
    // Use case: A value written back is the document it was read from, whichever members are null or left out.
    try (var loader = (URLClassLoader) following.loader()) {
      Class<?> type = loader.loadClass(companion);
      Object value = type.getMethod("fromJSON", String.class).invoke(null, json);
      Method toJSON = Arrays.stream(type.getMethods()).filter(m -> m.getName().equals("toJSON")).findFirst().orElseThrow();
      assertEquals(toJSON.invoke(null, value), json);
    }
  }

  @Test
  public void prettyOutputBreaksTheLineAfterTheCommaOfAFollowingMember() throws Exception {
    // Use case: The indented form puts each member on its own line, including members whose key carries the comma.
    String json = """
        {"first":"a","count":1,"last":"b"}""";
    try (var loader = (URLClassLoader) following.loader()) {
      Class<?> type = loader.loadClass("demo.internal.MixedJSON");
      Object value = type.getMethod("fromJSON", String.class).invoke(null, json);
      Method pretty = Arrays.stream(type.getMethods()).filter(m -> m.getName().equals("toPrettyString")).findFirst().orElseThrow();
      assertEquals(pretty.invoke(null, value), """
          {
            "first": "a",
            "count": 1,
            "last": "b"
          }""");
    }
  }
}
