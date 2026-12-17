/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * {@code @JSONField(asNumber = true)}: a user type carried as a bare JSON number, read through its {@code of(long)},
 * {@code of(int)}, or numeric constructor and written through its {@code longValue()} or {@code intValue()}.
 */
public class NumberConvertibleCodegenTest {
  static ProcessorHarness.Result numbers;

  private static Object parse(ClassLoader loader, String type, String json) throws Exception {
    return loader.loadClass("demo.internal." + type + "JSON").getMethod("fromJSON", String.class).invoke(null, json);
  }

  private static String write(ClassLoader loader, String type, Object value) throws Exception {
    return (String) loader.loadClass("demo.internal." + type + "JSON")
        .getMethod("toJSON", loader.loadClass("demo." + type)).invoke(null, value);
  }

  private static Object constant(ClassLoader loader, String name) throws Exception {
    return loader.loadClass("demo.CoseAlgorithmIdentifier").getField(name).get(null);
  }

  @BeforeClass
  public void compileOnce() throws Exception {
    numbers = ProcessorHarness.compile("numberconv");
    assertTrue(numbers.success(), numbers.diagnostics().toString());
  }

  @Test
  public void readsAndWritesTheBareNumber() throws Exception {
    // Use case: A listed value is read through the type's factory as its interned constant and written back as a bare
    // JSON number.
    try (var loader = (URLClassLoader) numbers.loader()) {
      String json = """
          {"kid":"k1","alg":-7}""";
      Object key = parse(loader, "Key", json);
      assertSame(loader.loadClass("demo.Key").getMethod("alg").invoke(key), constant(loader, "ES256"));
      assertEquals(write(loader, "Key", key), json);
    }
  }

  @Test
  public void unlistedValueRoundTrips() throws Exception {
    // Use case: A value the type's constants do not list is built by its factory and written back unchanged.
    try (var loader = (URLClassLoader) numbers.loader()) {
      String json = """
          {"alg":-65535}""";
      Object key = parse(loader, "Key", json);
      Object alg = loader.loadClass("demo.Key").getMethod("alg").invoke(key);
      assertEquals(alg.getClass().getMethod("intValue").invoke(alg), -65535);
      assertEquals(write(loader, "Key", key), json);
    }
  }

  @Test
  public void collectionsConvertTheirElements() throws Exception {
    // Use case: On a list or map member the opt-in converts each element, listed or not, and the collection
    // round-trips.
    try (var loader = (URLClassLoader) numbers.loader()) {
      String json = """
          {"algs":[-7,-257,-8],"byKid":{"a":-257}}""";
      Object key = parse(loader, "Key", json);
      var algs = (List<?>) loader.loadClass("demo.Key").getMethod("algs").invoke(key);
      assertSame(algs.get(0), constant(loader, "ES256"));
      assertSame(algs.get(1), constant(loader, "RS256"));
      assertEquals(algs.get(2).getClass().getMethod("intValue").invoke(algs.get(2)), -8);
      var byKid = (Map<?, ?>) loader.loadClass("demo.Key").getMethod("byKid").invoke(key);
      assertSame(byKid.get("a"), constant(loader, "RS256"));
      assertEquals(write(loader, "Key", key), json);
    }
  }

  @Test
  public void nullAndAbsentReadAsNullAndAreOmitted() throws Exception {
    // Use case: A null or absent member reads as null without calling the factory and is left out of the written
    // document when nulls are omitted.
    try (var loader = (URLClassLoader) numbers.loader()) {
      Class<?> t = loader.loadClass("demo.Key");

      // The key is present and null.
      Object key = parse(loader, "Key", """
          {
            "kid": "k1",
            "alg": null
          }""");
      assertNull(t.getMethod("alg").invoke(key));
      assertEquals(write(loader, "Key", key), """
          {"kid":"k1"}""");

      // The key is absent.
      key = parse(loader, "Key", """
          {"kid":"k1"}""");
      assertNull(t.getMethod("alg").invoke(key));
    }
  }

  @Test
  public void nullsAreWrittenWhenKept() throws Exception {
    // Use case: With nulls kept, a null member and a null list element are written as null and round-trip.
    try (var loader = (URLClassLoader) numbers.loader()) {
      String json = """
          {"alg":null,"algs":[null,-7]}""";
      Object kept = parse(loader, "Kept", json);
      var algs = (List<?>) loader.loadClass("demo.Kept").getMethod("algs").invoke(kept);
      assertNull(algs.get(0));
      assertEquals(write(loader, "Kept", kept), json);
    }
  }

  @Test
  public void eachReadAndWriteShapeRoundTrips() throws Exception {
    // Use case: A long constructor, an interning long factory, and an int constructor are each used to read, with a
    // factory preferred over a constructor and long over int, and each value is written back unchanged.
    try (var loader = (URLClassLoader) numbers.loader()) {
      Class<?> t = loader.loadClass("demo.Counters");
      String json = """
          {"serial":3000000000,"ticket":1,"priority":5}""";
      Object counters = parse(loader, "Counters", json);
      Object serial = t.getMethod("serial").invoke(counters);
      assertEquals(serial.getClass().getMethod("longValue").invoke(serial), 3000000000L);
      assertSame(t.getMethod("ticket").invoke(counters), loader.loadClass("demo.Ticket").getField("ONE").get(null));
      Object priority = t.getMethod("priority").invoke(counters);
      assertEquals(priority.getClass().getMethod("intValue").invoke(priority), 5);
      assertEquals(write(loader, "Counters", counters), json);
    }
  }

  /** A document that cannot be read: the type to read it as, the document, and the error. */
  @DataProvider
  public Object[][] unreadable() {
    return new Object[][]{
        {"Key", """
            {"alg":"-7"}""", "Key [alg] of type [Key] cannot be read from a JSON string"},
        {"Key", """
            {"alg":"ES256"}""", "Key [alg] of type [Key] cannot be read from a JSON string"},
        {"Key", """
            {"alg":true}""", "Key [alg] of type [Key] cannot be read from a JSON boolean"},
        {"Key", """
            {"alg":{"value":-7}}""", "Key [alg] of type [Key] cannot be read from a JSON object"},
        {"Key", """
            {"alg":[-7]}""", "Key [alg] of type [Key] cannot be read from a JSON array"},
        {"Key", """
            {"algs":["-7"]}""", "unexpected JSON string for element type [demo.CoseAlgorithmIdentifier]"},
        {"Key", """
            {"alg":1.5}""", "Value [1.5] out of range or not an integer for [long]"},
        {"Key", """
            {"alg":123456789012345678901234567890}""", "Value [123456789012345678901234567890] out of range for [long]"},
        {"Key", """
            {"alg":3000000000}""", "Value [3000000000] is not a valid [CoseAlgorithmIdentifier]"},
        {"Counters", """
            {"serial":-1}""", "Value [-1] is not a valid [Serial]"},
        {"Counters", """
            {"ticket":0}""", "Value [0] is not a valid [Ticket]"},
    };
  }

  @Test(dataProvider = "unreadable")
  public void unreadableValueFailsTheParse(String type, String json, String message) throws Exception {
    // Use case: A non-number, a fraction, a number past the factory's range, or a value the factory rejects fails the
    // parse with an error naming the problem.
    try (var loader = (URLClassLoader) numbers.loader()) {
      var e = expectThrows(InvocationTargetException.class, () -> parse(loader, type, json));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertEquals(e.getCause().getMessage(), message);
    }
  }

  /** Each non-record target: the type its companion reads, the member's accessor, and a document to read. */
  @DataProvider
  public Object[][] targets() {
    return new Object[][]{
        {"Holder", "getAlg", """
            {"alg":-257}"""},
        {"Pair", "getAlg", """
            {"kid":"k1","alg":-257}"""},
        {"Built", "alg", """
            {"alg":-257}"""},
        {"Credential", "alg", """
            {"type":"public-key","alg":-257}"""},
    };
  }

  @Test(dataProvider = "targets")
  public void everyTargetReadsAndWritesTheNumber(String type, String accessor, String json) throws Exception {
    // Use case: Beans, constructor classes, builder classes, and sealed subtypes each read the member through its
    // factory and write it as a bare number.
    try (var loader = (URLClassLoader) numbers.loader()) {
      Object value = parse(loader, type, json);
      assertSame(value.getClass().getMethod(accessor).invoke(value), constant(loader, "RS256"));
      assertEquals(write(loader, type, value), json);
    }
  }

  @Test
  public void eachDirectionNeedsOnlyItsHalf() throws Exception {
    // Use case: A read-only member whose type only has the accessor is written, and a write-only member whose type
    // only has the factory is read.
    try (var loader = (URLClassLoader) numbers.loader()) {
      Class<?> t = loader.loadClass("demo.Directional");

      // The read-only member is written through its accessor.
      Object out = loader.loadClass("demo.OnlyIntValue").getMethod("make", int.class).invoke(null, 5);
      Object value = t.getConstructors()[0].newInstance(out, null);
      assertEquals(write(loader, "Directional", value), """
          {"out":5}""");

      // The write-only member is read through its factory and never written.
      value = parse(loader, "Directional", """
          {"in":3}""");
      Object in = t.getMethod("in").invoke(value);
      assertEquals(in.getClass().getMethod("number").invoke(in), 3);
      assertEquals(write(loader, "Directional", value), "{}");
    }
  }
}
