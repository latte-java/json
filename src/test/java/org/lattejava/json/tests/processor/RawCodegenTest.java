/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class RawCodegenTest {
  static ProcessorHarness.Result raw;

  @BeforeClass
  public void compileOnce() throws Exception {
    raw = ProcessorHarness.compile("raw");
    assertTrue(raw.success(), raw.diagnostics().toString());
  }

  @Test
  public void capturesWholeObjectVerbatim() throws Exception {
    // Use case: The raw member receives the input object's text exactly as written, whitespace included, while the
    // declared members still bind.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      String json = """
          { "sub" : "bob", "exp": 123 }""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("sub").invoke(o), "bob");
      assertEquals(t.getMethod("exp").invoke(o), 123L);
      assertEquals(t.getMethod("raw").invoke(o), json, "raw must be the verbatim input object");
    }
  }

  @Test
  public void byteOverloadCapturesSameSpanAsStringOverload() throws Exception {
    // Use case: The byte-array entry point captures the same raw text as the string one.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      String json = """
          { "sub" : "bob", "exp": 123 }""";
      byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
      Object viaString = j.getMethod("fromJSON", String.class).invoke(null, json);
      Object viaBytes = j.getMethod("fromJSON", byte[].class).invoke(null, (Object) bytes);
      assertEquals(t.getMethod("raw").invoke(viaBytes), json, "the byte[] entry point must capture the same span");
      assertEquals(t.getMethod("raw").invoke(viaBytes), t.getMethod("raw").invoke(viaString),
          "both entry points must agree on the captured raw text");
    }
  }

  @Test
  public void rawIsNeverSerialized() throws Exception {
    // Use case: The raw member is left out of the output, which is rebuilt from the declared members.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          { "sub" : "bob", "exp": 123 }""");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"sub":"bob","exp":123}""");
    }
  }

  @Test
  public void rawKeyInInputIsAnUnknownKeyNotABinding() throws Exception {
    // Use case: A key spelled like the raw member's name does not bind to it; the member still holds the whole object.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Token");
      Class<?> j = loader.loadClass("demo.internal.TokenJSON");
      String json = """
          {"sub":"bob","exp":1,"raw":"ignored"}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("raw").invoke(o), json, "the [raw] key must not bind; the whole object wins");
    }
  }

  @Test
  public void nestedTypeCapturesItsOwnSlice() throws Exception {
    // Use case: A nested type's raw member holds only the nested object, while the outer one holds the whole document.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> env = loader.loadClass("demo.Envelope");
      Class<?> inner = loader.loadClass("demo.Inner");
      Class<?> j = loader.loadClass("demo.internal.EnvelopeJSON");
      String json = """
          {"kind":"k","inner":{"y":7}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(env.getMethod("raw").invoke(o), json);
      Object in = env.getMethod("inner").invoke(o);
      assertEquals(inner.getMethod("raw").invoke(in), """
          {"y":7}""", "nested type gets only its own object");
    }
  }

  @Test
  public void arrayElementsEachCaptureTheirOwnSlice() throws Exception {
    // Use case: Each array element's raw member holds only that element's text, whitespace included.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> batch = loader.loadClass("demo.Batch");
      Class<?> inner = loader.loadClass("demo.Inner");
      Class<?> j = loader.loadClass("demo.internal.BatchJSON");
      String json = """
          {"items":[{"y":1},{ "y" : 2 }]}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);

      // Verify the outer capture.
      assertEquals(batch.getMethod("raw").invoke(o), json);

      // Verify each element's capture.
      var items = (List<?>) batch.getMethod("items").invoke(o);
      assertEquals(items.size(), 2);
      assertEquals(inner.getMethod("raw").invoke(items.get(0)), """
          {"y":1}""");
      assertEquals(inner.getMethod("raw").invoke(items.get(1)), """
          { "y" : 2 }""");
    }
  }

  @Test
  public void emptyObjectCapturesBraces() throws Exception {
    // Use case: An empty object is captured as its braces, and a type with only a raw member is written as an empty
    // object.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.OnlyRaw");
      Class<?> j = loader.loadClass("demo.internal.OnlyRawJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, "{}");
      assertEquals(t.getMethod("raw").invoke(o), "{}");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), "{}", "a raw-only type serializes to an empty object");
    }
  }

  @Test
  public void multiByteContentDoesNotShiftTheSlice() throws Exception {
    // Use case: Multi-byte characters ahead of a nested object do not shift the nested raw text.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> env = loader.loadClass("demo.Envelope");
      Class<?> inner = loader.loadClass("demo.Inner");
      Class<?> j = loader.loadClass("demo.internal.EnvelopeJSON");
      String json = """
          {"kind":"é€漢","inner":{"y":7}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(env.getMethod("raw").invoke(o), json);
      assertEquals(inner.getMethod("raw").invoke(env.getMethod("inner").invoke(o)), """
          {"y":7}""");
    }
  }

  @Test
  public void constructorClassCapturesRaw() throws Exception {
    // Use case: A constructor class receives the raw text through its constructor parameter and leaves it out of the
    // output.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Config");
      Class<?> j = loader.loadClass("demo.internal.ConfigJSON");
      String json = """
          { "name" : "n" }""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("getName").invoke(o), "n");
      assertEquals(t.getMethod("rawText").invoke(o), json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"name":"n"}""");
    }
  }

  @Test
  public void beanCapturesRawThroughItsSetter() throws Exception {
    // Use case: A bean receives the raw text through its setter and leaves it out of the output.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Session");
      Class<?> j = loader.loadClass("demo.internal.SessionJSON");
      String json = """
          { "id" : "s1" }""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("getId").invoke(o), "s1");
      assertEquals(t.getMethod("rawText").invoke(o), json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"s1"}""");
    }
  }

  @Test
  public void beanCapturesRawWhenTheAnnotationIsOnlyOnTheGetter() throws Exception {
    // Use case: A bean whose raw marker sits on the getter alone still receives the raw text and leaves it out of the
    // output.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.GetterOnlyRaw");
      Class<?> j = loader.loadClass("demo.internal.GetterOnlyRawJSON");
      String json = """
          { "id" : "g1" }""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("getId").invoke(o), "g1");
      assertEquals(t.getMethod("getRaw").invoke(o), json, "@JSONRaw on the getter alone must still be honored");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"g1"}""");
    }
  }

  @Test
  public void polymorphicSubtypeCaptureIncludesTheDiscriminator() throws Exception {
    // Use case: A polymorphic subtype's raw member holds its whole object, discriminator key included.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> kennel = loader.loadClass("demo.Kennel");
      Class<?> dog = loader.loadClass("demo.Dog");
      Class<?> j = loader.loadClass("demo.internal.KennelJSON");
      String json = """
          {"pet":{"petType":"Dog","name":"rex"}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(kennel.getMethod("raw").invoke(o), json);
      Object pet = kennel.getMethod("pet").invoke(o);
      assertEquals(dog.getMethod("raw").invoke(pet), """
          {"petType":"Dog","name":"rex"}""",
          "the subtype slice includes the discriminator key");
    }
  }

  @Test
  public void catchAllAndRawCoexist() throws Exception {
    // Use case: With both a raw member and a catch-all, the raw member holds the whole object and the catch-all takes
    // the unknown keys, including one spelled like the raw member.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Loose");
      Class<?> j = loader.loadClass("demo.internal.LooseJSON");
      String json = """
          {"id":"a","raw":"x","n":1}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);

      // Verify the raw member.
      assertEquals(t.getMethod("raw").invoke(o), json, "raw gets the whole object");

      // Verify the catch-all.
      var extras = (Map<?, ?>) t.getMethod("extras").invoke(o);
      assertEquals(extras.get("raw"), "x", "the [raw] key is unknown, so the catch-all takes it");
      assertEquals(extras.get("n"), 1L);

      // Write it back.
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","raw":"x","n":1}""");
    }
  }

  @Test
  public void strictModeRejectsAKeyMatchingTheRawMemberName() throws Exception {
    // Use case: A strict type rejects a key spelled like its raw member as unknown, since the raw member owns no wire
    // key.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> j = loader.loadClass("demo.internal.StrictJSON");
      var m = j.getMethod("fromJSON", String.class);
      var e = expectThrows(InvocationTargetException.class,
          () -> m.invoke(null, """
              {"id":"a","raw":"x"}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Unknown JSON key [raw] for type [Strict]");
    }
  }

  @Test
  public void strictModeStillCapturesRaw() throws Exception {
    // Use case: A strict type still fills its raw member when the document holds only declared keys.
    try (var loader = (URLClassLoader) raw.loader()) {
      Class<?> t = loader.loadClass("demo.Strict");
      Class<?> j = loader.loadClass("demo.internal.StrictJSON");
      String json = """
          {"id":"a"}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("raw").invoke(o), json);
    }
  }
}
