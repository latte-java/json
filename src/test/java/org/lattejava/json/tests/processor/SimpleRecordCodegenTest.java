/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class SimpleRecordCodegenTest {

  private static ProcessorHarness.Result simple;

  @BeforeClass
  public void compileOnce() throws Exception {
    simple = ProcessorHarness.compile("simple");
    assertTrue(simple.success(), "fixture compile must succeed; " + simple.diagnostics());
  }

  @Test
  public void serializesUserToJSONStringInDeclarationOrder() throws Exception {
    // Use case: A record is written with its components in declaration order.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object user = userClass.getConstructor(String.class, int.class, String.class)
          .newInstance("Alice", 30, "alice@example.com");
      String json = (String) userJson.getMethod("toJSON", userClass).invoke(null, user);
      assertEquals(json, """
          {"name":"Alice","age":30,"email":"alice@example.com"}""");
    }
  }

  @Test
  public void toJSONBytesMatchesToJSON() throws Exception {
    // Use case: The byte output of a record is the UTF-8 encoding of its string output.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object user = userClass.getConstructor(String.class, int.class, String.class)
          .newInstance("Bob", 1, "b@x.io");
      String s = (String) userJson.getMethod("toJSON", userClass).invoke(null, user);
      byte[] b = (byte[]) userJson.getMethod("toJSONBytes", userClass).invoke(null, user);
      assertEquals(new String(b, StandardCharsets.UTF_8), s);
    }
  }

  @Test
  public void omitsNullStringByDefault() throws Exception {
    // Use case: A null string component is left out of the output.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object user = userClass.getConstructor(String.class, int.class, String.class)
          .newInstance("Cara", 7, null);
      String json = (String) userJson.getMethod("toJSON", userClass).invoke(null, user);
      assertEquals(json, """
          {"name":"Cara","age":7}""");
    }
  }

  @Test
  public void serializesAllPrimitiveKinds() throws Exception {
    // Use case: Every primitive kind and its boxed form is written as a bare JSON literal.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> p     = loader.loadClass("demo.Primitives");
      Class<?> pJson = loader.loadClass("demo.internal.PrimitivesJSON");
      Object obj = p.getConstructor(boolean.class, byte.class, short.class, int.class,
              long.class, float.class, double.class, Integer.class, Long.class)
          .newInstance(true, (byte) 1, (short) 2, 3, 4L, 5.5f, 6.25d, 7, 8L);
      String json = (String) pJson.getMethod("toJSON", p).invoke(null, obj);
      assertEquals(json, """
          {"flag":true,"b":1,"s":2,"i":3,"l":4,"f":5.5,"d":6.25,"boxedInt":7,"boxedLong":8}""");
    }
  }

  @Test
  public void omitsNullBoxedFieldsByDefault() throws Exception {
    // Use case: Null boxed components are left out of the output.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> p     = loader.loadClass("demo.Primitives");
      Class<?> pJson = loader.loadClass("demo.internal.PrimitivesJSON");
      Object obj = p.getConstructor(boolean.class, byte.class, short.class, int.class,
              long.class, float.class, double.class, Integer.class, Long.class)
          .newInstance(true, (byte) 1, (short) 2, 3, 4L, 5.5f, 6.25d, null, null);
      String json = (String) pJson.getMethod("toJSON", p).invoke(null, obj);
      assertEquals(json, """
          {"flag":true,"b":1,"s":2,"i":3,"l":4,"f":5.5,"d":6.25}""");
    }
  }

  @Test
  public void roundTripsUser() throws Exception {
    // Use case: A record binds each component from its key and is written back as the same document.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object parsed = userJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"name":"Alice","age":30,"email":"alice@example.com"}""");
      assertEquals(userClass.getMethod("name").invoke(parsed), "Alice");
      assertEquals(userClass.getMethod("age").invoke(parsed), 30);
      assertEquals(userClass.getMethod("email").invoke(parsed), "alice@example.com");
      String reser = (String) userJson.getMethod("toJSON", userClass).invoke(null, parsed);
      assertEquals(reser, """
          {"name":"Alice","age":30,"email":"alice@example.com"}""");
    }
  }

  @Test
  public void roundTripsAllPrimitiveKinds() throws Exception {
    // Use case: Every primitive kind and its boxed form binds to its exact Java type and is written back unchanged.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> p     = loader.loadClass("demo.Primitives");
      Class<?> pJson = loader.loadClass("demo.internal.PrimitivesJSON");
      String json = """
          {"flag":true,"b":1,"s":2,"i":3,"l":4,"f":5.5,"d":6.25,"boxedInt":7,"boxedLong":8}""";
      Object obj = pJson.getMethod("fromJSON", String.class).invoke(null, json);

      // Verify each component's value and Java type.
      assertEquals(p.getMethod("flag").invoke(obj), true);
      assertEquals(p.getMethod("b").invoke(obj), (byte) 1);
      assertEquals(p.getMethod("s").invoke(obj), (short) 2);
      assertEquals(p.getMethod("i").invoke(obj), 3);
      assertEquals(p.getMethod("l").invoke(obj), 4L);
      assertEquals(p.getMethod("f").invoke(obj), 5.5f);
      assertEquals(p.getMethod("d").invoke(obj), 6.25d);
      assertEquals(p.getMethod("boxedInt").invoke(obj), 7);
      assertEquals(p.getMethod("boxedLong").invoke(obj), 8L);

      // Write it back.
      assertEquals(pJson.getMethod("toJSON", p).invoke(null, obj), json);
    }
  }

  @Test
  public void missingPrimitiveKeyLeavesJavaDefault() throws Exception {
    // Use case: A component the document omits takes its Java default: zero for a primitive, null for a reference.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userClass = loader.loadClass("demo.User");
      Class<?> userJson  = loader.loadClass("demo.internal.UserJSON");
      Object parsed = userJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"name":"OnlyName"}""");
      assertEquals(userClass.getMethod("name").invoke(parsed), "OnlyName");
      assertEquals(userClass.getMethod("age").invoke(parsed), 0);
      assertNull(userClass.getMethod("email").invoke(parsed));
    }
  }

  @Test
  public void intOverflowThrowsJSONProcessingException() throws Exception {
    // Use case: A number too large for an int component is rejected with an error naming the value.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> userJson = loader.loadClass("demo.internal.UserJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> userJson.getMethod("fromJSON", String.class).invoke(null, """
              {"name":"X","age":99999999999999999999}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Value [99999999999999999999] out of range for [int]");
    }
  }

  /** A floating-point key and a number whose magnitude is past what the key's type can hold. */
  @DataProvider
  public Object[][] nonFiniteNumbers() {
    String wideInteger = "9".repeat(400);
    return new Object[][]{
        {"d", "1e400", "Value [1E+400] out of range for [double]"},
        {"d", "-1e400", "Value [-1E+400] out of range for [double]"},
        {"d", wideInteger, "Value [" + wideInteger + "] out of range for [double]"},
        {"f", "1e39", "Value [1E+39] out of range for [float]"},
        {"f", "-3.5e38", "Value [-3.5E+38] out of range for [float]"},
        {"f", "1" + "0".repeat(39), "Value [1" + "0".repeat(39) + "] out of range for [float]"}
    };
  }

  @Test(dataProvider = "nonFiniteNumbers")
  public void numberPastTheFloatingPointRangeIsRejected(String key, String value, String message) throws Exception {
    // Use case: A number too large for a float or double component is rejected rather than bound as infinity.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> pJson = loader.loadClass("demo.internal.PrimitivesJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> pJson.getMethod("fromJSON", String.class).invoke(null, """
              {"{{key}}":{{value}}}""".replace("{{key}}", key).replace("{{value}}", value)));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), message);
    }
  }

  @Test
  public void largestFiniteFloatingPointValuesAreAccepted() throws Exception {
    // Use case: The largest value each floating-point type can hold still binds, as a decimal and as a plain integer.
    try (var loader = (URLClassLoader) simple.loader()) {
      Class<?> p = loader.loadClass("demo.Primitives");
      Class<?> pJson = loader.loadClass("demo.internal.PrimitivesJSON");
      Object parsed = pJson.getMethod("fromJSON", String.class).invoke(null, """
          {"d":1.7976931348623157e308,"f":3.4028235e38}""");
      assertEquals(p.getMethod("d").invoke(parsed), Double.MAX_VALUE);
      assertEquals(p.getMethod("f").invoke(parsed), Float.MAX_VALUE);

      parsed = pJson.getMethod("fromJSON", String.class).invoke(null, """
          {"d":{{digits}},"f":{{digits}}}""".replace("{{digits}}", "1" + "0".repeat(38)));
      assertEquals(p.getMethod("d").invoke(parsed), 1e38d);
      assertEquals(p.getMethod("f").invoke(parsed), 1e38f);
    }
  }
}
