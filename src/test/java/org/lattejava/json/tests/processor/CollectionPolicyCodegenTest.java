/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/** {@code @JSONField(omitEmpty)} and {@code @JSONField(singleValueAsArray)}. The motivating case is a JWT
 * {@code aud} claim, which is absent when unused and may arrive as either a bare string or an array. */
public class CollectionPolicyCodegenTest {

  private static ProcessorHarness.Result collectionPolicy;

  @BeforeClass
  public void compileOnce() throws Exception {
    collectionPolicy = ProcessorHarness.compile("collectionpolicy");
    assertTrue(collectionPolicy.success(), "fixture compile must succeed; " + collectionPolicy.diagnostics());
  }

  private static String toJSON(URLClassLoader loader, Object claims) throws Exception {
    Class<?> claimsClass = loader.loadClass("demo.Claims");
    return (String) loader.loadClass("demo.internal.ClaimsJSON")
                          .getMethod("toJSON", claimsClass)
                          .invoke(null, claims);
  }

  private static Object claims(URLClassLoader loader, List<String> aud, Map<String, String> tags, String iss)
      throws Exception {
    return claims(loader, aud, tags, Set.of(), Map.of(), iss);
  }

  private static Object claims(URLClassLoader loader, List<String> aud, Map<String, String> tags,
                               Set<String> scopes, Map<String, Object> dynamic, String iss) throws Exception {
    return loader.loadClass("demo.Claims")
                 .getConstructor(List.class, Map.class, Set.class, Map.class, String.class)
                 .newInstance(aud, tags, scopes, dynamic, iss);
  }

  @Test
  public void omitEmptyDropsAnEmptyListAndMap() throws Exception {
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), "i")), "{\"iss\":\"i\"}");
    }
  }

  @Test
  public void omitEmptyKeepsAPopulatedCollection() throws Exception {
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of("a"), Map.of(), "i")), "{\"aud\":[\"a\"],\"iss\":\"i\"}");
    }
  }

  @Test
  public void omitEmptyLeavesNullHandlingToOmitNulls() throws Exception {
    // Use case: a null collection was already dropped by omitNulls; omitEmpty must not change that, so an absent
    // member and an empty one serialize identically.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, null, null, "i")), "{\"iss\":\"i\"}");
    }
  }

  @Test
  public void omitEmptyAppliesToEverySupportedCollectionKind() throws Exception {
    // Use case: omitEmpty is validated against isCollection(), so it must behave identically for List, Set, a typed
    // Map, and a dynamic Map<String, Object> -- the four member kinds that predicate admits.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of(), Map.of(), "i")), "{\"iss\":\"i\"}");

      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of("s"), Map.of(), "i")),
          "{\"scopes\":[\"s\"],\"iss\":\"i\"}");
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of(), Map.of("k", "v"), "i")),
          "{\"dynamic\":{\"k\":\"v\"},\"iss\":\"i\"}");
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of("t", "v"), Set.of(), Map.of(), "i")),
          "{\"tags\":{\"t\":\"v\"},\"iss\":\"i\"}");
    }
  }

  @Test
  public void singleValueAsArrayReadsABareStringAsAOneElementList() throws Exception {
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object parsed = loader.loadClass("demo.internal.ClaimsJSON")
                            .getMethod("fromJSON", String.class)
                            .invoke(null, "{\"aud\":\"one\",\"iss\":\"i\"}");
      assertEquals(loader.loadClass("demo.Claims").getMethod("aud").invoke(parsed), List.of("one"));
    }
  }

  @Test
  public void singleValueAsArrayStillReadsAnArray() throws Exception {
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object parsed = loader.loadClass("demo.internal.ClaimsJSON")
                            .getMethod("fromJSON", String.class)
                            .invoke(null, "{\"aud\":[\"one\",\"two\"],\"iss\":\"i\"}");
      assertEquals(loader.loadClass("demo.Claims").getMethod("aud").invoke(parsed), List.of("one", "two"));
    }
  }

  @Test
  public void singleValueAsArrayWritesBackAsAnArray() throws Exception {
    // Use case: the attribute is deserialize-only, so a document read from the scalar form is written back as a
    // one-element array rather than round-tripping to its original shape. Asserted so the asymmetry stays deliberate.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object parsed = loader.loadClass("demo.internal.ClaimsJSON")
                            .getMethod("fromJSON", String.class)
                            .invoke(null, "{\"aud\":\"one\",\"iss\":\"i\"}");
      assertEquals(toJSON(loader, parsed), "{\"aud\":[\"one\"],\"iss\":\"i\"}");
    }
  }
}
