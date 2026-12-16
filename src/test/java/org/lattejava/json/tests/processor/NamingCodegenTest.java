/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class NamingCodegenTest {
  static ProcessorHarness.Result naming;

  @BeforeClass
  public void compileOnce() throws Exception {
    naming = ProcessorHarness.compile("naming");
    assertTrue(naming.success(), naming.diagnostics().toString());
  }

  private String roundTrip(String type, String companion, String json) throws Exception {
    try (var loader = (URLClassLoader) naming.loader()) {
      Class<?> t = loader.loadClass(type);
      Class<?> c = loader.loadClass(companion);
      Object o = c.getMethod("fromJSON", String.class).invoke(null, json);
      return (String) c.getMethod("toJSON", t).invoke(null, o);
    }
  }

  @Test
  public void snakeCaseKeys() throws Exception {
    // Use case: A snake-case type reads and writes its members under snake-case keys, acronyms included.
    String json = """
        {"user_name":"a","pack_size":3,"http_status":"ok"}""";
    assertEquals(roundTrip("demo.SnakeUser", "demo.internal.SnakeUserJSON", json), json);
  }

  @Test
  public void kebabCaseKeys() throws Exception {
    // Use case: A kebab-case type reads and writes its members under kebab-case keys.
    String json = """
        {"user-name":"a"}""";
    assertEquals(roundTrip("demo.KebabUser", "demo.internal.KebabUserJSON", json), json);
  }

  @Test
  public void pascalCaseKeys() throws Exception {
    // Use case: A Pascal-case type reads and writes its members under Pascal-case keys.
    String json = """
        {"UserName":"a"}""";
    assertEquals(roundTrip("demo.PascalUser", "demo.internal.PascalUserJSON", json), json);
  }

  @Test
  public void camelCaseAcronymKey() throws Exception {
    // Use case: A camel-case type title-cases an acronym in the wire key.
    String json = """
        {"userId":"a"}""";
    assertEquals(roundTrip("demo.CamelUser", "demo.internal.CamelUserJSON", json), json);
  }

  @Test
  public void identityUnchanged() throws Exception {
    // Use case: An identity type reads and writes its members under their Java names.
    String json = """
        {"userName":"a"}""";
    assertEquals(roundTrip("demo.IdentityUser", "demo.internal.IdentityUserJSON", json), json);
  }

  @Test
  public void renameOverridesStrategyAndEmptyNameFallsBack() throws Exception {
    // Use case: An explicit member name wins over the type's naming strategy, and an empty one falls back to the
    // strategy.
    String json = """
        {"user_name":"a","X-Request-ID":"b","fall_back":"c"}""";
    assertEquals(roundTrip("demo.Renamed", "demo.internal.RenamedJSON", json), json);
  }

  @Test
  public void nestedTypeUsesItsOwnStrategy() throws Exception {
    // Use case: A nested type's keys follow its own naming strategy, whatever the enclosing type uses.
    String json = """
        {"outer_name":"o","inner_thing":{"inner-field":"i"}}""";
    assertEquals(roundTrip("demo.Outer", "demo.internal.OuterJSON", json), json);
  }

  @Test
  public void duplicateWireKeyRejected() throws Exception {
    // Use case: Two members that resolve to the same wire key are a compile error naming the key and both members.
    ClassRejectionTest.assertFailsWith("badnaming", "duplicate JSON key [id] on members [first] and [second]");
  }

  @Test
  public void invalidWireKeyCharacterRejected() throws Exception {
    // Use case: A wire key holding a character that needs escaping in JSON is a compile error naming the key and the
    // member.
    ClassRejectionTest.assertFailsWith("badnaming_badchar",
        "JSON key [a\"b] for member [value] contains an invalid character (quote, backslash, or control character)");
  }
}
