/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class KeyMatchingCodegenTest {
  private static final List<String> ACCESSORS = List.of("a", "ab", "abcdefgh", "abcdefghi", "abcdefghj",
      "abcdefghijklmnop", "abcdefghijklmnopq", "abcdefghijklmnopr", "unicode", "upper");
  private static final List<String> KEYS = List.of("a", "ab", "abcdefgh", "abcdefghi", "abcdefghj",
      "abcdefghijklmnop", "abcdefghijklmnopq", "abcdefghijklmnopr", "Ünï_Key9", "UPPER_42");
  private static ProcessorHarness.Result keys;

  @BeforeClass
  public void compileOnce() throws Exception {
    keys = ProcessorHarness.compile("keys");
    assertTrue(keys.success(), "fixture compile must succeed; " + keys.diagnostics());
  }

  @DataProvider
  public Object[][] declaredKeys() {
    return KEYS.stream().map(key -> new Object[]{key}).toArray(Object[][]::new);
  }

  @Test(dataProvider = "declaredKeys")
  public void keyAtTheEndOfTheInputBindsToItsMember(String key) throws Exception {
    // Use case: A document holding one key, which leaves it within a few bytes of the end of the input, binds that
    // key to its own member and leaves every other member at its default.
    Object parsed = parse("""
        {"{{key}}":7}""".replace("{{key}}", key));
    for (int i = 0; i < KEYS.size(); i++) {
      assertEquals(value(parsed, ACCESSORS.get(i)), KEYS.get(i).equals(key) ? 7 : 0, ACCESSORS.get(i));
    }
  }

  @Test
  public void keysOfEveryLengthBindToTheirOwnMembers() throws Exception {
    // Use case: Keys that share a length, share a prefix, span more than one eight-byte word or hold non-ASCII
    // text each bind to their own member, in whatever order the document lists them.
    StringBuilder forward = new StringBuilder();
    StringBuilder backward = new StringBuilder();
    for (int i = 0; i < KEYS.size(); i++) {
      String member = "\"" + KEYS.get(i) + "\":" + (i + 1);
      forward.append(i == 0 ? "" : ",").append(member);
      backward.insert(0, member + (i == 0 ? "" : ","));
    }

    for (String body : List.of(forward.toString(), backward.toString())) {
      Object parsed = parse("{" + body + "}");
      for (int i = 0; i < KEYS.size(); i++) {
        assertEquals(value(parsed, ACCESSORS.get(i)), i + 1, ACCESSORS.get(i));
      }
    }
  }

  @DataProvider
  public Object[][] nearMisses() {
    return new Object[][]{
        {"b"}, {"A"}, {"aa"}, {"abc"}, {"abcdefgH"}, {"Abcdefgh"}, {"abcdefghk"}, {"bbcdefghi"}, {"abcdefghijklmnoq"},
        {"abcdefghIjklmnop"}, {"abcdefghijklmnops"}, {"abcdefghijklmnOpq"}, {"abcdefgHijklmnopq"},
        {"abcdefghijklmnopqr"}, {"Ünï_Key8"}, {"Uni_Key9xx"}, {"UPPER_43"}, {"upper_42"}, {""}
    };
  }

  @Test(dataProvider = "nearMisses")
  public void keyThatDiffersInOneByteIsUnknown(String key) throws Exception {
    // Use case: A key with the length of a declared key but one different byte, in any eight-byte word, matches
    // no member.
    Object parsed = parse("""
        {"{{key}}":7}""".replace("{{key}}", key));
    for (String accessor : ACCESSORS) {
      assertEquals(value(parsed, accessor), 0, accessor);
    }
  }

  private static Object parse(String json) throws Exception {
    try (var loader = (URLClassLoader) keys.loader()) {
      return loader.loadClass("demo.internal.KeysJSON").getMethod("fromJSON", String.class).invoke(null, json);
    }
  }

  private static Object value(Object parsed, String accessor) throws Exception {
    return parsed.getClass().getMethod(accessor).invoke(parsed);
  }
}
