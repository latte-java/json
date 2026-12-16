/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONPlanObserverTest {
  static JSONPlan.Node<Integer> intLeaf() {
    return JSONPlan.scalar("java.lang.Integer",
        null,
        value -> Numbers.toIntExact(value),
        value -> Numbers.toIntExact(value),
        value -> Numbers.toIntExact(value),
        false,
        (w, e) -> w.integerElement(e == null ? null : e.longValue()),
        (w, k, e) -> w.integer(k, e));
  }

  static JSONPlan.Node<String> stringLeaf() {
    return JSONPlan.scalar("java.lang.String",
        value -> value, null, null, null, false,
        (w, e) -> w.stringElement(e),
        (w, k, e) -> w.string(k, e));
  }

  @Test
  public void aConvertedKeyWrittenTwoWaysIsADuplicate() {
    // Use case: Two spellings that convert to one map key are a duplicate, resolved or rejected according to the
    // policy.
    var plan = JSONPlan.map(UUID::fromString, UUID::toString, stringLeaf());
    String json = """
        {
          "0000000A-0000-0000-0000-000000000000": "first",
          "0000000a-0000-0000-0000-000000000000": "second"
        }""";
    UUID id = UUID.fromString("0000000a-0000-0000-0000-000000000000");

    // The reject policy refuses the second spelling.
    var reject = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.REJECT).build());
    var e = expectThrows(JSONProcessingException.class, () -> reject.parse(json, new JSONPlanMapObserver<>(plan)));
    assertTrue(e.getMessage().contains("Duplicate JSON key [0000000a-0000-0000-0000-000000000000]"), e.getMessage());

    // Keep-first and the default keep-last each resolve to one entry.
    var keepFirst = new JSONParser(JSONParserConfig.builder().duplicateKeyPolicy(DuplicateKeyPolicy.KEEP_FIRST).build());
    assertEquals(keepFirst.parse(json, new JSONPlanMapObserver<>(plan)), Map.of(id, "first"));
    assertEquals(new JSONParser().parse(json, new JSONPlanMapObserver<>(plan)), Map.of(id, "second"));
  }

  @Test
  public void readsMapOfListOfInts() {
    // Use case: A map of integer lists is read into the planned shape, including an empty list.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(intLeaf()));
    Map<String, List<Integer>> v = new JSONParser().parse("""
        {
          "a": [1, 2],
          "b": []
        }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("a"), List.of(1, 2));
    assertTrue(v.get("b").isEmpty());
    assertEquals(new ArrayList<>(v.keySet()), List.of("a", "b"));
  }

  @Test
  public void readsMapOfMapOfStrings() {
    // Use case: A map nested in a map is read into nested maps.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.map(k -> k, k -> k, stringLeaf()));
    Map<String, Map<String, String>> v =
        new JSONParser().parse("""
            {
              "o": {"i": "x"}
            }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("o").get("i"), "x");
    assertTrue(v.get("o") instanceof LinkedHashMap, "nested map is a LinkedHashMap");
  }

  @Test
  public void readsSetNodeIntoLinkedHashSet() {
    // Use case: A set node is read into a set that keeps document order.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.set(stringLeaf()));
    Map<String, Set<String>> v = new JSONParser().parse("""
        {
          "s": ["b", "a"]
        }""", new JSONPlanMapObserver<>(plan));
    assertTrue(v.get("s") instanceof LinkedHashSet, "Set node accumulates into LinkedHashSet");
    assertEquals(new ArrayList<>(v.get("s")), List.of("b", "a"));
  }

  @Test
  public void readsObjectLeafThroughItsObserver() {
    // Use case: An object leaf is read through the observer its plan supplies.
    JSONPlan.Node<Map<String, Object>> leaf =
        JSONPlan.object("demo.Fake", AnyObjectObserver::new, (w, v) -> { w.beginObject(); w.endObject(); });
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(leaf));
    Map<String, List<Map<String, Object>>> v =
        new JSONParser().parse("""
            {
              "a": [
                {"x": 1}
              ]
            }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("a").getFirst().get("x"), 1L);
  }

  @Test
  public void keyReaderAppliedAtEveryLevel() {
    // Use case: Each map level converts its keys with its own key reader.
    var plan = JSONPlan.map(k -> "outer:" + k, k -> k,
        JSONPlan.map(k -> "inner:" + k, k -> k, intLeaf()));
    Map<String, Map<String, Integer>> v =
        new JSONParser().parse("""
            {
              "a": {"b": 1}
            }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("outer:a").get("inner:b"), 1);
  }

  @Test
  public void nullValuesLand() {
    // Use case: A null element and a null map value are kept as nulls.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(intLeaf()));
    Map<String, List<Integer>> v =
        new JSONParser().parse("""
            {
              "a": [1, null],
              "b": null
            }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("a"), Arrays.asList(1, null));
    assertTrue(v.containsKey("b") && v.get("b") == null);
  }

  @Test
  public void scalarWhereArrayExpectedThrows() {
    // Use case: A scalar where the plan expects an array fails the parse with an error naming the JSON kind found and
    // the type expected.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(intLeaf()));
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {"a":5}""", new JSONPlanMapObserver<>(plan)));
    assertEquals(e.getMessage(), "unexpected JSON number for Map value type [List<java.lang.Integer>]");
  }

  @Test
  public void arrayWhereScalarExpectedThrows() {
    // Use case: An array where the plan expects a scalar fails the parse with an error naming the JSON kind found and
    // the type expected.
    var plan = JSONPlan.map(k -> k, k -> k, intLeaf());
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {
          "a": [1]
        }""", new JSONPlanMapObserver<>(plan)));
    assertEquals(e.getMessage(), "unexpected JSON array for Map value type [java.lang.Integer]");
  }

  @Test
  public void readsNestedArraysThroughArrayObserver() {
    // Use case: Arrays nested in arrays are read into nested lists.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(JSONPlan.list(intLeaf())));
    Map<String, List<List<Integer>>> v =
        new JSONParser().parse("""
            {
              "a": [
                [1, 2],
                [3]
              ]
            }""", new JSONPlanMapObserver<>(plan));
    assertEquals(v.get("a"), List.of(List.of(1, 2), List.of(3)));
  }

  @Test
  public void wrongScalarKindInArrayThrows() {
    // Use case: An array element of the wrong scalar type fails the parse with an error naming the JSON kind found and
    // the type expected.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(intLeaf()));
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {
          "a": ["x"]
        }""", new JSONPlanMapObserver<>(plan)));
    assertEquals(e.getMessage(), "unexpected JSON string for element type [java.lang.Integer]");
  }

  @Test
  public void scalarWhereNestedArrayExpectedThrows() {
    // Use case: A scalar where the plan expects a nested array fails the parse with an error naming the JSON kind found
    // and the type expected.
    var plan = JSONPlan.map(k -> k, k -> k, JSONPlan.list(JSONPlan.list(intLeaf())));
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {
          "a": [1]
        }""", new JSONPlanMapObserver<>(plan)));
    assertEquals(e.getMessage(), "unexpected JSON number for element type [List<java.lang.Integer>]");
  }
}
