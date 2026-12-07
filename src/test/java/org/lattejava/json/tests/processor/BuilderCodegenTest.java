/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class BuilderCodegenTest {
  static ProcessorHarness.Result builders;
  static ProcessorHarness.Result directions;

  private static Object parse(ClassLoader loader, String json) throws Exception {
    return loader.loadClass("demo.internal.TokenJSON").getMethod("fromJSON", String.class).invoke(null, json);
  }

  /** Parses a {@code Token} under the named duplicate-key policy. */
  private static Object parse(ClassLoader loader, String json, String policy) throws Exception {
    Class<?> policyClass = loader.loadClass("demo.builders.json.DuplicateKeyPolicy");
    Class<?> configClass = loader.loadClass("demo.builders.json.JSONParserConfig");
    Object builder = configClass.getMethod("builder").invoke(null);
    Object value = Arrays.stream(policyClass.getEnumConstants()).filter(c -> c.toString().equals(policy)).findFirst().orElseThrow();
    builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, value);
    Object config = builder.getClass().getMethod("build").invoke(builder);
    return loader.loadClass("demo.internal.TokenJSON").getMethod("fromJSON", String.class, configClass).invoke(null, json, config);
  }

  @Test
  public void aBuilderDefaultStandsForAReadOnlyMember() throws Exception {
    // Use case: A read-only builder method is never called, so the document cannot set it and the builder default is
    // what gets written.
    try (var loader = (URLClassLoader) directions.loader()) {
      Class<?> t = loader.loadClass("demo.Ticket");
      Class<?> j = loader.loadClass("demo.internal.TicketJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {
            "id": "a",
            "issuedBy": "client"
          }""");
      assertEquals(t.getMethod("issuedBy").invoke(o), "server");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","issuedBy":"server"}""");
    }
  }

  @Test
  public void aBuilderMethodFailurePropagatesUnchanged() throws Exception {
    // Use case: An exception thrown by a builder method reaches the caller as thrown, not wrapped as a parse failure.
    try (var loader = (URLClassLoader) builders.loader()) {
      var e = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "x-y": 1
          }"""));
      assertSame(e.getCause().getClass(), IllegalArgumentException.class);
      assertEquals(e.getCause().getMessage(), "Claim [x-y] is reserved");
    }
  }

  @Test
  public void anAbsentOrNullKeyClearsTheBuilderDefault() throws Exception {
    // Use case: A member the document omits or sets to null is null on the parsed value, even when the builder defaults
    // it.
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");

      // The key is absent.
      assertNull(t.getMethod("kind").invoke(parse(loader, """
          {"id":"a"}""")));

      // The key is present and null.
      assertNull(t.getMethod("kind").invoke(parse(loader, """
          {
            "id": "a",
            "kind": null
          }""")));
    }
  }

  @Test
  public void aRepeatedKeyIsRejectedUnderTheRejectPolicy() throws Exception {
    // Use case: Under the reject policy a builder class refuses a repeated key, whether the builder declares it or it
    // lands in the catch-all.
    try (var loader = (URLClassLoader) builders.loader()) {
      // A declared key.
      var declared = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "id": "b"
          }""", "REJECT"));
      assertEquals(declared.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(declared.getCause().getMessage().contains("Duplicate JSON key [id]"), declared.getCause().getMessage());

      // A catch-all key.
      var unknown = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {
            "id": "a",
            "n": 1,
            "n": 2
          }""", "REJECT"));
      assertEquals(unknown.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(unknown.getCause().getMessage().contains("Duplicate JSON key [n]"), unknown.getCause().getMessage());
    }
  }

  @Test
  public void aRepeatedKeyKeepsItsFirstValueUnderTheKeepFirstPolicy() throws Exception {
    // Use case: Under the keep-first policy a builder class keeps the first value of a repeated key, declared or
    // catch-all.
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Object o = parse(loader, """
          {
            "id": "a",
            "n": 1,
            "id": "b",
            "n": 2
          }""", "KEEP_FIRST");
      assertEquals(t.getMethod("id").invoke(o), "a");
      assertEquals(t.getMethod("claims").invoke(o), Map.of("n", 1L));
    }
  }

  @Test
  public void aWriteOnlyMemberIsReadButNeverWritten() throws Exception {
    // Use case: A write-only builder method receives the document's value and the member is left out of the output.
    try (var loader = (URLClassLoader) directions.loader()) {
      Class<?> t = loader.loadClass("demo.Ticket");
      Class<?> j = loader.loadClass("demo.internal.TicketJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {
            "id": "a",
            "secret": "s"
          }""");
      assertEquals(t.getMethod("revealSecret").invoke(o), "s");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","issuedBy":"server"}""");
    }
  }

  @Test
  public void bigNumbersInTheCatchAllRoundTrip() throws Exception {
    // Use case: An integer too large for a long and a decimal with trailing zeros are read through the builder's
    // catch-all at full precision and written back unchanged.
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      String json = """
          {"count":0,"id":"a","big":123456789012345678901234567890,"dec":1.500}""";

      // Parse the document.
      Object o = parse(loader, json);
      assertEquals(t.getMethod("claims").invoke(o),
          Map.of("big", new BigInteger("123456789012345678901234567890"), "dec", new BigDecimal("1.500")));

      // Write it back.
      assertEquals(loader.loadClass("demo.internal.TokenJSON").getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @BeforeClass
  public void compileOnce() throws Exception {
    builders = ProcessorHarness.compile("builders");
    assertTrue(builders.success(), builders.diagnostics().toString());
    directions = ProcessorHarness.compile("builderdirections");
    assertTrue(directions.success(), directions.diagnostics().toString());
  }

  @Test
  public void ignoredFluentMethodIsNotAMember() throws Exception {
    // Use case: A key named after an ignored builder method is unknown, so it lands in the catch-all.
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Object o = parse(loader, """
          {
            "id": "a",
            "from": "z"
          }""");
      assertEquals(((Map<?, ?>) t.getMethod("claims").invoke(o)).get("from"), "z");
    }
  }

  @Test
  public void readsThroughTheBuilderAndRoundTrips() throws Exception {
    // Use case: A document is read through the builder, including a renamed member and the catch-all, and written back
    // unchanged.
    try (var loader = (URLClassLoader) builders.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      String json = """
          {"count":3,"id":"a","kind":"k","tag_list":["x","y"],"n":42,"o":{"k":"v"}}""";

      // Parse the document.
      Object o = parse(loader, json);
      assertEquals(t.getMethod("count").invoke(o), 3);
      assertEquals(t.getMethod("id").invoke(o), "a");
      assertEquals(t.getMethod("kind").invoke(o), "k");
      assertEquals(t.getMethod("tags").invoke(o), List.of("x", "y"));
      assertEquals(t.getMethod("claims").invoke(o), Map.of("n", 42L, "o", Map.of("k", "v")));

      // Write it back.
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void wrongTypedMemberIsRejected() throws Exception {
    // Use case: A declared builder member given the wrong JSON type fails the parse with an error naming the key.
    try (var loader = (URLClassLoader) builders.loader()) {
      var e = expectThrows(InvocationTargetException.class, () -> parse(loader, """
          {"id":7}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException");
      assertEquals(e.getCause().getMessage(), "Key [id] of type [Token] cannot be read from a JSON number");
    }
  }
}
