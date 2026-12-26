/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class DoubleCodegenTest {
  private static final String[] NUMBERS = {
      "0.0", "-0.0", "6.25", "-123.456e-7", "1e22", "1e23", "0.0010030090270812437", "9007199254740993.0",
      "18014398509481990.0", "1.7976931348623157e308", "2.2250738585072014e-308", "4.9e-324", "1e-400",
      "123456789012345678901.5", "0.1234567890123456789012345"
  };
  private static ProcessorHarness.Result doubles;

  @BeforeClass
  public void compileOnce() throws Exception {
    doubles = ProcessorHarness.compile("doubles");
    assertTrue(doubles.success(), "fixture compile must succeed; " + doubles.diagnostics());
  }

  @DataProvider
  public Object[][] members() {
    String plain = """
        {"value":{{number}}}""";
    Object[][] targets = {
        {"demo.internal.ReadingJSON", "value", plain},
        {"demo.internal.ReadingJSON", "boxed", """
            {"boxed":{{number}}}"""},
        {"demo.internal.ReadingBeanJSON", "getValue", plain},
        {"demo.internal.ReadingClassJSON", "getValue", plain},
        {"demo.internal.ReadingBuiltJSON", "value", plain},
        {"demo.internal.GaugeJSON", "value", """
            {"type":"level","value":{{number}}}"""}
    };

    List<Object[]> rows = new ArrayList<>();
    for (Object[] target : targets) {
      for (String number : NUMBERS) {
        rows.add(new Object[]{target[0], target[1], ((String) target[2]).replace("{{number}}", number), number});
      }
    }
    return rows.toArray(Object[][]::new);
  }

  @Test(dataProvider = "members")
  public void fractionalNumberBindsToTheNearestDouble(String companion, String accessor, String json, String number)
      throws Exception {
    // Use case: A number with a fraction or exponent binds to a double member on every kind of target as the
    // correctly rounded value, with a negative zero read as zero.
    try (var loader = (URLClassLoader) doubles.loader()) {
      Object parsed = loader.loadClass(companion).getMethod("fromJSON", String.class).invoke(null, json);
      Object value = parsed.getClass().getMethod(accessor).invoke(parsed);
      assertEquals(value, new BigDecimal(number).doubleValue());
    }
  }
}
