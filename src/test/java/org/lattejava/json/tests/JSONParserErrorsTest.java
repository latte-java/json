/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserErrorsTest {

  static JSONProcessingException parseAndCatch(String json) {
    return expectThrows(JSONProcessingException.class, () -> new JSONParser().parse(json, new AnyObjectObserver()));
  }

  @Test
  public void topLevelArrayRejected() {
    // Use case: A document whose top-level value is an array is rejected, since only a top-level object is accepted.
    var e = parseAndCatch("[1,2,3]");
    assertEquals(e.getMessage(), "Expected top-level JSON object but found [[] at path [$] position [0]");
  }

  @Test
  public void topLevelStringRejected() {
    // Use case: A document whose top-level value is a string is rejected, since only a top-level object is accepted.
    var e = parseAndCatch("\"hi\"");
    assertEquals(e.getMessage(), "Expected top-level JSON object but found [\"] at path [$] position [0]");
  }

  @Test
  public void emptyInputRejected() {
    // Use case: An empty document is rejected as empty input.
    var e = parseAndCatch("");
    assertEquals(e.getMessage(), "Empty input at path [$] position [0]");
  }

  @Test
  public void trailingContentRejected() {
    // Use case: Anything after the closing brace of the top-level object is rejected.
    var e = parseAndCatch("{}garbage");
    assertEquals(e.getMessage(), "Trailing content after JSON value at path [$] position [2]");
  }

  @Test
  public void pathRecordedForNestedScalar() {
    // Use case: A failure inside a nested object reports the dotted path to the failing member.
    var e = parseAndCatch("""
        {"a":{"b":@}}""");
    assertEquals(e.getMessage(), "Unexpected character [@] at path [$.a.b] position [10]");
  }

  @Test
  public void pathRecordedForArrayIndex() {
    // Use case: A failure inside an array reports the path with the failing element's index.
    var e = parseAndCatch("""
        {"xs":[1,@]}""");
    assertEquals(e.getMessage(), "Unexpected character [@] at path [$.xs[1]] position [9]");
  }

  @Test
  public void unterminatedStringRejected() {
    // Use case: A string value with no closing quote is rejected as unterminated.
    var e = parseAndCatch("""
        {"s":"hello""");
    assertEquals(e.getMessage(), "Unterminated string at path [$.s] position [11]");
  }

  @Test
  public void invalidEscapeRejected() {
    // Use case: A backslash followed by a character JSON does not define as an escape is rejected, naming the escape.
    var e = parseAndCatch("""
        {"s":"\\x"}""");
    assertEquals(e.getMessage(), "Invalid escape [\\x] at path [$.s] position [6]");
  }

  @Test
  public void truncatedUnicodeEscapeRejected() {
    // Use case: A unicode escape cut short by the closing quote is rejected as truncated, at the member's path.
    var e = parseAndCatch("""
        {"s":"\\u00"}""");
    assertEquals(e.getMessage(), "Truncated \\u escape at path [$.s] position [10]");
  }

  @Test
  public void loneHighSurrogateRejected() {
    // Use case: A high surrogate escape with no low surrogate after it is rejected, naming the surrogate.
    var e = parseAndCatch("""
        {"s":"\\uD83D"}""");
    assertEquals(e.getMessage(), "Lone high surrogate [\\ud83d] at path [$.s] position [12]");
  }

  @Test
  public void numberDotWithoutFractionRejected() {
    // Use case: A number with a decimal point and no digits after it is rejected at the member's path.
    var e = parseAndCatch("""
        {"d":1.}""");
    assertEquals(e.getMessage(), "Number has [.] with no fractional digits at path [$.d] position [7]");
  }

  @Test
  public void numberExponentWithoutDigitsRejected() {
    // Use case: A number with an exponent marker and no exponent digits is rejected at the member's path.
    var e = parseAndCatch("""
        {"d":1e}""");
    assertEquals(e.getMessage(), "Number has exponent marker with no exponent digits at path [$.d] position [7]");
  }

  @Test
  public void incompleteNumberInAnArrayReportsTheElement() {
    // Use case: A number left incomplete inside an array is rejected at the element's path.
    var e = parseAndCatch("""
        {"xs":[1,2.]}""");
    assertEquals(e.getMessage(), "Number has [.] with no fractional digits at path [$.xs[1]] position [11]");
  }

  @Test
  public void wrongDelimiterAfterACompleteValueReportsTheObject() {
    // Use case: A complete value followed by the wrong closing delimiter is rejected at the enclosing object's path.
    var e = parseAndCatch("""
        {"a":1]""");
    assertEquals(e.getMessage(), "Expected [,] or [}] but found []] at path [$] position [6]");
  }

  @Test
  public void unterminatedObjectRejected() {
    // Use case: A document that ends before the object's closing brace is rejected as an unterminated object.
    var e = parseAndCatch("""
        {"a":1""");
    assertEquals(e.getMessage(), "Unterminated object at path [$] position [6]");
  }

  @Test
  public void unterminatedArrayRejected() {
    // Use case: A document that ends before an array's closing bracket is rejected as an unterminated array.
    var e = parseAndCatch("""
        {"xs":[1,2""");
    assertEquals(e.getMessage(), "Unterminated array at path [$.xs] position [10]");
  }

  @Test
  public void nullInputRejected() {
    // Use case: A null string input is rejected with an error saying so, not a null pointer failure.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse((String) null, new AnyObjectObserver()));
    assertEquals(e.getMessage(), "Input string is null");
  }

  @Test
  public void nullBytesRejected() {
    // Use case: A null byte-array input is rejected with an error saying so, not a null pointer failure.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse((byte[]) null, new AnyObjectObserver()));
    assertEquals(e.getMessage(), "Input bytes are null");
  }

  @Test
  public void nullObserverRejected() {
    // Use case: A null observer is rejected with an error saying so, not a null pointer failure.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse("{}", null));
    assertEquals(e.getMessage(), "Observer is null");
  }

  @Test
  public void maxNestingDepthEnforced() {
    // Use case: A document nested deeper than the default limit is rejected with the nesting-depth error.
    StringBuilder open = new StringBuilder();
    StringBuilder close = new StringBuilder();
    for (int i = 0; i < 70; i++) {
      open.append("{\"x\":");
      close.append("}");
    }
    open.append("1");
    var e = parseAndCatch(open.append(close).toString());
    assertTrue(e.getMessage().startsWith("Maximum nesting depth [64] exceeded at path ["), e.getMessage());
  }

  @Test
  public void longOrControlKeysAreBoundedInTheErrorPath() {
    // Use case: A key quoted in an error path is cut off past the display limit and has control characters escaped.
    String json = """
        {"{{key}}":{"a\\nb":tru}}""".replace("{{key}}", "K".repeat(5000));
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse(json, new AnyObjectObserver()));
    assertEquals(e.getMessage(), "Invalid literal at path [$." + "K".repeat(100) + "....a\\u000ab] position [5012]");
  }

  @Test
  public void rejectedDuplicateKeyIsBoundedInTheError() {
    // Use case: A repeated key quoted by the reject policy is cut off past the display limit.
    String key = "K".repeat(5000);
    String json = """
        {"{{key}}":1,"{{key}}":2}""".replace("{{key}}", key);
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.REJECT).build());
    var e = expectThrows(JSONProcessingException.class, () -> parser.parse(json, new AnyObjectObserver()));
    String shown = "K".repeat(100) + "...";
    assertEquals(e.getMessage(), "Duplicate JSON key [" + shown + "] at path [$." + shown + "] position [10009]");
  }
}
