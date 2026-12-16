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

  private static JSONParser parser(DuplicateKeyPolicy policy) {
    return new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(policy).build());
  }

  /** Cap name, and a builder mutator setting it to a non-positive value. */
  @DataProvider
  public Object[][] nonPositiveCaps() {
    return new Object[][]{
        {"maxArrayElements", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxArrayElements(0)},
        {"maxArrayElements", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxArrayElements(-1)},
        {"maxNestingDepth", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNestingDepth(0)},
        {"maxNestingDepth", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNestingDepth(-1)},
        {"maxNumberLength", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNumberLength(0)},
        {"maxNumberLength", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNumberLength(-1)},
        {"maxObjectMembers", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxObjectMembers(0)},
        {"maxObjectMembers", (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxObjectMembers(-1)}
    };
  }

  @Test(dataProvider = "nonPositiveCaps")
  public void configBuilderRejectsNonPositiveCaps(String cap, UnaryOperator<JSONParserConfig.Builder> mutator) {
    var e = expectThrows(IllegalArgumentException.class, () -> mutator.apply(JSONParserConfig.builder()).build());
    assertTrue(e.getMessage().contains(cap), e.getMessage());
  }

  @Test
  public void configBuilderRejectsNullDuplicateKeyPolicy() {
    // Rejected at the setter, not at build(), so the stack points at the offending call — and as an
    // IllegalArgumentException like every other invalid builder input rather than an NPE.
    var e = expectThrows(IllegalArgumentException.class,
        () -> JSONParserConfig.builder().duplicateKeyPolicy(null));
    assertTrue(e.getMessage().contains("duplicateKeyPolicy"), e.getMessage());
  }

  @Test
  public void defaultConfigMatchesTheZeroArgumentParser() {
    assertEquals(JSONParserConfig.DEFAULT.maxNestingDepth(), 64);
    assertEquals(JSONParserConfig.DEFAULT.maxNumberLength(), 1000);
    assertEquals(JSONParserConfig.DEFAULT.maxObjectMembers(), 1000);
    assertEquals(JSONParserConfig.DEFAULT.maxArrayElements(), 10000);
    assertEquals(JSONParserConfig.DEFAULT.duplicateKeyPolicy(), DuplicateKeyPolicy.KEEP_LAST);
  }

  /** Policy, and the value {@code a} takes after parsing {@code {"a":1,"a":2,"a":3}}. */
  @DataProvider
  public Object[][] duplicateResolutions() {
    return new Object[][]{
        {DuplicateKeyPolicy.KEEP_FIRST, 1L},
        {DuplicateKeyPolicy.KEEP_LAST, 3L}
    };
  }

  @Test(dataProvider = "duplicateResolutions")
  public void duplicateKeyPolicyPicksTheConfiguredOccurrence(DuplicateKeyPolicy policy, long expected) {
    var result = parser(policy).parse("""
        {
          "a": 1,
          "a": 2,
          "a": 3
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), expected);
  }

  @Test
  public void defaultParserKeepsLastOnDuplicateKeys() {
    // The zero-arg constructor preserves today's behavior: no rejection, last value wins.
    var result = new JSONParser().parse("""
        {
          "a": 1,
          "a": 2
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), 2L);
  }

  @Test
  public void rejectPolicyThrowsOnDuplicateKey() {
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.REJECT).parse("""
            {
              "a": 1,
              "a": 2
            }""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Duplicate JSON key [a]"), e.getMessage());
  }

  /** Two spellings of the same member name — a duplicate is a duplicate after unescaping, not before. */
  @DataProvider
  public Object[][] escapedDuplicateSpellings() {
    return new Object[][]{
        {"""
            {
              "a": 1,
              "\\u0061": 2
            }"""},
        {"""
            {
              "\\u0061": 1,
              "a": 2
            }"""},
        {"""
            {
              "\\u0061": 1,
              "\\u0061": 2
            }"""},
        {"""
            {
              "a\\u0062": 1,
              "ab": 2
            }"""}
    };
  }

  @Test(dataProvider = "escapedDuplicateSpellings")
  public void duplicateDetectionComparesDecodedKeys(String json) {
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.REJECT).parse(json, new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Duplicate JSON key"), e.getMessage());
  }

  @Test
  public void escapedKeepFirstKeepsTheEarliestSpelling() {
    var result = parser(DuplicateKeyPolicy.KEEP_FIRST).parse("""
        {
          "a": 1,
          "\\u0061": 2
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), 1L);
  }

  @Test
  public void keepFirstPolicyStillValidatesDiscardedValues() {
    // KEEP_FIRST skips the value, not the syntax: a discarded duplicate must still be well-formed.
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.KEEP_FIRST).parse("""
            {"a":1,"a":@}""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Invalid number"), e.getMessage());
  }

  @Test
  public void duplicatePolicyDoesNotFlagDistinctKeys() {
    var result = parser(DuplicateKeyPolicy.REJECT).parse("""
        {
          "a": 1,
          "b": 2,
          "c": 3
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), 1L);
    assertEquals(result.get("b"), 2L);
    assertEquals(result.get("c"), 3L);
  }

  @Test
  public void duplicateDetectionResetsPerObject() {
    // Seen-key state is per parseObjectBody frame: the same key in sibling objects is not a duplicate.
    var result = parser(DuplicateKeyPolicy.REJECT)
        .parse("""
            {
              "x": 1,
              "a": {"x": 2},
              "b": {"x": 3}
            }""", new AnyObjectObserver());
    assertEquals(result.get("x"), 1L);
    assertEquals(result.get("a"), new LinkedHashMap<>(Map.of("x", 2L)));
    assertEquals(result.get("b"), new LinkedHashMap<>(Map.of("x", 3L)));
  }

  /** A 5-digit-cap document that is over the cap, and its 5-digit counterpart that is exactly at it. */
  @DataProvider
  public Object[][] numberDigitRuns() {
    return new Object[][]{
        {"integer", """
            {"n":123456}""", """
            {"n":12345}"""},
        {"fraction", """
            {"n":1.23456}""", """
            {"n":1.2345}"""},
        {"exponent", """
            {"n":1e00003}""", """
            {"n":1e0003}"""},
        {"combined", """
            {"n":12.34e03}""", """
            {"n":1.23e4}"""}
    };
  }

  @Test(dataProvider = "numberDigitRuns")
  public void maxNumberLengthCountsEveryDigitOfTheToken(String part, String over, String at) {
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var e = expectThrows(JSONProcessingException.class, () -> parser.parse(over, new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxNumberLength"), part + ": " + e.getMessage());

    var atCap = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    assertNotNull(atCap.parse(at, new AnyObjectObserver()).get("n"), part + " at the cap must parse");
  }

  @Test
  public void maxNumberLengthExcludesSignsAndSeparators() {
    // The cap is a digit run: [-], [.], [e] and the exponent sign are structure, not digits.
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    assertEquals(parser.parse("""
        {"n":-1.23e-04}""", new AnyObjectObserver()).get("n"), new BigDecimal("-1.23e-04"));
  }

  @Test(dataProvider = "exponentSigns")
  public void maxNumberLengthBoundsTheExponentValue(String sign) {
    // Ten digits pass a digit-count cap of 1000, yet the number expands to a billion digits once something asks
    // for it as a BigInteger or a plain string. The exponent's value is capped by the same number.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse("""
            {"n":1e{{sign}}999999999}""".replace("{{sign}}", sign), new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Number exponent exceeds maxNumberLength [1000]"), e.getMessage());

    assertEquals(new JSONParser().parse("""
        {"n":1e{{sign}}1000}""".replace("{{sign}}", sign), new AnyObjectObserver()).get("n"),
        new BigDecimal("1e" + sign + "1000"));

    // One over the cap, and an exponent too long to hold in an int, are both rejected.
    for (String exponent : List.of("1001", "99999999999999999999")) {
      var over = expectThrows(JSONProcessingException.class,
          () -> new JSONParser().parse("""
              {"n":1e{{sign}}{{exponent}}}""".replace("{{sign}}", sign).replace("{{exponent}}", exponent), new AnyObjectObserver()));
      assertTrue(over.getMessage().contains("Number exponent exceeds maxNumberLength [1000]"), over.getMessage());
    }
  }

  @DataProvider
  public Object[][] exponentSigns() {
    return new Object[][]{{""}, {"+"}, {"-"}};
  }

  @Test
  public void maxNumberLengthDoesNotApplyToASkippedNumber() {
    // The cap bounds what a number allocates once materialized. A skipped one is never materialized, so like the
    // other allocation caps it is not enforced there; only the number grammar is.
    assertNull(new JSONParser().parse("""
        {"n":1e999999999}""", SkipObserver.INSTANCE));
  }

  @Test
  public void maxNestingDepthAdmitsExactlyThatManyLevels() {
    // The top-level object is level one: a cap of n admits n containers nested inside one another, not n + 1.
    var one = JSONParserConfig.builder().maxNestingDepth(1).build();
    assertEquals(new JSONParser(one).parse("""
        {"a":1}""", new AnyObjectObserver()).get("a"), 1L);
    for (String tooDeep : List.of("""
        {
          "a": {}
        }""", """
            {
              "a": []
            }""")) {
      var e = expectThrows(JSONProcessingException.class,
          () -> new JSONParser(one).parse(tooDeep, new AnyObjectObserver()));
      assertTrue(e.getMessage().contains("Maximum nesting depth [1] exceeded"), e.getMessage());
    }

    var three = JSONParserConfig.builder().maxNestingDepth(3).build();
    assertNotNull(new JSONParser(three).parse("""
        {
          "a": [
            {"b": 1}
          ]
        }""", new AnyObjectObserver()));
    expectThrows(JSONProcessingException.class,
        () -> new JSONParser(three).parse("""
            {
              "a": [
                {
                  "b": []
                }
              ]
            }""", new AnyObjectObserver()));
  }

  @Test
  public void maxNestingDepthCountsTheSameInTheSkipPath() {
    // SkipObserver claims no keys, so every value below the root goes through skipValue rather than a callback.
    var three = JSONParserConfig.builder().maxNestingDepth(3).build();
    new JSONParser(three).parse("""
        {
          "a": [
            {"b": 1}
          ]
        }""", SkipObserver.INSTANCE);
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser(three).parse("""
            {
              "a": [
                {
                  "b": []
                }
              ]
            }""", SkipObserver.INSTANCE));
    assertTrue(e.getMessage().contains("Maximum nesting depth [3] exceeded"), e.getMessage());
  }

  /** Values that are balanced, so a bracket-counting scan accepts them, but are not JSON, and what the skip path says. */
  @DataProvider
  public Object[][] malformedValues() {
    return new Object[][]{
        {"{!!}", "Expected string key"},
        {"""
            {"k" 1}""", "Expected [:]"},
        {"""
            {"k":1,}""", "Expected string key"},
        {"[1 2]", "Expected [,] or []]"},
        {"[1,]", "Invalid number"},
        {"[}", "Invalid number"},
        {"\"\\q\"", "Invalid escape"},
        {"\"\\u12G4\"", "hex"},
        {"\"\\uD800\"", "Lone high surrogate"},
        {"\"\\uDC00\"", "Lone low surrogate"},
        {"\"\\uD800\\u0041\"", "High surrogate not followed by low surrogate"},
        {"\"tab\there\"", "Unescaped control character"},
        {"""
            ["\\q"]""", "Invalid escape"},
        {"""
            {"\\q":1}""", "Invalid escape"},
        {"@", "Invalid number"}
    };
  }

  @Test(dataProvider = "malformedValues")
  public void keepFirstPolicyHoldsADiscardedDuplicateToTheFullGrammar(String value, String message) {
    // Use case: A discarded duplicate that is not valid JSON fails the parse with the grammar error, so which
    // occurrence wins never decides whether the document is JSON.
    String json = """
        {
          "a": 1,
          "a": {{value}}
        }""".replace("{{value}}", value);
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.KEEP_FIRST).parse(json, new AnyObjectObserver()));
    assertTrue(e.getMessage().contains(message), e.getMessage());
    expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.KEEP_LAST).parse(json, new AnyObjectObserver()));
  }

  @Test(dataProvider = "malformedValues")
  public void anUnclaimedValueIsHeldToTheFullGrammar(String value, String message) {
    // Use case: A value no observer claims still fails the parse with the grammar error when it is not valid JSON.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse("""
            {"unknown":{{value}}}""".replace("{{value}}", value), SkipObserver.INSTANCE));
    assertTrue(e.getMessage().contains(message), e.getMessage());
  }

  @Test
  public void aWellFormedSkippedValueIsAccepted() {
    String value = """
        {
          "s": "a\\n\\u00e9\\uD83D\\uDE00",
          "n": [
            -1.5e3,
            0,
            true,
            false,
            null,
            {}
          ],
          "o": {
            "k": []
          }
        }""";
    assertNull(new JSONParser().parse("""
        {"unknown": {{value}} }""".replace("{{value}}", value), SkipObserver.INSTANCE));
    assertEquals(parser(DuplicateKeyPolicy.KEEP_FIRST)
        .parse("""
            {
              "a": 1,
              "a": {{value}}
            }""".replace("{{value}}", value), new AnyObjectObserver()).get("a"), 1L);
  }

  @Test
  public void maxObjectMembersEnforced() {
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("""
            {
              "a": 1,
              "b": 2,
              "c": 3
            }""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxObjectMembers"), e.getMessage());
  }

  @Test
  public void maxObjectMembersCountsEveryMemberIncludingRepeats() {
    // The cap bounds parse work, not map size. Counting distinct keys would let {"a":1,"a":1,...} past any cap.
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("""
            {
              "a": 1,
              "a": 2,
              "b": 3
            }""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxObjectMembers"), e.getMessage());
  }

  @Test
  public void maxObjectMembersIsPerObjectNotCumulative() {
    // The counter is a local, so many small objects must not accumulate across them.
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var result = parser.parse("""
        {
          "a": {
            "x": 1,
            "y": 2
          },
          "b": {
            "x": 3,
            "y": 4
          }
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), new LinkedHashMap<>(Map.of("x", 1L, "y", 2L)));
    assertEquals(result.get("b"), new LinkedHashMap<>(Map.of("x", 3L, "y", 4L)));
  }

  @Test
  public void maxArrayElementsEnforced() {
    var parser = new JSONParser(JSONParserConfig.builder().maxArrayElements(3).build());
    var e = expectThrows(JSONProcessingException.class,
        () -> parser.parse("""
            {
              "xs": [1, 2, 3, 4]
            }""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxArrayElements"), e.getMessage());
  }

  @Test
  public void maxArrayElementsAllowsValuesAtTheBoundary() {
    var parser = new JSONParser(JSONParserConfig.builder().maxArrayElements(3).build());
    var result = parser.parse("""
        {
          "xs": [1, 2, 3]
        }""", new AnyObjectObserver());
    assertEquals(result.get("xs"), List.of(1L, 2L, 3L));
  }
}
