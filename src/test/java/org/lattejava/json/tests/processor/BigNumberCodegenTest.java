/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class BigNumberCodegenTest {
  static ProcessorHarness.Result extras;

  @BeforeClass
  public void compileOnce() throws Exception {
    extras = ProcessorHarness.compile("extras");
    assertTrue(extras.success(),
        "extras fixture must compile (all new types supported); diagnostics: "
        + extras.diagnostics());
  }

  @Test(dataProvider = "companions")
  public void companionsGeneratedForAllExtras(String companion) {
    // Use case: Each annotated type in the fixture gets a compiled companion class.
    assertTrue(java.nio.file.Files.exists(extras.outputDir().resolve("demo/internal/" + companion + ".class")),
        "expected generated companion [" + companion + "]");
  }

  @DataProvider
  public Object[][] companions() {
    return new Object[][]{{"BagJSON"}, {"IdsJSON"}, {"TimesJSON"}};
  }

  @Test
  public void roundTripsBag() throws Exception {
    // Use case: A big integer past the long range and a decimal bind to their exact values and are written back
    // unchanged.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> bag  = loader.loadClass("demo.Bag");
      Class<?> bagJson = loader.loadClass("demo.internal.BagJSON");
      String json = """
          {"big":99999999999999999999,"money":12.34}""";
      Object obj = bagJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(bag.getMethod("big").invoke(obj), new java.math.BigInteger("99999999999999999999"));
      assertEquals(bag.getMethod("money").invoke(obj), new java.math.BigDecimal("12.34"));
      assertEquals(bagJson.getMethod("toJSON", bag).invoke(null, obj), json);
    }
  }

  @Test
  public void bigDecimalAcceptsIntegerJson() throws Exception {
    // Use case: A JSON integer binds to both a big integer member and a big decimal member.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> bag  = loader.loadClass("demo.Bag");
      Class<?> bagJson = loader.loadClass("demo.internal.BagJSON");
      Object obj = bagJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"big":5,"money":7}""");
      assertEquals(bag.getMethod("big").invoke(obj), new java.math.BigInteger("5"));
      assertEquals(bag.getMethod("money").invoke(obj), new java.math.BigDecimal("7"));
    }
  }

  @Test
  public void bigIntegerRejectsFractionalJson() throws Exception {
    // Use case: A JSON number with a fraction is rejected for a big integer member with an error naming the value.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> bagJson = loader.loadClass("demo.internal.BagJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> bagJson.getMethod("fromJSON", String.class).invoke(null, """
              {"big":1.5,"money":2}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Value [1.5] is not an integer for [BigInteger]");
    }
  }
}
