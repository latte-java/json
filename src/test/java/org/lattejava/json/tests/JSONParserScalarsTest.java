/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserScalarsTest {

  /** Hand-written observer that records every callback in order for inspection. */
  static final class RecorderObserver implements JSONObserver<Map<String, Object>> {
    final Map<String, Object> map = new LinkedHashMap<>();
    final List<String> callLog = new ArrayList<>();

    @Override public JSONArrayObserver<?> beginArray(String key) { throw new AssertionError("no array expected"); }
    @Override public JSONObserver<?> beginObject(String key)     { throw new AssertionError("no nested object expected"); }
    @Override public void bigInteger(String key, BigInteger value) { callLog.add("bigInteger:" + key); map.put(key, value); }
    @Override public void bool(String key, boolean value)          { callLog.add("bool:" + key); map.put(key, value); }
    @Override public void decimal(String key, BigDecimal value)    { callLog.add("decimal:" + key); map.put(key, value); }
    @Override public Map<String, Object> finish()                  { callLog.add("finish"); return map; }
    @Override public void integer(String key, long value)          { callLog.add("integer:" + key); map.put(key, value); }
    @Override public void nullValue(String key)                    { callLog.add("nullValue:" + key); map.put(key, null); }
    @Override public void object(String key, Object value)         { callLog.add("object:" + key); map.put(key, value); }
    @Override public void string(String key, String value)         { callLog.add("string:" + key); map.put(key, value); }
    @Override public void array(String key, Object value)          { callLog.add("array:" + key); map.put(key, value); }
  }

  static <T> T parse(String json, JSONObserver<T> obs) {
    return new JSONParser().parse(json, obs);
  }

  @Test
  public void emptyObject() {
    // Use case: An empty object delivers no members and only finishes the observer.
    var r = new RecorderObserver();
    parse("{}", r);
    assertTrue(r.map.isEmpty());
    assertEquals(r.callLog, List.of("finish"));
  }

  @Test
  public void singleStringMember() {
    // Use case: A string member is delivered under its key.
    var r = new RecorderObserver();
    parse("""
        {
          "name": "Alice"
        }""", r);
    assertEquals(r.map.get("name"), "Alice");
  }

  @Test
  public void twoMembersDifferentTypes() {
    // Use case: A string member and a number member are each delivered under their own key with their own type.
    var r = new RecorderObserver();
    parse("""
        {
          "name": "Alice",
          "age": 30
        }""", r);
    assertEquals(r.map.get("name"), "Alice");
    assertEquals(r.map.get("age"), 30L);
  }

  @Test
  public void integerLongFastPath() {
    // Use case: Zero, a negative and the longest digit run that still fits the fast path are all delivered as longs.
    var r = new RecorderObserver();
    parse("""
        {
          "a": 0,
          "b": -1,
          "c": 999999999999999999
        }""", r);
    assertEquals(r.map.get("a"), 0L);
    assertEquals(r.map.get("b"), -1L);
    assertEquals(r.map.get("c"), 999999999999999999L);
    assertEquals(r.callLog, List.of("integer:a", "integer:b", "integer:c", "finish"));
  }

  @Test
  public void integerOverEighteenDigitsBecomesBigInteger() {
    // Use case: An integer with a digit run past the long fast path is delivered as a big integer.
    var r = new RecorderObserver();
    parse("""
        {
          "big": 99999999999999999999
        }""", r);
    assertEquals(r.map.get("big"), new BigInteger("99999999999999999999"));
  }

  @Test
  public void numberWithDecimalBecomesBigDecimal() {
    // Use case: A number with a fraction is delivered as a big decimal.
    var r = new RecorderObserver();
    parse("""
        {
          "d": 12.5
        }""", r);
    assertEquals(r.map.get("d"), new BigDecimal("12.5"));
  }

  @DataProvider
  public Object[][] decimalTexts() {
    return new Object[][]{
        {"0.0"}, {"-0.0"}, {"0.0000"}, {"12.50"}, {"-12.5"}, {"1e3"}, {"1E+3"}, {"-1e-3"}, {"1.5e-7"}, {"0e5"},
        {"0.001e2"}, {"1.0e-999"}, {"1e1000"}, {"0.0010030090270812437"}, {"0.00000000000000000001"},
        {"1234567890.12345678"}, {"12345678901234567.8"}, {"99999999999999999.9"}, {"123456789012345678.0"},
        {"999999999999999999.9"}, {"0.1234567890123456789"}, {"1234567890123456789.5e-3"},
        {"123456789012345678901234567890.123"}
    };
  }

  @Test(dataProvider = "decimalTexts")
  public void numberWithFractionOrExponentKeepsItsExactValueAndScale(String text) {
    // Use case: A decimal of any length is delivered as the value and scale its text spells out.
    var r = new RecorderObserver();
    parse("""
        {
          "d": {{number}}
        }""".replace("{{number}}", text), r);
    assertEquals(r.map.get("d"), new BigDecimal(text));
  }

  @Test
  public void keyWordReadsTheSameBytesAnywhereInTheInput() {
    // Use case: A key's bytes read as the same word, first byte lowest and nothing past its length, whether the
    // key sits mid-input or within a word of the end.
    byte[] src = new byte[24];
    for (int i = 0; i < src.length; i++) {
      src[i] = (byte) (0x91 + i * 7);
    }

    for (int offset = 0; offset < src.length; offset++) {
      for (int length = 1; length <= Math.min(8, src.length - offset); length++) {
        long expected = 0;
        for (int i = 0; i < length; i++) {
          expected |= (src[offset + i] & 0xFFL) << (8 * i);
        }
        assertEquals(JSONParser.keyWord(src, offset, length), expected, "offset [" + offset + "] length [" + length + "]");
      }
    }
  }

  @Test
  public void numberWithExponentBecomesBigDecimal() {
    // Use case: A number with an exponent is delivered as a big decimal.
    var r = new RecorderObserver();
    parse("""
        {
          "d": 1e3
        }""", r);
    assertEquals(r.map.get("d"), new BigDecimal("1e3"));
  }

  @Test
  public void booleansAndNull() {
    // Use case: The true, false and null literals are delivered as booleans and as a present key with a null value.
    var r = new RecorderObserver();
    parse("""
        {
          "t": true,
          "f": false,
          "n": null
        }""", r);
    assertEquals(r.map.get("t"), Boolean.TRUE);
    assertEquals(r.map.get("f"), Boolean.FALSE);
    assertTrue(r.map.containsKey("n"));
    assertNull(r.map.get("n"));
  }

  @Test
  public void stringEscapesParsed() {
    // Use case: Escaped quotes, backslashes and control-character escapes in a string are decoded.
    var r = new RecorderObserver();
    parse("""
        {
          "s": "a\\"b\\\\c\\nd\\t"
        }""", r);
    assertEquals(r.map.get("s"), "a\"b\\c\nd\t");
  }

  @Test
  public void unicodeEscape() {
    // Use case: A unicode escape is decoded to the character it names.
    var r = new RecorderObserver();
    parse("""
        {
          "s": "\\u0041"
        }""", r);
    assertEquals(r.map.get("s"), "A");
  }

  @Test
  public void surrogatePair() {
    // Use case: A high and low surrogate escape pair is decoded to one supplementary character.
    var r = new RecorderObserver();
    parse("""
        {
          "s": "\\uD83D\\uDE00"
        }""", r);
    assertEquals(r.map.get("s"), "😀");
  }

  @Test
  public void whitespaceTolerated() {
    // Use case: Whitespace around the document and around every token is ignored.
    var r = new RecorderObserver();
    parse("""

          {  "a"  :  1  ,  "b"  :  2  }
        """, r);
    assertEquals(r.map.get("a"), 1L);
    assertEquals(r.map.get("b"), 2L);
  }

  @Test
  public void parseFromBytesUtf8() {
    // Use case: The byte-array entry point decodes multi-byte UTF-8 in a string value.
    var r = new RecorderObserver();
    byte[] bytes = """
        {
          "s": "héllo"
        }""".getBytes(StandardCharsets.UTF_8);
    new JSONParser().parse(bytes, r);
    assertEquals(r.map.get("s"), "héllo");
  }
}
