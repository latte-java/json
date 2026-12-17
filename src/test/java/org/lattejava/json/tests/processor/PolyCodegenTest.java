/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class PolyCodegenTest {
  static ProcessorHarness.Result poly;

  @BeforeClass
  public void compileOnce() throws Exception {
    poly = ProcessorHarness.compile("poly");
    assertTrue(poly.success(), poly.diagnostics().toString());
  }

  @Test
  public void rootRoundTripsDogDiscriminatorFirst() throws Exception {
    // Use case: A polymorphic document binds to the subtype its discriminator names and is written back with the
    // discriminator first.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      Class<?> pet = loader.loadClass("demo.Pet");
      String json = """
          {"petType":"Dog","name":"Rex","packSize":3}""";
      Object dog = petJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(loader.loadClass("demo.Dog").getMethod("name").invoke(dog), "Rex");
      assertEquals(petJson.getMethod("toJSON", pet).invoke(null, dog), json);
    }
  }

  @Test
  public void customDiscriminatorValueRoundTrips() throws Exception {
    // Use case: A subtype with an explicit discriminator value is selected by that value and writes it back.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      Class<?> pet = loader.loadClass("demo.Pet");
      String json = """
          {"petType":"kitty","name":"Whiskers","lives":9}""";
      Object cat = petJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(loader.loadClass("demo.Cat").getMethod("lives").invoke(cat), 9);
      assertEquals(petJson.getMethod("toJSON", pet).invoke(null, cat), json);
    }
  }

  @Test
  public void discriminatorLastOnInputStillDispatches() throws Exception {
    // Use case: A discriminator that trails the other members still selects the subtype.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      Object dog = petJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"name":"Rex","packSize":3,"petType":"Dog"}""");
      assertEquals(loader.loadClass("demo.Dog").getMethod("packSize").invoke(dog), 3);
    }
  }

  @Test
  public void toPrettyStringDelegatesToTheSubtypeCompanion() throws Exception {
    // Use case: Pretty output of a polymorphic value is the subtype's own pretty output, discriminator included.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      Class<?> pet = loader.loadClass("demo.Pet");
      Object dog = petJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"petType":"Dog","name":"Rex","packSize":3}""");
      assertEquals(petJson.getMethod("toPrettyString", pet).invoke(null, dog), """
          {
            "petType": "Dog",
            "name": "Rex",
            "packSize": 3
          }""");
    }
  }

  @Test
  public void toJSONBytesMatchesToJSON() throws Exception {
    // Use case: The byte output of a polymorphic value is the UTF-8 encoding of its string output.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      Class<?> pet = loader.loadClass("demo.Pet");
      Object dog = petJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"petType":"Dog","name":"Rex","packSize":3}""");
      String s = (String) petJson.getMethod("toJSON", pet).invoke(null, dog);
      byte[] b = (byte[]) petJson.getMethod("toJSONBytes", pet).invoke(null, dog);
      assertEquals(new String(b, StandardCharsets.UTF_8), s);
    }
  }

  @Test
  public void unknownDiscriminatorThrows() throws Exception {
    // Use case: A discriminator value no subtype claims is rejected with an error naming the value.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> petJson.getMethod("fromJSON", String.class).invoke(null, """
              {"petType":"Fish","name":"Nemo"}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Unknown discriminator value [Fish] for [petType]");
    }
  }

  @Test
  public void missingDiscriminatorThrows() throws Exception {
    // Use case: A polymorphic document with no discriminator is rejected with an error naming the missing key.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> petJson.getMethod("fromJSON", String.class).invoke(null, """
              {"name":"Anon"}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Discriminator key [petType] missing at path [$] position [0]");
    }
  }

  @Test
  public void strictSubtypeIgnoresDiscriminatorOnDirectParse() throws Exception {
    // Use case: A strict subtype parsed through its own companion accepts the discriminator key instead of rejecting it
    // as unknown.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> birdJson = loader.loadClass("demo.internal.BirdJSON");
      Object bird = birdJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"petType":"Bird","name":"Tweety"}""");
      assertEquals(loader.loadClass("demo.Bird").getMethod("name").invoke(bird), "Tweety");
    }
  }

  @Test
  public void subtypeToJSONEmitsDiscriminatorFirst() throws Exception {
    // Use case: A subtype written through its own companion still leads with the discriminator.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> catJson = loader.loadClass("demo.internal.CatJSON");
      Class<?> cat = loader.loadClass("demo.Cat");
      Object c = catJson.getMethod("fromJSON", String.class)
          .invoke(null, """
              {"petType":"kitty","name":"Whiskers","lives":9}""");
      assertEquals(catJson.getMethod("toJSON", cat).invoke(null, c), """
          {"petType":"kitty","name":"Whiskers","lives":9}""");
    }
  }

  @Test
  public void unknownDiscriminatorIsBoundedInTheError() throws Exception {
    // Use case: A very long unclaimed discriminator value is quoted in the error only up to the display limit.
    try (var loader = (URLClassLoader) poly.loader()) {
      Class<?> petJson = loader.loadClass("demo.internal.PetJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> petJson.getMethod("fromJSON", String.class).invoke(null, """
              {"petType":"{{value}}"}""".replace("{{value}}", "F".repeat(5000))));
      assertEquals(e.getCause().getMessage(), "Unknown discriminator value [" + "F".repeat(100) + "...] for [petType]");
    }
  }
}
