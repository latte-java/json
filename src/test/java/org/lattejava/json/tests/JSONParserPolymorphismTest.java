/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class JSONParserPolymorphismTest {

  /** Hand-written polymorphic observer simulating what codegen will emit for a sealed Pet/Dog/Cat. */
  static final class PetPoly implements JSONPolymorphicObserver<Object> {
    @Override public String discriminatorKey() { return "petType"; }
    @Override public JSONObserver<?> observerFor(String value) {
      return switch (value) {
        case "Dog" -> new RecordingChild("Dog");
        case "Cat" -> new RecordingChild("Cat");
        default -> throw new JSONProcessingException(
            "Unknown discriminator value [" + value + "] for [petType]");
      };
    }
  }

  /** Concrete subtype observer that records its key/value pairs without expecting a discriminator key. */
  static final class RecordingChild implements JSONObserver<Map<String, Object>> {
    final String typeName;
    final Map<String, Object> data = new LinkedHashMap<>();
    RecordingChild(String typeName) { this.typeName = typeName; }

    @Override public JSONArrayObserver<?> beginArray(String key) { return new AnyArrayObserver(); }
    @Override public JSONObjectHandler beginObject(String key) { return new AnyObjectObserver(); }
    @Override public void bigInteger(String key, BigInteger value) { data.put(key, value); }
    @Override public void bool(String key, boolean value) { data.put(key, value); }
    @Override public void decimal(String key, BigDecimal value) { data.put(key, value); }
    @Override public Map<String, Object> finish() { data.put("__type", typeName); return data; }
    @Override public void integer(String key, long value) { data.put(key, value); }
    @Override public void nullValue(String key) { data.put(key, null); }
    @Override public void object(String key, Object value) { data.put(key, value); }
    @Override public void string(String key, String value) { data.put(key, value); }
    @Override public void array(String key, Object value) { data.put(key, value); }
  }

  /** Parent observer that returns the polymorphic observer for a single key. */
  static final class Parent implements JSONObserver<Map<String, Object>> {
    final Map<String, Object> data = new LinkedHashMap<>();
    @Override public JSONArrayObserver<?> beginArray(String key) { throw new AssertionError(); }
    @Override public JSONObjectHandler beginObject(String key) {
      return "pet".equals(key) ? new PetPoly() : SkipObserver.INSTANCE;
    }
    @Override public void bigInteger(String key, BigInteger value) {}
    @Override public void bool(String key, boolean value) {}
    @Override public void decimal(String key, BigDecimal value) {}
    @Override public Map<String, Object> finish() { return data; }
    @Override public void integer(String key, long value) {}
    @Override public void nullValue(String key) {}
    @Override public void object(String key, Object value) { data.put(key, value); }
    @Override public void string(String key, String value) {}
    @Override public void array(String key, Object value) {}
  }

  @Test
  public void discriminatorFirstDispatchesToDog() {
    // Use case: A discriminator that leads the object selects the subtype, the remaining members reach its observer,
    // and the discriminator itself is not delivered as a member.
    var parent = new Parent();
    new JSONParser().parse("""
        {
          "pet": {
            "petType": "Dog",
            "name": "Rex",
            "packSize": 3
          }
        }""", parent);
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) parent.finish().get("pet");
    assertEquals(pet.get("__type"), "Dog");
    assertEquals(pet.get("name"), "Rex");
    assertEquals(pet.get("packSize"), 3L);
    assertFalse(pet.containsKey("petType"), "discriminator key must not be delivered as a field callback");
  }

  @Test
  public void discriminatorLastAlsoDispatches() {
    // Use case: A discriminator that trails the object still selects the subtype, and the members before it reach its
    // observer.
    var parent = new Parent();
    new JSONParser().parse("""
        {
          "pet": {
            "name": "Whiskers",
            "lives": 9,
            "petType": "Cat"
          }
        }""", parent);
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) parent.finish().get("pet");
    assertEquals(pet.get("__type"), "Cat");
    assertEquals(pet.get("name"), "Whiskers");
    assertEquals(pet.get("lives"), 9L);
  }

  @Test
  public void unknownDiscriminatorValueThrows() {
    // Use case: A discriminator value the observer does not recognize surfaces the observer's own error.
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {
          "pet": {
            "petType": "Bird",
            "name": "Tweety"
          }
        }""", new Parent()));
    assertEquals(e.getMessage(), "Unknown discriminator value [Bird] for [petType]");
  }

  @Test
  public void missingDiscriminatorThrows() {
    // Use case: A polymorphic object with no discriminator is rejected with an error naming the missing key.
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("""
        {
          "pet": {
            "name": "Anonymous"
          }
        }""", new Parent()));
    assertTrue(e.getMessage().startsWith("Discriminator key [petType] missing at path [$.pet]"), e.getMessage());
  }

  @Test
  public void discriminatorInsideNestedObjectIsIgnored() {
    // Use case: A key spelled like the discriminator inside a nested object does not select the subtype; only the
    // object's own member does.
    var parent = new Parent();
    new JSONParser().parse("""
        {
          "pet": {
            "meta": {
              "petType": "InnerNoise"
            },
            "petType": "Dog",
            "name": "Rex"
          }
        }""", parent);
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) parent.finish().get("pet");
    assertEquals(pet.get("__type"), "Dog");
  }

  @Test
  public void parsePolymorphicAtRootDispatchesToDog() {
    // Use case: A polymorphic document at the top level selects the subtype from its discriminator and delivers the
    // remaining members.
    Object result = new JSONParser().parsePolymorphic("""
        {
          "petType": "Dog",
          "name": "Rex",
          "packSize": 3
        }""", new PetPoly());
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) result;
    assertEquals(pet.get("__type"), "Dog");
    assertEquals(pet.get("name"), "Rex");
    assertEquals(pet.get("packSize"), 3L);
  }

  @Test
  public void parsePolymorphicAtRootDispatchesToCatWithDiscriminatorLast() {
    // Use case: A top-level polymorphic document whose discriminator comes last still selects the subtype.
    Object result = new JSONParser().parsePolymorphic("""
        {
          "name": "Whiskers",
          "lives": 9,
          "petType": "Cat"
        }""", new PetPoly());
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) result;
    assertEquals(pet.get("__type"), "Cat");
  }

  @Test
  public void parsePolymorphicRejectsTopLevelArray() {
    // Use case: A top-level array is rejected on the polymorphic entry point, as it is on the plain one.
    var e = expectThrows(JSONProcessingException.class,
        () -> new JSONParser().parsePolymorphic("[1,2,3]", new PetPoly()));
    assertEquals(e.getMessage(), "Expected top-level JSON object but found [[] at path [$] position [0]");
  }

  @Test
  public void parsePolymorphicFromBytes() {
    // Use case: The byte-array entry point selects the subtype the same way the string one does.
    byte[] bytes = """
        {
          "petType": "Dog",
          "name": "Rex"
        }""".getBytes(StandardCharsets.UTF_8);
    Object result = new JSONParser().parsePolymorphic(bytes, new PetPoly());
    @SuppressWarnings("unchecked")
    Map<String, Object> pet = (Map<String, Object>) result;
    assertEquals(pet.get("__type"), "Dog");
  }

  /** The text that opens and closes one nesting level, for each container shape a member can take. */
  @DataProvider
  public Object[][] nestingShapes() {
    return new Object[][]{
        {"[", "]"},
        {"{\"k\":", "}"},
        {"[{\"k\":", "}]"}
    };
  }

  @Test(dataProvider = "nestingShapes")
  public void memberNestedPastTheCapAheadOfALaterErrorDoesNotOverflowTheStack(String open, String close) {
    // Use case: A member nested far past the depth cap, followed by a malformed member, fails the parse with that
    // member's error instead of overflowing the stack while building its path.
    String json = "{\"deep\":" + open.repeat(50_000) + "1" + close.repeat(50_000) + ",\"petType\":\"\\q\"}";
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parsePolymorphic(json, new PetPoly()));
    assertTrue(e.getMessage().startsWith("Invalid escape [\\q] at path [$.deep"), e.getMessage());
  }

  @Test(dataProvider = "nestingShapes")
  public void nestedPolymorphicMemberPastTheCapIsADepthFailure(String open, String close) {
    // Use case: The depth cap counts the levels above a polymorphic object, so a member that reaches the cap at the
    // top level is rejected one level down.
    StringBuilder opens = new StringBuilder();
    StringBuilder closes = new StringBuilder();
    for (int level = 2; level <= 64; level++) {
      boolean array = open.equals("[") || (open.startsWith("[") && level % 2 == 0);
      opens.append(array ? "[" : "{\"k\":");
      closes.insert(0, array ? "]" : "}");
    }
    String pet = "{\"deep\":" + opens + "1" + closes + ",\"petType\":\"Dog\"}";

    // At the top level the member sits exactly at the cap.
    new JSONParser().parsePolymorphic(pet, new PetPoly());

    // Nested under a parent it is one level too deep.
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parse("{\"pet\":" + pet + "}", new Parent()));
    assertTrue(e.getMessage().startsWith("Maximum nesting depth [64] exceeded at path [$.pet.deep"), e.getMessage());
  }

  @Test
  public void bracketsHiddenFromTheScanAheadDoNotOverflowTheErrorPath() {
    // Use case: Malformed content that hides deep nesting from the discriminator scan, followed by a later error,
    // fails the parse with that error instead of overflowing the stack while building its path.
    String json = "{\"a\":[1\"" + ",[".repeat(100_000) + "\"],\"b\":tru}";
    var e = expectThrows(JSONProcessingException.class, () -> new JSONParser().parsePolymorphic(json, new PetPoly()));
    assertTrue(e.getMessage().startsWith("Invalid literal at path [$.a[1]"), e.getMessage());
    assertTrue(e.getMessage().endsWith("position [200015]"), e.getMessage());
  }
}
