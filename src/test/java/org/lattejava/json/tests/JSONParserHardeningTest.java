/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserHardeningTest {

  @Test
  public void configBuilderRejectsInvalidCaps() {
    assertThrows(IllegalArgumentException.class, () -> JSONParserConfig.builder().maxNumberLength(0).build());
    assertThrows(IllegalArgumentException.class, () -> JSONParserConfig.builder().maxObjectMembers(0).build());
    assertThrows(IllegalArgumentException.class, () -> JSONParserConfig.builder().maxArrayElements(0).build());
    assertThrows(IllegalArgumentException.class, () -> JSONParserConfig.builder().maxNestingDepth(0).build());
    assertThrows(NullPointerException.class, () -> JSONParserConfig.builder().duplicateKeyPolicy(null).build());
  }

  @Test
  public void defaultParserKeepsLastOnDuplicateKeys() {
    // Use case: the zero-arg constructor preserves today's behavior -- no rejection, last value wins.
    var result = new JSONParser().parse("{\"a\":1,\"a\":2}", new AnyObjectObserver());
    assertEquals(result.get("a"), 2L);
  }

  @Test
  public void rejectPolicyThrowsOnDuplicateKey() {
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.REJECT).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"a\":1,\"a\":2}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Duplicate JSON key [a]"), e.getMessage());
  }

  @Test
  public void keepFirstPolicyKeepsEarliestValue() {
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.KEEP_FIRST).build());
    var result = parser.parse("{\"a\":1,\"a\":2,\"a\":3}", new AnyObjectObserver());
    assertEquals(result.get("a"), 1L);
  }

  @Test
  public void keepLastPolicyKeepsLatestValue() {
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.KEEP_LAST).build());
    var result = parser.parse("{\"a\":1,\"a\":2,\"a\":3}", new AnyObjectObserver());
    assertEquals(result.get("a"), 3L);
  }

  @Test
  public void keepFirstPolicyStillValidatesDiscardedValues() {
    // Use case: a discarded duplicate must still be well-formed JSON -- KEEP_FIRST skips the value, not the syntax.
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.KEEP_FIRST).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"a\":1,\"a\":@}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Invalid number"), e.getMessage());
  }

  @Test
  public void duplicatePolicyDoesNotFlagDistinctKeys() {
    var parser = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.REJECT).build());
    var result = parser.parse("{\"a\":1,\"b\":2,\"c\":3}", new AnyObjectObserver());
    assertEquals(result.get("a"), 1L);
    assertEquals(result.get("b"), 2L);
    assertEquals(result.get("c"), 3L);
  }

  @Test
  public void maxNumberLengthEnforcedOnIntegerPart() {
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"n\":123456}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxNumberLength"), e.getMessage());
  }

  @Test
  public void maxNumberLengthEnforcedOnFractionPart() {
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"n\":1.23456}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxNumberLength"), e.getMessage());
  }

  @Test
  public void maxNumberLengthEnforcedOnExponentPart() {
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"n\":1e123456}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxNumberLength"), e.getMessage());
  }

  @Test
  public void maxNumberLengthAllowsValuesAtTheBoundary() {
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var result = parser.parse("{\"n\":12345}", new AnyObjectObserver());
    assertEquals(result.get("n"), 12345L);
  }

  @Test
  public void maxObjectMembersEnforced() {
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"a\":1,\"b\":2,\"c\":3}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxObjectMembers"), e.getMessage());
  }

  @Test
  public void maxObjectMembersDoesNotCountRepeatedKeyTwice() {
    // Use case: KEEP_LAST overwrites in place -- a repeated key must not consume a second member slot.
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var result = parser.parse("{\"a\":1,\"a\":2,\"b\":3}", new AnyObjectObserver());
    assertEquals(result.get("a"), 2L);
    assertEquals(result.get("b"), 3L);
  }

  @Test
  public void maxArrayElementsEnforced() {
    var parser = new JSONParser(JSONParserConfig.builder().maxArrayElements(3).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("{\"xs\":[1,2,3,4]}", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxArrayElements"), e.getMessage());
  }

  @Test
  public void maxArrayElementsAllowsValuesAtTheBoundary() {
    var parser = new JSONParser(JSONParserConfig.builder().maxArrayElements(3).build());
    var result = parser.parse("{\"xs\":[1,2,3]}", new AnyObjectObserver());
    assertEquals(result.get("xs"), List.of(1L, 2L, 3L));
  }
}
