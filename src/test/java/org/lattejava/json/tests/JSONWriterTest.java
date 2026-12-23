/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONWriterTest {
  @Test
  public void anyMemberNaturalShapes() {
    // Use case: Dynamic values of every supported type are written in their natural JSON form.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.any("s", "x");
    w.any("b", true);
    w.any("l", 42L);
    w.any("bi", new BigInteger("99999999999999999999"));
    w.any("bd", new BigDecimal("1.50"));
    w.any("d", 0.25d);
    w.any("map", new LinkedHashMap<>(Map.of("inner", 1L)));
    w.any("list", List.of("a", 2L));
    w.endObject();
    assertEquals(w.finishString(),
        """
            {"s":"x","b":true,"l":42,"bi":99999999999999999999,"bd":1.50,"d":0.25,"map":{"inner":1},"list":["a",2]}""");
  }

  @Test
  public void anyMemberNullOmittedWhenOmitNulls() {
    // Use case: A null dynamic value is left out when the writer omits nulls.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.any("gone", null);
    w.string("kept", "v");
    w.endObject();
    assertEquals(w.finishString(), """
        {"kept":"v"}""");
  }

  @Test
  public void anyMemberRejectsUnsupportedType() {
    // Use case: A dynamic value of an unsupported type fails the write with an error naming the type.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    try {
      var e = expectThrows(JSONProcessingException.class, () -> w.any("bad", new Object()));
      assertEquals(e.getMessage(), "Unsupported catch-all value type [class java.lang.Object]");
    } finally {
      w.finishBytes();
    }
  }

  @Test
  public void arrayElementNullsAlwaysEmitted() {
    // Use case: Null array elements are written even when the writer omits nulls, since dropping them would shift
    // positions.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.key("a");
    w.beginArray();
    w.stringElement("x");
    w.stringElement(null);
    w.integerElement((Long) null);
    w.nullElement();
    w.endArray();
    w.endObject();
    assertEquals(w.finishString(), """
        {"a":["x",null,null,null]}""");
  }

  @Test
  public void controlCharactersEscapeAsLowercaseHex() {
    // Use case: Control characters with no short escape are written as lowercase hex escapes.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.string("c", "\u0001\u001F");
    w.endObject();
    assertEquals(w.finishString(), """
        {"c":"\\u0001\\u001f"}""");
  }

  @Test
  public void deeplyNestedFirstTrackingPastSixtyFourLevels() {
    // Use case: Nesting deeper than the first-member bitmask holds still places separators correctly.
    JSONWriter w = JSONWriter.acquire(true);
    int levels = 70;
    w.beginObject();
    for (int i = 0; i < levels; i++) {
      w.key("n");
      w.beginObject();
    }
    w.string("leaf", "v");
    for (int i = 0; i < levels; i++) {
      w.endObject();
    }
    w.endObject();
    String json = w.finishString();
    assertTrue(json.startsWith("""
        {"n":{"n":"""));
    assertTrue(json.endsWith("""
        {"leaf":"v"}{{closers}}""".replace("{{closers}}", "}".repeat(levels))));
  }

  @Test
  public void emptyContainers() {
    // Use case: Empty objects and arrays are written with nothing between their brackets.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.endObject();
    assertEquals(w.finishString(), "{}");

    w = JSONWriter.acquire(true);
    w.beginObject();
    w.key("a");
    w.beginArray();
    w.endArray();
    w.key("o");
    w.beginObject();
    w.endObject();
    w.endObject();
    assertEquals(w.finishString(), """
        {"a":[],"o":{}}""");
  }

  @Test
  public void encodedKeyHoldsQuotedEscapedKeyAndColon() {
    // Use case: A key is encoded once, with its quotes, escapes, UTF-8 bytes and colon, for reuse on every write.
    assertEquals(new String(JSONWriter.encodeKey("name"), StandardCharsets.UTF_8), """
        "name":""");
    assertEquals(new String(JSONWriter.encodeKey("a\"b\\c\n"), StandardCharsets.UTF_8), """
        "a\\"b\\\\c\\n":""");
    assertEquals(new String(JSONWriter.encodeKey("caf\u00e9\ud83d\ude00"), StandardCharsets.UTF_8), """
        "caf\u00e9\ud83d\ude00":""");
  }

  @Test
  public void encodedKeyNullsFollowOmitNulls() {
    // Use case: A null member written with an encoded key is left out or written as null, as the writer is set.
    byte[] gone = JSONWriter.encodeKey("gone");
    JSONWriter omitting = JSONWriter.acquire(true);
    omitting.beginObject();
    writeNullMembers(omitting, gone);
    omitting.string(JSONWriter.encodeKey("kept"), "v");
    omitting.endObject();
    assertEquals(omitting.finishString(), """
        {"kept":"v"}""");

    JSONWriter keeping = JSONWriter.acquire(false);
    keeping.beginObject();
    writeNullMembers(keeping, gone);
    keeping.endObject();
    assertEquals(keeping.finishString(), """
        {"gone":null,"gone":null,"gone":null,"gone":null,"gone":null,"gone":null,"gone":null,"gone":null,"gone":null,\
        "gone":null,"gone":null}""");
  }

  @Test(dataProvider = "prettyModes")
  public void encodedKeysWriteTheSameJSONAsStringKeys(boolean pretty) {
    // Use case: Every member method writes the same output for an encoded key as for the same key as a String.
    JSONWriter strings = JSONWriter.acquire(true, pretty);
    strings.beginObject();
    strings.any("any", List.of("a", 2L));
    strings.any("anyMap", new LinkedHashMap<>(Map.of("inner", 1L)));
    strings.bigInteger("bigInteger", new BigInteger("99999999999999999999"));
    strings.bool("bool", true);
    strings.bool("boolBoxed", Boolean.FALSE);
    strings.decimal("bigDecimal", new BigDecimal("1.50"));
    strings.decimal("double", 0.25d);
    strings.decimal("doubleBoxed", Double.valueOf(0.5d));
    strings.decimal("floatBoxed", Float.valueOf(1.5f));
    strings.instant("instant", Instant.parse("2026-06-12T00:00:00Z"));
    strings.integer("long", 42L);
    strings.integer("number", Integer.valueOf(7));
    strings.key("nested").beginObject().string("caf\u00e9", "x").endObject();
    strings.string("string", "v");
    strings.uuid("uuid", UUID.fromString("00000000-0000-0000-0000-000000000001"));
    strings.endObject();
    String expected = strings.finishString();

    JSONWriter encoded = JSONWriter.acquire(true, pretty);
    encoded.beginObject();
    encoded.any(JSONWriter.encodeKey("any"), List.of("a", 2L));
    encoded.any(JSONWriter.encodeKey("anyMap"), new LinkedHashMap<>(Map.of("inner", 1L)));
    encoded.bigInteger(JSONWriter.encodeKey("bigInteger"), new BigInteger("99999999999999999999"));
    encoded.bool(JSONWriter.encodeKey("bool"), true);
    encoded.bool(JSONWriter.encodeKey("boolBoxed"), Boolean.FALSE);
    encoded.decimal(JSONWriter.encodeKey("bigDecimal"), new BigDecimal("1.50"));
    encoded.decimal(JSONWriter.encodeKey("double"), 0.25d);
    encoded.decimal(JSONWriter.encodeKey("doubleBoxed"), Double.valueOf(0.5d));
    encoded.decimal(JSONWriter.encodeKey("floatBoxed"), Float.valueOf(1.5f));
    encoded.instant(JSONWriter.encodeKey("instant"), Instant.parse("2026-06-12T00:00:00Z"));
    encoded.integer(JSONWriter.encodeKey("long"), 42L);
    encoded.integer(JSONWriter.encodeKey("number"), Integer.valueOf(7));
    encoded.key(JSONWriter.encodeKey("nested")).beginObject().string(JSONWriter.encodeKey("caf\u00e9"), "x").endObject();
    encoded.string(JSONWriter.encodeKey("string"), "v");
    encoded.uuid(JSONWriter.encodeKey("uuid"), UUID.fromString("00000000-0000-0000-0000-000000000001"));
    encoded.endObject();
    assertEquals(encoded.finishString(), expected);
  }

  @Test
  public void encodedKeysWritePrettyAndCompactForms() {
    // Use case: An encoded key gets the comma between members, and in pretty mode its own line and a space after the colon.
    byte[] a = JSONWriter.encodeKey("a");
    byte[] b = JSONWriter.encodeKey("b");
    JSONWriter compact = JSONWriter.acquire(true);
    compact.beginObject().integer(a, 1L).string(b, "x").endObject();
    assertEquals(compact.finishString(), """
        {"a":1,"b":"x"}""");

    JSONWriter pretty = JSONWriter.acquire(true, true);
    pretty.beginObject().integer(a, 1L).string(b, "x").endObject();
    assertEquals(pretty.finishString(), """
        {
          "a": 1,
          "b": "x"
        }""");
  }

  @Test
  public void escapingNamedAndQuoteBackslash() {
    // Use case: Quotes, backslashes and the named control characters are written with their short escapes.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.string("s", "a\"b\\c\bd\fe\nf\rg\th");
    w.endObject();
    assertEquals(w.finishString(), """
        {"s":"a\\"b\\\\c\\bd\\fe\\nf\\rg\\th"}""");
  }

  @Test
  public void finishBytesMatchesFinishString() {
    // Use case: The byte output is the UTF-8 encoding of the string output for the same writes.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.string("s", "héllo 🚀");
    w.endObject();
    String s = w.finishString();

    JSONWriter w2 = JSONWriter.acquire(true);
    w2.beginObject();
    w2.string("s", "héllo 🚀");
    w2.endObject();
    byte[] bytes = w2.finishBytes();
    assertEquals(new String(bytes, StandardCharsets.UTF_8), s);
  }

  @Test
  public void integerEdgeCases() {
    // Use case: The extreme, zero and negative long values are written as exact integers.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.integer("min", Long.MIN_VALUE);
    w.integer("max", Long.MAX_VALUE);
    w.integer("zero", 0L);
    w.integer("neg", -7L);
    w.endObject();
    assertEquals(w.finishString(),
        """
            {"min":-9223372036854775808,"max":9223372036854775807,"zero":0,"neg":-7}""");
  }

  @Test
  public void keyedNullsFollowOmitNulls() {
    // Use case: A null member is dropped by a writer that omits nulls and written as null by one that keeps them.
    JSONWriter omitting = JSONWriter.acquire(true);
    omitting.beginObject();
    omitting.string("gone", null);
    omitting.nullValue("alsoGone");
    omitting.bool("kept", true);
    omitting.endObject();
    assertEquals(omitting.finishString(), """
        {"kept":true}""");

    JSONWriter keeping = JSONWriter.acquire(false);
    keeping.beginObject();
    keeping.string("a", null);
    keeping.nullValue("b");
    keeping.endObject();
    assertEquals(keeping.finishString(), """
        {"a":null,"b":null}""");
  }

  @Test
  public void largeOutputGrowsAndSubsequentWriterStillWorks() {
    // Use case: Output larger than the cached buffer is written in full, and the next writer acquired on the thread
    // still works.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.key("a");
    w.beginArray();
    for (int i = 0; i < 50_000; i++) {
      w.integerElement(i);
    }
    w.endArray();
    w.endObject();
    String big = w.finishString();
    assertTrue(big.length() > 250_000);
    assertTrue(big.startsWith("""
        {"a":[0,1,2,"""));
    assertTrue(big.endsWith(",49999]}"));

    JSONWriter w2 = JSONWriter.acquire(true);
    w2.beginObject();
    w2.string("s", "after");
    w2.endObject();
    assertEquals(w2.finishString(), """
        {"s":"after"}""");
  }

  @Test
  public void nestedSharedWriter() {
    // Use case: Nested objects and arrays written through one shared writer form a single well-formed document.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.string("name", "outer");
    w.key("inner");
    w.beginObject();
    w.integer("i", 1L);
    w.endObject();
    w.key("list");
    w.beginArray();
    w.beginObject();
    w.integer("i", 2L);
    w.endObject();
    w.beginObject();
    w.integer("i", 3L);
    w.endObject();
    w.endArray();
    w.string("after", "z");
    w.endObject();
    assertEquals(w.finishString(),
        """
            {"name":"outer","inner":{"i":1},"list":[{"i":2},{"i":3}],"after":"z"}""");
  }

  @Test
  public void numbersAndBooleansAndDecimals() {
    // Use case: Big integers, decimals, floating-point values and booleans are written as bare JSON literals.
    JSONWriter w = JSONWriter.acquire(false);
    w.beginObject();
    w.bigInteger("b", new BigInteger("99999999999999999999"));
    w.decimal("d", new BigDecimal("12.5"));
    w.decimal("dd", 0.1d);
    w.decimal("f", 2.5f);
    w.integer("boxed", (Number) Integer.valueOf(9));
    w.bool("t", true);
    w.bool("boxedFalse", Boolean.FALSE);
    w.endObject();
    assertEquals(w.finishString(),
        """
            {"b":99999999999999999999,"d":12.5,"dd":0.1,"f":2.5,"boxed":9,"t":true,"boxedFalse":false}""");
  }

  @Test
  public void prettyDeepNestingPastSixtyFourLevels() {
    // Use case: Pretty output indents correctly at nesting deeper than the first-member bitmask holds.
    JSONWriter w = JSONWriter.acquire(true, true);
    int levels = 70;
    w.beginObject();
    for (int i = 0; i < levels; i++) {
      w.key("n");
      w.beginObject();
    }
    w.string("leaf", "v");
    for (int i = 0; i < levels; i++) {
      w.endObject();
    }
    w.endObject();
    String json = w.finishString();
    assertTrue(json.contains("\n" + " ".repeat(2 * (levels + 1)) + "\"leaf\": \"v\"\n"), json);
    assertTrue(json.endsWith("\n  }\n}"), json);
  }

  @Test
  public void prettyEmptyContainersStayInline() {
    // Use case: Pretty output keeps empty objects and arrays on one line.
    JSONWriter w = JSONWriter.acquire(true, true);
    w.beginObject();
    w.endObject();
    assertEquals(w.finishString(), "{}");

    w = JSONWriter.acquire(true, true);
    w.beginObject();
    w.key("a");
    w.beginArray();
    w.endArray();
    w.key("o");
    w.beginObject();
    w.endObject();
    w.endObject();
    assertEquals(w.finishString(), """
        {
          "a": [],
          "o": {}
        }""");
  }

  @Test
  public void prettyIndentsAnyMapsAndLists() {
    // Use case: Pretty output indents dynamic maps and lists like any other structure.
    JSONWriter w = JSONWriter.acquire(true, true);
    w.beginObject();
    w.any("map", new LinkedHashMap<>(Map.of("inner", 1L)));
    w.any("list", List.of("a", 2L));
    w.endObject();
    assertEquals(w.finishString(), """
        {
          "map": {
            "inner": 1
          },
          "list": [
            "a",
            2
          ]
        }""");
  }

  @Test
  public void prettyIndentsNestedObjectsAndArraysWithTwoSpaces() {
    // Use case: Pretty output indents each nesting level by two spaces.
    JSONWriter w = JSONWriter.acquire(true, true);
    w.beginObject();
    w.string("name", "outer");
    w.key("inner");
    w.beginObject();
    w.integer("i", 1L);
    w.endObject();
    w.key("list");
    w.beginArray();
    w.stringElement("x");
    w.nullElement();
    w.beginObject();
    w.integer("i", 2L);
    w.endObject();
    w.endArray();
    w.string("after", "z");
    w.endObject();
    assertEquals(w.finishString(), """
        {
          "name": "outer",
          "inner": {
            "i": 1
          },
          "list": [
            "x",
            null,
            {
              "i": 2
            }
          ],
          "after": "z"
        }""");
  }

  @Test
  public void prettyOmittedNullsLeaveNoDanglingSeparators() {
    // Use case: Pretty output with nulls omitted leaves no stray separators or blank lines.
    JSONWriter w = JSONWriter.acquire(true, true);
    w.beginObject();
    w.string("gone", null);
    w.string("kept", "v");
    w.nullValue("alsoGone");
    w.endObject();
    assertEquals(w.finishString(), """
        {
          "kept": "v"
        }""");

    JSONWriter allOmitted = JSONWriter.acquire(true, true);
    allOmitted.beginObject();
    allOmitted.string("gone", null);
    allOmitted.endObject();
    assertEquals(allOmitted.finishString(), "{}");
  }

  @Test(dataProvider = "finiteDoubles")
  public void doubleFormattingMatchesBigDecimalPlainString(double d) {
    // Use case: A finite double is written in plain decimal notation, never scientific.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.decimal("d", d);
    w.endObject();
    assertEquals(w.finishString(), """
        {"d":{{value}}}""".replace("{{value}}", BigDecimal.valueOf(d).toPlainString()));
  }

  /** Finite doubles: zeros, small and large magnitudes, the extremes, and values with long fractions. */
  @DataProvider
  public Object[][] finiteDoubles() {
    return new Object[][]{
        {0.0}, {-0.0}, {1.0}, {-1.0}, {0.1}, {0.25}, {2.5}, {1234.5678}, {-987.125}, {1e-3}, {9999999.0}, {1e7}, {1e20},
        {4.9e-324}, {1.7976931348623157e308}, {0.001003009027081244}, {1.0 / 3.0}
    };
  }

  @Test(dataProvider = "nonFiniteDoubles")
  public void doubleNonFiniteRejected(double d) {
    // Use case: A non-finite double fails the write, and once released the same cached writer is handed to the next
    // acquire.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    var e = expectThrows(JSONProcessingException.class, () -> w.decimal("d", d));
    assertEquals(e.getMessage(), "Cannot serialize non-finite number [" + d + "]");

    // A failed write is released by its caller, which hands the same cached writer to the next acquire.
    w.release();
    JSONWriter next = JSONWriter.acquire(true);
    assertSame(next, w);
    assertEquals(next.beginObject().endObject().finishString(), "{}");
  }

  @DataProvider
  public Object[][] nonFiniteDoubles() {
    return new Object[][]{{Double.NaN}, {Double.POSITIVE_INFINITY}, {Double.NEGATIVE_INFINITY}};
  }

  @Test(dataProvider = "instants")
  public void instantMatchesToString(Instant instant) {
    // Use case: An instant is written as its ISO-8601 string.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.instant("i", instant);
    w.endObject();
    assertEquals(w.finishString(), """
        {"i":"{{instant}}"}""".replace("{{instant}}", instant.toString()));
  }

  /** Instants at the calendar's edges and across every fractional-second width, plus a sweep around the epoch. */
  @DataProvider
  public Object[][] instants() {
    List<Instant> values = new ArrayList<>(List.of(
        Instant.EPOCH,
        Instant.parse("2026-06-12T08:30:00Z"),
        Instant.parse("1969-12-31T23:59:59Z"),
        Instant.parse("1582-10-15T00:00:00Z"),
        Instant.parse("0001-01-01T00:00:00Z"),
        Instant.parse("9999-12-31T23:59:59.999999999Z"),
        Instant.parse("+10000-01-01T00:00:00Z"),
        Instant.parse("-0001-06-15T12:00:00Z"),
        Instant.parse("2024-02-29T00:00:00Z"),
        Instant.MIN,
        Instant.MAX));
    for (int nano : new int[]{0, 1, 100, 120, 123, 1_000, 999_000, 1_000_000, 120_000_000, 999_999_999}) {
      values.add(Instant.EPOCH.plusNanos(nano));
      values.add(Instant.parse("2026-06-12T23:59:59Z").plusNanos(nano));
    }
    for (long epochSecond = -400L * 86400; epochSecond <= 400L * 86400; epochSecond += 86400 * 13 + 12345) {
      values.add(Instant.ofEpochSecond(epochSecond, 7_000_000));
    }
    return values.stream().map(instant -> new Object[]{instant}).toArray(Object[][]::new);
  }

  @Test(dataProvider = "uuids")
  public void uuidMatchesToString(UUID uuid) {
    // Use case: A UUID is written as its canonical string.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.uuid("u", uuid);
    w.endObject();
    assertEquals(w.finishString(), """
        {"u":"{{uuid}}"}""".replace("{{uuid}}", uuid.toString()));
  }

  @DataProvider
  public Object[][] uuids() {
    return new Object[][]{
        {new UUID(0L, 0L)},
        {new UUID(-1L, -1L)},
        {new UUID(0x0123456789ABCDEFL, 0xFEDCBA9876543210L)},
        {UUID.fromString("f47ac10b-58cc-4372-a567-0e02b2c3d479")},
        {new UUID(Long.MIN_VALUE, Long.MAX_VALUE)}
    };
  }

  @Test
  public void unicodeTwoThreeFourByteAndUnpairedSurrogate() {
    // Use case: Multi-byte characters are written as UTF-8 and an unpaired surrogate is replaced.
    JSONWriter w = JSONWriter.acquire(true);
    w.beginObject();
    w.string("two", "é");
    w.string("three", "性");
    w.string("four", "🚀");
    w.string("lone", "a\uD800b");
    w.endObject();
    byte[] bytes = w.finishBytes();
    String expected = """
        {"two":"é","three":"性","four":"🚀","lone":"a?b"}""";
    assertEquals(bytes, expected.getBytes(StandardCharsets.UTF_8));
  }

  @DataProvider
  public Object[][] prettyModes() {
    return new Object[][]{{false}, {true}};
  }

  private static void writeNullMembers(JSONWriter w, byte[] key) {
    w.any(key, null);
    w.bigInteger(key, null);
    w.bool(key, (Boolean) null);
    w.decimal(key, (BigDecimal) null);
    w.decimal(key, (Double) null);
    w.decimal(key, (Float) null);
    w.instant(key, null);
    w.integer(key, (Number) null);
    w.nullValue(key);
    w.string(key, null);
    w.uuid(key, null);
  }
}
