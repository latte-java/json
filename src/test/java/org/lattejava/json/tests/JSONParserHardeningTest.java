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

  /** Cap name, a non-positive value, and a builder mutator setting the cap to it. */
  @DataProvider
  public Object[][] nonPositiveCaps() {
    return new Object[][]{
        {"maxArrayElements", 0, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxArrayElements(0)},
        {"maxArrayElements", -1, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxArrayElements(-1)},
        {"maxNestingDepth", 0, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNestingDepth(0)},
        {"maxNestingDepth", -1, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNestingDepth(-1)},
        {"maxNumberLength", 0, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNumberLength(0)},
        {"maxNumberLength", -1, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxNumberLength(-1)},
        {"maxObjectMembers", 0, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxObjectMembers(0)},
        {"maxObjectMembers", -1, (UnaryOperator<JSONParserConfig.Builder>) b -> b.maxObjectMembers(-1)}
    };
  }

  @Test(dataProvider = "nonPositiveCaps")
  public void configBuilderRejectsNonPositiveCaps(String cap, int value, UnaryOperator<JSONParserConfig.Builder> mutator) {
    // Use case: A cap set to zero or a negative number fails the build with an error naming the cap.
    var e = expectThrows(IllegalArgumentException.class, () -> mutator.apply(JSONParserConfig.builder()).build());
    assertEquals(e.getMessage(), cap + " must be > 0 but found [" + value + "]");
  }

  @Test
  public void configBuilderRejectsNullDuplicateKeyPolicy() {
    // Use case: A null duplicate-key policy is rejected at the setter, as an invalid argument like any other bad
    // builder input.
    var e = expectThrows(IllegalArgumentException.class,
        () -> JSONParserConfig.builder().duplicateKeyPolicy(null));
    assertEquals(e.getMessage(), "duplicateKeyPolicy must not be null");
  }

  @Test
  public void defaultConfigMatchesTheZeroArgumentParser() {
    // Use case: The default config carries the documented caps and the keep-last policy.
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
    // Use case: A key repeated several times resolves to its first value under keep-first and its last under keep-last.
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
    // Use case: A parser built with no config accepts a repeated key and the later value wins.
    var result = new JSONParser().parse("""
        {
          "a": 1,
          "a": 2
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), 2L);
  }

  @Test
  public void rejectPolicyThrowsOnDuplicateKey() {
    // Use case: Under the reject policy a repeated key fails the parse with an error naming the key.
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
    // Use case: An escaped and an unescaped spelling of one key are the same key, so the reject policy refuses them.
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.REJECT).parse(json, new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Duplicate JSON key"), e.getMessage());
  }

  @Test
  public void escapedKeepFirstKeepsTheEarliestSpelling() {
    // Use case: Under keep-first an escaped spelling of an earlier key is discarded and the first value stands.
    var result = parser(DuplicateKeyPolicy.KEEP_FIRST).parse("""
        {
          "a": 1,
          "\\u0061": 2
        }""", new AnyObjectObserver());
    assertEquals(result.get("a"), 1L);
  }

  @Test
  public void keepFirstPolicyStillValidatesDiscardedValues() {
    // Use case: Under keep-first a discarded duplicate that is not valid JSON still fails the parse.
    var e = expectThrows(JSONProcessingException.class,
        () -> parser(DuplicateKeyPolicy.KEEP_FIRST).parse("""
            {"a":1,"a":@}""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Invalid number"), e.getMessage());
  }

  @Test
  public void duplicatePolicyDoesNotFlagDistinctKeys() {
    // Use case: Distinct keys all bind under the reject policy.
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
    // Use case: A key that recurs in nested and sibling objects is not a duplicate, since each object tracks its own
    // keys.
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
    // Use case: Integer, fraction and exponent digits all count toward the number length cap: a number at the cap
    // parses and one digit over is rejected.
    // One digit over the cap is rejected.
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    var e = expectThrows(JSONProcessingException.class, () -> parser.parse(over, new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("maxNumberLength"), part + ": " + e.getMessage());

    // Exactly at the cap parses.
    var atCap = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    assertNotNull(atCap.parse(at, new AnyObjectObserver()).get("n"), part + " at the cap must parse");
  }

  @Test
  public void maxNumberLengthExcludesSignsAndSeparators() {
    // Use case: Signs, the decimal point and the exponent marker do not count toward the number length cap.
    var parser = new JSONParser(JSONParserConfig.builder().maxNumberLength(5).build());
    assertEquals(parser.parse("""
        {"n":-1.23e-04}""", new AnyObjectObserver()).get("n"), new BigDecimal("-1.23e-04"));
  }

  @Test(dataProvider = "exponentSigns")
  public void maxNumberLengthBoundsTheExponentValue(String sign) {
    // Use case: An exponent's value is held to the number length cap whatever its sign, so a short number cannot expand
    // into a huge one.
    // An exponent far past the cap is rejected.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parse("""
            {"n":1e{{sign}}999999999}""".replace("{{sign}}", sign), new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Number exponent exceeds maxNumberLength [1000]"), e.getMessage());

    // An exponent exactly at the cap parses.
    assertEquals(new JSONParser().parse("""
        {"n":1e{{sign}}1000}""".replace("{{sign}}", sign), new AnyObjectObserver()).get("n"),
        new BigDecimal("1e" + sign + "1000"));

    // One over the cap, and an exponent too long for an int, are both rejected.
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
    // Use case: A skipped number is never materialized, so the number length cap does not apply to it.
    assertNull(new JSONParser().parse("""
        {"n":1e999999999}""", SkipObserver.INSTANCE));
  }

  @Test
  public void maxNestingDepthAdmitsExactlyThatManyLevels() {
    // Use case: The top-level object is the first level, so nesting exactly at the cap parses and one level deeper is
    // rejected.

    // A cap of one admits the top-level object alone.
    var one = JSONParserConfig.builder().maxNestingDepth(1).build();
    assertEquals(new JSONParser(one).parse("""
        {"a":1}""", new AnyObjectObserver()).get("a"), 1L);

    // An object or an array nested inside it is one level too deep.
    for (String tooDeep : List.of("""
        {
          "a": {}
        }""", """
            {
              "a": []
            }""")) {
      var tooDeepError = expectThrows(JSONProcessingException.class,
          () -> new JSONParser(one).parse(tooDeep, new AnyObjectObserver()));
      assertTrue(tooDeepError.getMessage().contains("Maximum nesting depth [1] exceeded"), tooDeepError.getMessage());
    }

    // A larger cap admits mixed nesting exactly that deep.
    var three = JSONParserConfig.builder().maxNestingDepth(3).build();
    assertNotNull(new JSONParser(three).parse("""
        {
          "a": [
            {"b": 1}
          ]
        }""", new AnyObjectObserver()));

    // One container deeper is rejected.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser(three).parse("""
            {
              "a": [
                {
                  "b": []
                }
              ]
            }""", new AnyObjectObserver()));
    assertTrue(e.getMessage().contains("Maximum nesting depth [3] exceeded"), e.getMessage());
  }

  @Test
  public void maxNestingDepthCountsTheSameInTheSkipPath() {
    // Use case: Nesting inside a skipped value counts toward the depth cap: at the cap it parses and one level deeper
    // is rejected.
    // Skipped nesting exactly at the cap parses.
    var three = JSONParserConfig.builder().maxNestingDepth(3).build();
    new JSONParser(three).parse("""
        {
          "a": [
            {"b": 1}
          ]
        }""", SkipObserver.INSTANCE);

    // One container deeper is rejected.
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
    // Use case: A well-formed value of every JSON shape is accepted when skipped, both under an unclaimed key and as a
    // discarded duplicate.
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

    // Skipped under a key no observer claims.
    assertNull(new JSONParser().parse("""
        {"unknown": {{value}} }""".replace("{{value}}", value), SkipObserver.INSTANCE));

    // Skipped as the discarded duplicate.
    assertEquals(parser(DuplicateKeyPolicy.KEEP_FIRST)
        .parse("""
            {
              "a": 1,
              "a": {{value}}
            }""".replace("{{value}}", value), new AnyObjectObserver()).get("a"), 1L);
  }

  @Test
  public void maxObjectMembersEnforced() {
    // Use case: An object with one member more than the cap is rejected with an error naming the cap.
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
  public void maxObjectMembersAllowsAnObjectAtTheBoundary() {
    // Use case: An object with exactly as many members as the cap parses.
    var parser = new JSONParser(JSONParserConfig.builder().maxObjectMembers(2).build());
    var result = parser.parse("""
        {
          "a": 1,
          "b": 2
        }""", new AnyObjectObserver());
    assertEquals(result, Map.of("a", 1L, "b", 2L));
  }

  @Test
  public void maxObjectMembersCountsEveryMemberIncludingRepeats() {
    // Use case: A repeated key counts toward the member cap, so repeats cannot slip an object past it.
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
    // Use case: The member cap applies to each object on its own, so several objects at the cap parse.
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
    // Use case: An array with one element more than the cap is rejected with an error naming the cap.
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
    // Use case: An array with exactly as many elements as the cap parses.
    var parser = new JSONParser(JSONParserConfig.builder().maxArrayElements(3).build());
    var result = parser.parse("""
        {
          "xs": [1, 2, 3]
        }""", new AnyObjectObserver());
    assertEquals(result.get("xs"), List.of(1L, 2L, 3L));
  }

  @Test
  public void largeStringsDoNotStayOnTheThreadAfterTheParse() throws Exception {
    // Use case: The buffers used to decode a very large string are released after the parse, so one oversized
    // document does not hold memory for the life of the thread.
    int size = 16 << 20;
    long[] retained = new long[1];
    Thread worker = new Thread(() -> {
      long before = usedHeap();

      // One escaped string and one non-ASCII string, which decode through different buffers.
      for (String lead : new String[]{"\\n", "é"}) {
        byte[] doc = new byte[size];
        Arrays.fill(doc, (byte) 'a');
        byte[] head = ("{\"a\":\"" + lead).getBytes(StandardCharsets.UTF_8);
        System.arraycopy(head, 0, doc, 0, head.length);
        doc[size - 2] = '"';
        doc[size - 1] = '}';
        new JSONParser().parse(doc, new AnyObjectObserver());
      }

      retained[0] = usedHeap() - before;
    });
    worker.start();
    worker.join();

    assertTrue(retained[0] < size / 4, "Retained [" + retained[0] + "] bytes");
  }

  private static long usedHeap() {
    for (int i = 0; i < 3; i++) {
      System.gc();
    }
    return Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory();
  }
}
