/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserContainersTest {

  @Test
  public void parsesNestedObjectViaAnyObjectObserver() {
    // Use case: An object nested under a key is delivered as a map beside the outer object's scalars.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "a": 1,
          "nested": {
            "b": 2
          }
        }""", obs);
    Map<String, Object> result = obs.finish();
    assertEquals(result.get("a"), 1L);
    @SuppressWarnings("unchecked")
    Map<String, Object> nested = (Map<String, Object>) result.get("nested");
    assertEquals(nested.get("b"), 2L);
  }

  @Test
  public void parsesArrayOfScalars() {
    // Use case: An array of numbers is delivered as a list in document order.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "xs": [1, 2, 3]
        }""", obs);
    @SuppressWarnings("unchecked")
    List<Object> xs = (List<Object>) obs.finish().get("xs");
    assertEquals(xs, List.of(1L, 2L, 3L));
  }

  @Test
  public void parsesArrayOfObjects() {
    // Use case: An array of objects is delivered as a list of maps in document order.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "items": [
            {"k": 1},
            {"k": 2}
          ]
        }""", obs);
    assertEquals(obs.finish().get("items"), List.of(Map.of("k", 1L), Map.of("k", 2L)));
  }

  @Test
  public void parsesNestedArrays() {
    // Use case: Arrays nested in an array are delivered as nested lists.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "xs": [
            [1, 2],
            [3, 4]
          ]
        }""", obs);
    assertEquals(obs.finish().get("xs"), List.of(List.of(1L, 2L), List.of(3L, 4L)));
  }

  @Test
  public void emptyArrayParses() {
    // Use case: An empty array is delivered as an empty list.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "xs": []
        }""", obs);
    @SuppressWarnings("unchecked")
    List<Object> xs = (List<Object>) obs.finish().get("xs");
    assertTrue(xs.isEmpty());
  }

  @Test
  public void emptyNestedObjectParses() {
    // Use case: An empty nested object is delivered as an empty map.
    var obs = new AnyObjectObserver();
    new JSONParser().parse("""
        {
          "o": {}
        }""", obs);
    @SuppressWarnings("unchecked")
    Map<String, Object> nested = (Map<String, Object>) obs.finish().get("o");
    assertTrue(nested.isEmpty());
  }
}
