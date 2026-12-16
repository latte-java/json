/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * {@code @JSONField(asString = true)} on a type that cannot have a constructor at all -- an interface with a
 * {@code public static of(String)} interning factory. Without the factory half of the contract this shape is
 * unreachable, since {@code hasStringConstructor()} can never hold for an interface.
 *
 * @author Brian Pontarelli
 */
public class StringFactoryCodegenTest {

  private static ProcessorHarness.Result stringFactory;

  @BeforeClass
  public void compileOnce() throws Exception {
    stringFactory = ProcessorHarness.compile("stringfactory");
    assertTrue(stringFactory.success(), "fixture compile must succeed; " + stringFactory.diagnostics());
  }

  @Test
  public void deserializesThroughTheStaticFactory() throws Exception {
    // Use case: A string-convertible member whose type has no constructor is read through the type's static factory.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Object token = tokenJson.getMethod("fromJSON", String.class)
                              .invoke(null, """
                                  {
                                    "alg": "RS256",
                                    "kid": "k1"
                                  }""");
      Object alg = tokenClass.getMethod("alg").invoke(token);
      assertEquals(alg.toString(), "RS256");
    }
  }

  @Test
  public void factoryInterningIsPreserved() throws Exception {
    // Use case: A value read through the factory is the same instance the factory interns.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Class<?> algClass = loader.loadClass("demo.Alg");
      Object interned = algClass.getField("RS256").get(null);
      Object token = tokenJson.getMethod("fromJSON", String.class)
                              .invoke(null, """
                                  {
                                    "alg": "RS256",
                                    "kid": "k1"
                                  }""");
      assertSame(tokenClass.getMethod("alg").invoke(token), interned);
    }
  }

  @Test
  public void aFactoryReturningNullIsAParseFailureNotANullMember() throws Exception {
    // Use case: A factory that returns null for a value it does not recognize fails the parse instead of binding null.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Method fromJSON = loader.loadClass("demo.internal.TokenJSON").getMethod("fromJSON", String.class);
      var invocationException = expectThrows(InvocationTargetException.class,
          () -> fromJSON.invoke(null, """
              {
                "alg": "NOT_AN_ALG",
                "kid": "k1"
              }"""));
      Throwable cause = invocationException.getCause();
      assertEquals(cause.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(cause.getMessage().contains("[NOT_AN_ALG]"), cause.getMessage());
    }
  }

  @Test
  public void aJSONNullStillBindsWithoutInvokingTheFactory() throws Exception {
    // Use case: A JSON null binds as null without reaching the factory.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Object token = loader.loadClass("demo.internal.TokenJSON")
                           .getMethod("fromJSON", String.class)
                           .invoke(null, """
                               {
                                 "alg": null,
                                 "kid": "k1"
                               }""");
      assertNull(loader.loadClass("demo.Token").getMethod("alg").invoke(token));
    }
  }

  @Test
  public void serializesThroughToString() throws Exception {
    // Use case: A string-convertible member is written as its string form.
    try (var loader = (URLClassLoader) stringFactory.loader()) {
      Class<?> tokenJson = loader.loadClass("demo.internal.TokenJSON");
      Class<?> tokenClass = loader.loadClass("demo.Token");
      Class<?> algClass = loader.loadClass("demo.Alg");
      Object alg = algClass.getMethod("of", String.class).invoke(null, "ES256");
      Object token = tokenClass.getConstructor(algClass, String.class).newInstance(alg, "k2");
      String json = (String) tokenJson.getMethod("toJSON", tokenClass).invoke(null, token);
      assertEquals(json, """
          {"alg":"ES256","kid":"k2"}""");
    }
  }
}
