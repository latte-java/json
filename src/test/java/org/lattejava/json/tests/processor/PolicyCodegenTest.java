/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class PolicyCodegenTest {
  static ProcessorHarness.Result policies;

  @BeforeClass
  public void compileOnce() throws Exception {
    policies = ProcessorHarness.compile("policies");
    assertTrue(policies.success(), policies.diagnostics().toString());
  }

  @Test
  public void readOnlySerializedNotDeserialized() throws Exception {
    // Use case: On parse a read-only or ignored member is left unset while write-only and ordinary members are bound.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> t = loader.loadClass("demo.Directions");
      Class<?> j = loader.loadClass("demo.internal.DirectionsJSON");
      // readOnly + writeOnly + ignored all parse-absent; only `both` and `readOnly` round on the read side.
      Object o = j.getMethod("fromJSON", String.class)
          .invoke(null, """
              {
                "both": "b",
                "readOnly": "r",
                "writeOnly": "w",
                "ignored": "i"
              }""");
      // readOnly is NOT deserialized -> stays null; writeOnly IS deserialized; ignored is NOT.
      assertEquals(t.getMethod("both").invoke(o), "b");
      assertNull(t.getMethod("readOnly").invoke(o), "readOnly must not be read from input");
      assertEquals(t.getMethod("writeOnly").invoke(o), "w");
      assertNull(t.getMethod("ignored").invoke(o), "ignored must not be read from input");
    }
  }

  @Test
  public void serializeOmitsWriteOnlyAndIgnored() throws Exception {
    // Use case: On write a read-only member is included and write-only and ignored members are left out.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> t = loader.loadClass("demo.Directions");
      Class<?> j = loader.loadClass("demo.internal.DirectionsJSON");
      Object o = t.getConstructor(String.class, String.class, String.class, String.class, java.util.List.class)
          .newInstance("b", "r", "w", "i", null);
      // readOnly IS serialized; writeOnly and ignored are NOT; null tags list is omitted.
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"both":"b","readOnly":"r"}""");
    }
  }

  @Test
  public void readOnlyListSerializedNotDeserialized() throws Exception {
    // Use case: A read-only collection member is written but never read from the document.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> t = loader.loadClass("demo.Directions");
      Class<?> j = loader.loadClass("demo.internal.DirectionsJSON");
      // readOnly gates collection members the same way as scalars: serialized, never read from input.
      Object o = j.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"both":"b","tags":["a","b"]}""");
      assertEquals(t.getMethod("both").invoke(o), "b");
      assertNull(t.getMethod("tags").invoke(o), "readOnly tags must not be read from input");
      Object out = t.getConstructor(String.class, String.class, String.class, String.class, java.util.List.class)
          .newInstance("b", "r", "w", "i", java.util.List.of("x", "y"));
      assertEquals(j.getMethod("toJSON", t).invoke(null, out),
          """
              {"both":"b","readOnly":"r","tags":["x","y"]}""");
    }
  }

  @Test
  public void formatRoundTripsCustomPatterns() throws Exception {
    // Use case: Members with a custom date pattern or an epoch instant format read into the right values and write back
    // unchanged.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> t = loader.loadClass("demo.Times");
      Class<?> j = loader.loadClass("demo.internal.TimesJSON");
      String json = """
          {"date":"03/14/2026","stamp":"2026-03-14T09:26:53","millis":1741944413000,"seconds":1741944413}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("date").invoke(o), java.time.LocalDate.of(2026, 3, 14));
      assertEquals(t.getMethod("millis").invoke(o), java.time.Instant.ofEpochMilli(1741944413000L));
      assertEquals(t.getMethod("seconds").invoke(o), java.time.Instant.ofEpochSecond(1741944413L));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void epochInstantsAreJSONIntegers() throws Exception {
    // Use case: Epoch-formatted instants are written as bare JSON integers.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> j = loader.loadClass("demo.internal.TimesJSON");
      Class<?> t = loader.loadClass("demo.Times");
      Object o = t.getConstructor(java.time.LocalDate.class, java.time.LocalDateTime.class,
              java.time.Instant.class, java.time.Instant.class)
          .newInstance(java.time.LocalDate.of(2026, 1, 1), java.time.LocalDateTime.of(2026, 1, 1, 0, 0, 0),
              java.time.Instant.ofEpochMilli(1000L), java.time.Instant.ofEpochSecond(2L));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"date":"01/01/2026","stamp":"2026-01-01T00:00:00","millis":1000,"seconds":2}""");
    }
  }

  @Test
  public void formatOnInstantUsesZonedFormatter() throws Exception {
    // Use case: A custom pattern on an instant member reads and writes in UTC.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> t = loader.loadClass("demo.Stamped");
      Class<?> j = loader.loadClass("demo.internal.StampedJSON");
      String json = """
          {"at":"2026-03-14T09:26:53Z"}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("at").invoke(o), java.time.Instant.parse("2026-03-14T09:26:53Z"));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  /** Values for the {@code EPOCH_SECONDS} member of {@code Times} that are JSON numbers but not valid instants. */
  @DataProvider
  public Object[][] invalidEpochSeconds() {
    return new Object[][]{
        {"999999999999999999", "Value [999999999999999999] is out of range for [Instant]"},
        {"-999999999999999999", "Value [-999999999999999999] is out of range for [Instant]"},
        {"1741944413.5", "Key [seconds] of type [Times] cannot be read from a JSON number"},
        {"12345678901234567890", "Key [seconds] of type [Times] cannot be read from a JSON number"},
        {"\"1741944413\"", "Key [seconds] of type [Times] cannot be read from a JSON string"}
    };
  }

  @Test(dataProvider = "invalidEpochSeconds")
  public void invalidEpochSecondsAreAParseFailure(String value, String message) throws Exception {
    // Use case: An epoch value outside the instant range or of the wrong JSON type fails the parse with the library's
    // exception.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> j = loader.loadClass("demo.internal.TimesJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> j.getMethod("fromJSON", String.class).invoke(null, """
              {"seconds":{{value}}}""".replace("{{value}}", value)));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertEquals(e.getCause().getMessage(), message);
    }
  }

  /** Companion, key and a string that does not match the member's pattern, with the error it must produce. */
  @DataProvider
  public Object[][] invalidFormattedValues() {
    return new Object[][]{
        {"Times", "date", "nope", "Value [nope] is not a valid LocalDate"},
        {"Times", "date", "13/45/2026", "Value [13/45/2026] is not a valid LocalDate"},
        {"Times", "date", "", "Value [] is not a valid LocalDate"},
        {"Times", "stamp", "2026-03-14", "Value [2026-03-14] is not a valid LocalDateTime"},
        {"Stamped", "at", "2026-03-14", "Value [2026-03-14] is not a valid Instant"}
    };
  }

  @Test(dataProvider = "invalidFormattedValues")
  public void invalidFormattedValueIsAParseFailure(String type, String key, String value, String message) throws Exception {
    // Use case: A string that does not match a member's custom pattern fails the parse with the library's exception.
    try (var loader = (URLClassLoader) policies.loader()) {
      Class<?> j = loader.loadClass("demo.internal." + type + "JSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> j.getMethod("fromJSON", String.class).invoke(null, """
              {"{{key}}":"{{value}}"}""".replace("{{key}}", key).replace("{{value}}", value)));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), message);
    }
  }
}
