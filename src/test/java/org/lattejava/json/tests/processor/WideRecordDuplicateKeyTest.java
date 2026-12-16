/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Duplicate-key tracking for a type with more components than the 64-bit seen-mask can hold. Field ordinals below 64
 * are tracked in the mask; the rest fall back to an overflow set, and the two must behave identically.
 * {@code demo.Wide} has 70 components so both sides are exercised in one document.
 *
 * @author Brian Pontarelli
 */
public class WideRecordDuplicateKeyTest {

  private static ProcessorHarness.Result wide;

  @BeforeClass
  public void compileOnce() throws Exception {
    wide = ProcessorHarness.compile("wide");
    assertTrue(wide.success(), "fixture compile must succeed; " + wide.diagnostics());
  }

  private static Object config(URLClassLoader loader, String policyName) throws Exception {
    Class<?> configClass = loader.loadClass("demo.wide.json.JSONParserConfig");
    Class<?> policyClass = loader.loadClass("demo.wide.json.DuplicateKeyPolicy");
    Object policy = Arrays.stream(policyClass.getEnumConstants())
                          .filter(c -> c.toString().equals(policyName))
                          .findFirst()
                          .orElseThrow();
    Object builder = configClass.getMethod("builder").invoke(null);
    builder = builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, policy);
    return builder.getClass().getMethod("build").invoke(builder);
  }

  private static Object parse(URLClassLoader loader, String json, Object config) throws Throwable {
    Class<?> configClass = loader.loadClass("demo.wide.json.JSONParserConfig");
    Method fromJSON = loader.loadClass("demo.internal.WideJSON").getMethod("fromJSON", String.class, configClass);
    try {
      return fromJSON.invoke(null, json, config);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  /** {@code {"f0":"0","f1":"1",...}} over every component, with {@code repeat} appended a second time when non-null. */
  private static String document(String repeat) {
    StringBuilder json = new StringBuilder("{");
    for (int i = 0; i < 70; i++) {
      json.append(i == 0 ? "" : ",").append("\"f").append(i).append("\":\"").append(i).append('"');
    }
    if (repeat != null) {
      json.append(",\"").append(repeat).append("\":\"repeated\"");
    }
    return json.append('}').toString();
  }

  @Test
  public void everyComponentBindsWithNoDuplicates() throws Throwable {
    // Use case: A type wider than the duplicate-tracking bitmask binds every member when no key repeats.
    try (var loader = (URLClassLoader) wide.loader()) {
      Object parsed = parse(loader, document(null), config(loader, "REJECT"));
      Class<?> wideClass = loader.loadClass("demo.Wide");
      assertEquals(wideClass.getMethod("f0").invoke(parsed), "0");
      assertEquals(wideClass.getMethod("f63").invoke(parsed), "63");
      assertEquals(wideClass.getMethod("f69").invoke(parsed), "69");
    }
  }

  @Test
  public void duplicateBelowTheMaskBoundaryRejected() throws Exception {
    // Use case: A repeat of the last key the bitmask tracks is rejected under the reject policy.
    try (var loader = (URLClassLoader) wide.loader()) {
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, document("f63"), config(loader, "REJECT")));
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(thrown.getMessage().contains("Duplicate JSON key [f63]"), thrown.getMessage());
    }
  }

  @Test
  public void duplicateAboveTheMaskBoundaryRejected() throws Exception {
    // Use case: A repeat of a key past the bitmask is tracked by name and rejected under the reject policy.
    try (var loader = (URLClassLoader) wide.loader()) {
      Throwable thrown = expectThrows(Throwable.class, () -> parse(loader, document("f69"), config(loader, "REJECT")));
      assertEquals(thrown.getClass().getSimpleName(), "JSONProcessingException");
      assertTrue(thrown.getMessage().contains("Duplicate JSON key [f69]"), thrown.getMessage());
    }
  }

  @Test
  public void keepFirstAboveTheMaskBoundaryKeepsTheEarlierValue() throws Throwable {
    // Use case: Under keep-first a repeat of a key past the bitmask is discarded and the first value stands.
    try (var loader = (URLClassLoader) wide.loader()) {
      Object parsed = parse(loader, document("f69"), config(loader, "KEEP_FIRST"));
      assertEquals(loader.loadClass("demo.Wide").getMethod("f69").invoke(parsed), "69");
    }
  }

  @Test
  public void keepLastAboveTheMaskBoundaryKeepsTheLaterValue() throws Throwable {
    // Use case: Under keep-last a repeat of a key past the bitmask replaces the earlier value.
    try (var loader = (URLClassLoader) wide.loader()) {
      Object parsed = parse(loader, document("f69"), config(loader, "KEEP_LAST"));
      assertEquals(loader.loadClass("demo.Wide").getMethod("f69").invoke(parsed), "repeated");
    }
  }
}
