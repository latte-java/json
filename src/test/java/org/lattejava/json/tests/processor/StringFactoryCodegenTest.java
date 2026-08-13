/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/** {@code @JSONField(asString = true)} on a type that cannot have a constructor at all -- an interface with a
 * {@code public static of(String)} interning factory. Without the factory half of the contract this shape is
 * unreachable, since {@code hasStringConstructor()} can never hold for an interface. */
public class StringFactoryCodegenTest {

  private static ProcessorHarness.Result stringFactory;

  @BeforeClass
  public void compileOnce() throws Exception {
    stringFactory = ProcessorHarness.compile("stringfactory");
    assertTrue(stringFactory.success(), "fixture compile must succeed; " + stringFactory.diagnostics());
  }

  @Test
  public void deserializesThroughTheStaticFactory() throws Exception {
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Object token = tokenJson.getMethod("fromJSON", String.class)
                              .invoke(null, "{\"alg\":\"RS256\",\"kid\":\"k1\"}");
      Object alg = tokenClass.getMethod("alg").invoke(token);
      assertEquals(alg.toString(), "RS256");
    }
  }

  @Test
  public void factoryInterningIsPreserved() throws Exception {
    // Use case: reading through of() rather than a constructor is what makes the interned constant reachable, so
    // reference equality against it must hold -- that is the whole reason the factory half exists.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Class<?> algClass = loader.loadClass("demo.Alg");
      Object interned = algClass.getField("RS256").get(null);
      Object token = tokenJson.getMethod("fromJSON", String.class)
                              .invoke(null, "{\"alg\":\"RS256\",\"kid\":\"k1\"}");
      assertSame(tokenClass.getMethod("alg").invoke(token), interned);
    }
  }

  @Test
  public void serializesThroughToString() throws Exception {
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Class<?> algClass = loader.loadClass("demo.Alg");
      Object alg = algClass.getMethod("of", String.class).invoke(null, "ES256");
      Object token = tokenClass.getConstructor(algClass, String.class).newInstance(alg, "k2");
      String json = (String) tokenJson.getMethod("toJSON", tokenClass).invoke(null, token);
      assertEquals(json, "{\"alg\":\"ES256\",\"kid\":\"k2\"}");
    }
  }
}
