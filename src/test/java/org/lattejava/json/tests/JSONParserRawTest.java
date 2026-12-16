/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserRawTest {
  /** Collects the decoded raw span of every JSON object the parser reports, in completion order. */
  static final class Recorder implements JSONObserver<String> {
    private final List<String> spans;

    Recorder(List<String> spans) {
      this.spans = spans;
    }

    @Override public JSONArrayObserver<?> beginArray(String key) { return new ArrayRecorder(spans); }
    @Override public JSONObjectHandler beginObject(String key) { return new Recorder(spans); }
    @Override public void bigInteger(String key, BigInteger value) { }
    @Override public void bool(String key, boolean value) { }
    @Override public void decimal(String key, BigDecimal value) { }
    @Override public String finish() { return null; }
    @Override public void integer(String key, long value) { }
    @Override public void nullValue(String key) { }
    @Override public void object(String key, Object value) { }
    @Override public void raw(byte[] src, int start, int end) {
      spans.add(new String(src, start, end - start, StandardCharsets.UTF_8));
    }
    @Override public void string(String key, String value) { }
    @Override public void array(String key, Object value) { }
  }

  static final class ArrayRecorder implements JSONArrayObserver<String> {
    private final List<String> spans;

    ArrayRecorder(List<String> spans) {
      this.spans = spans;
    }

    @Override public JSONArrayObserver<?> beginArray() { return new ArrayRecorder(spans); }
    @Override public JSONObjectHandler beginObject() { return new Recorder(spans); }
    @Override public void bigInteger(BigInteger value) { }
    @Override public void bool(boolean value) { }
    @Override public void decimal(BigDecimal value) { }
    @Override public String finish() { return null; }
    @Override public void integer(long value) { }
    @Override public void nullValue() { }
    @Override public void object(Object value) { }
    @Override public void string(String value) { }
    @Override public void array(Object value) { }
  }

  private static List<String> spansOf(String json) {
    List<String> spans = new ArrayList<>();
    new JSONParser().parse(json, new Recorder(spans));
    return spans;
  }

  @Test
  public void flatObjectReportsWholeInput() {
    // Use case: A flat document reports one raw span covering the whole object.
    String json = """
        {"a":1}""";
    assertEquals(spansOf(json), List.of(json));
  }

  @Test
  public void interiorWhitespaceAndKeyOrderPreserved() {
    // Use case: The raw span is the verbatim text, with interior whitespace and member order untouched.
    String json = """
        { "b" : 2,  "a" : 1 }""";
    assertEquals(spansOf(json), List.of(json));
  }

  @Test
  public void surroundingWhitespaceExcluded() {
    // Use case: Whitespace before and after the object is left out of its raw span.
    assertEquals(spansOf("""

          {"a":1}\t\s
        """), List.of("""
        {"a":1}"""));
  }

  @Test
  public void emptyObjectReportsBraces() {
    // Use case: An empty object reports a span holding just its braces.
    assertEquals(spansOf("{}"), List.of("{}"));
  }

  @Test
  public void nestedObjectsReportedInnerFirst() {
    // Use case: A nested object reports its own span before the object that encloses it.
    String json = """
        {"x":{"y":1}}""";
    assertEquals(spansOf(json), List.of("""
        {"y":1}""", json));
  }

  @Test
  public void emptyNestedObjectReported() {
    // Use case: An empty nested object reports its own span before the enclosing one.
    String json = """
        {"x":{}}""";
    assertEquals(spansOf(json), List.of("{}", json));
  }

  @Test
  public void arrayElementObjectsEachReported() {
    // Use case: Each object inside an array reports its own span, in order, before the enclosing object.
    String json = """
        {"a":[{"i":1},{"i":2}]}""";
    assertEquals(spansOf(json), List.of("""
        {"i":1}""", """
        {"i":2}""", json));
  }

  @Test
  public void spanIsByteAccurateAcrossMultiByteCharacters() {
    // Use case: Span offsets count bytes, so a multi-byte character ahead of a nested object does not shift its span.
    String json = """
        {"k":"é€漢","x":{"y":1}}""";
    assertEquals(spansOf(json), List.of("""
        {"y":1}""", json));
  }

  @Test
  public void spanIsByteAccurateAcrossEscapedBraces() {
    // Use case: Braces and an escaped quote inside a string value are not taken for the object's own delimiters.
    String json = """
        {"k":"a{b}c\\"d","x":{"y":1}}""";
    assertEquals(spansOf(json), List.of("""
        {"y":1}""", json));
  }

  @Test
  public void byteOverloadReportsSameSpan() {
    // Use case: The byte-array entry point reports the same span as the string one.
    String json = """
        {"a":1}""";
    List<String> spans = new ArrayList<>();
    new JSONParser().parse(json.getBytes(StandardCharsets.UTF_8), new Recorder(spans));
    assertEquals(spans, List.of(json));
  }

  @Test
  public void rawNotDeliveredWhenObjectParseFails() {
    // Use case: An object whose parse fails partway reports no raw span, since the span is delivered only at its
    // closing brace.
    List<String> spans = new ArrayList<>();
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {"a": bogus}""", new Recorder(spans)));
    assertEquals(e.getMessage(), "Unexpected character [b] at path [$.a] position [6]");
    assertTrue(spans.isEmpty(), "raw must not be delivered for an object whose parse failed");
  }
}
