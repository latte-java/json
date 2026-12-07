/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * {@code @JSONField(omitEmpty)} and {@code @JSONField(singleValueAsArray)}. The motivating case is a JWT
 * {@code aud} claim, which is absent when unused and may arrive as either a bare string or an array.
 *
 * @author Brian Pontarelli
 */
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

  private static Object fromJSON(URLClassLoader loader, String json) throws Exception {
    return loader.loadClass("demo.internal.ClaimsJSON").getMethod("fromJSON", String.class).invoke(null, json);
  }

  private static Object read(URLClassLoader loader, Object claims, String component) throws Exception {
    return loader.loadClass("demo.Claims").getMethod(component).invoke(claims);
  }

  private static Object claims(URLClassLoader loader, List<String> aud, Map<String, String> tags, String iss)
      throws Exception {
    return claims(loader, aud, tags, Set.of(), Map.of(), iss);
  }

  private static Object claims(URLClassLoader loader, List<String> aud, Map<String, String> tags,
                               Set<String> scopes, Map<String, Object> dynamic, String iss) throws Exception {
    return loader.loadClass("demo.Claims")
                 .getConstructor(List.class, Map.class, Set.class, Map.class, List.class, Set.class, String.class)
                 .newInstance(aud, tags, scopes, dynamic, null, null, iss);
  }

  @Test
  public void omitEmptyDropsAnEmptyListAndMap() throws Exception {
    // Use case: Empty collections marked omit-empty are left out of the written document.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), "i")), """
          {"iss":"i"}""");
    }
  }

  @Test
  public void omitEmptyKeepsAPopulatedCollection() throws Exception {
    // Use case: A populated collection marked omit-empty is written.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of("a"), Map.of(), "i")), """
          {"aud":["a"],"iss":"i"}""");
    }
  }

  @Test
  public void omitEmptyLeavesNullHandlingToOmitNulls() throws Exception {
    // Use case: A null collection marked omit-empty is still dropped by null omission, so absent and empty write the
    // same.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, null, null, "i")), """
          {"iss":"i"}""");
    }
  }

  @Test
  public void omitEmptyAppliesToEverySupportedCollectionKind() throws Exception {
    // Use case: Omit-empty drops an empty list, set, typed map and dynamic map, and writes each one when it is
    // populated.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of(), Map.of(), "i")), """
          {"iss":"i"}""");

      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of("s"), Map.of(), "i")),
          """
              {"scopes":["s"],"iss":"i"}""");
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of(), Set.of(), Map.of("k", "v"), "i")),
          """
              {"dynamic":{"k":"v"},"iss":"i"}""");
      assertEquals(toJSON(loader, claims(loader, List.of(), Map.of("t", "v"), Set.of(), Map.of(), "i")),
          """
              {"tags":{"t":"v"},"iss":"i"}""");
    }
  }

  @Test
  public void singleValueAsArrayReadsABareStringAsAOneElementList() throws Exception {
    // Use case: A bare string where a list is expected is read as a one-element list.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(read(loader, fromJSON(loader, """
          {
            "aud": "one",
            "iss": "i"
          }"""), "aud"), List.of("one"));
    }
  }

  @Test
  public void singleValueAsArrayStillReadsAnArray() throws Exception {
    // Use case: A member that accepts a bare string still reads an ordinary array.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(read(loader, fromJSON(loader, """
          {
            "aud": ["one", "two"],
            "iss": "i"
          }"""), "aud"),
          List.of("one", "two"));
    }
  }

  @Test
  public void singleValueAsArrayWritesBackAsAnArray() throws Exception {
    // Use case: A value read from the bare-string form is written back as an array, since the option only affects
    // reading.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      assertEquals(toJSON(loader, fromJSON(loader, """
          {"aud":"one","iss":"i"}""")),
          """
              {"aud":["one"],"iss":"i"}""");
    }
  }

  @Test
  public void singleValueAsArrayYieldsTheSameMutableTypesTheArrayPathDoes() throws Exception {
    // Use case: A collection read from the bare-string form is mutable, as one read from an array is.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object fromScalar = fromJSON(loader, """
          {
            "aud": "one",
            "roles": "admin",
            "iss": "i"
          }""");
      @SuppressWarnings("unchecked")
      List<String> aud = (List<String>) read(loader, fromScalar, "aud");
      @SuppressWarnings("unchecked")
      Set<String> roles = (Set<String>) read(loader, fromScalar, "roles");

      aud.add("two");
      roles.add("user");
      assertEquals(aud, List.of("one", "two"));
      assertEquals(roles, Set.of("admin", "user"));
    }
  }

  /** A singleValueAsArray member, and a non-array JSON value that is not a string. */
  @DataProvider
  public Object[][] nonStringScalars() {
    return new Object[][]{
        {"aud", "1", "number"},
        {"aud", "true", "boolean"},
        {"roles", "1.5", "number"},
        {"ids", "false", "boolean"}
    };
  }

  @Test(dataProvider = "nonStringScalars")
  public void singleValueAsArrayRejectsNonStringScalars(String member, String value, String shape) throws Exception {
    // Use case: A number or boolean where a bare string is accepted fails the parse as a type mismatch.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      var e = expectThrows(InvocationTargetException.class,
          () -> fromJSON(loader, """
              {
                "{{member}}": {{value}},
                "iss": "i"
              }""".replace("{{member}}", member).replace("{{value}}", value)));
      assertEquals(e.getCause().getMessage(),
          "Key [" + member + "] of type [Claims] cannot be read from a JSON " + shape);
    }
  }

  @Test(dataProvider = "singleValueMembers")
  public void singleValueAsArrayLeavesAJSONNullUnbound(String member) throws Exception {
    // Use case: A JSON null leaves the member null instead of producing a collection that holds null.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object parsed = fromJSON(loader, """
          {
            "{{member}}": null,
            "iss": "i"
          }""".replace("{{member}}", member));
      assertNull(read(loader, parsed, member));
    }
  }

  /** Each member that accepts a single value in place of an array. */
  @DataProvider
  public Object[][] singleValueMembers() {
    return new Object[][]{{"aud"}, {"roles"}, {"ids"}};
  }

  @Test
  public void singleValueAsArrayAcceptsANonStringElementTypeReadFromAJSONString() throws Exception {
    // Use case: A bare string is converted to the element type, so an element type other than String that reads from a
    // string is accepted.
    try (var loader = (URLClassLoader) collectionPolicy.loader()) {
      Object parsed = fromJSON(loader, """
          {
            "ids": "5c3f1e64-0000-4000-8000-000000000001",
            "iss": "i"
          }""");
      assertEquals(read(loader, parsed, "ids"),
          List.of(UUID.fromString("5c3f1e64-0000-4000-8000-000000000001")));
    }
  }
}
