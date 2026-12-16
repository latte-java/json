/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class CatchAllRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void wrongTypeRejected() throws Exception {
    // Use case: A catch-all member that is not a string-keyed map of objects is a compile error naming the member.
    assertFailsWith("badcatchall_type", "@JSONCatchAll member [bad] must be of type Map<String, Object>");
  }

  @Test
  public void twoCatchAllsRejected() throws Exception {
    // Use case: A type with more than one catch-all member is a compile error naming the type.
    assertFailsWith("badcatchall_two", "type [demo.Two] declares [2] @JSONCatchAll members; at most one is allowed");
  }

  @Test
  public void catchAllWithFieldRejected() throws Exception {
    // Use case: A catch-all member that also carries the member annotation is a compile error naming the member.
    assertFailsWith("badcatchall_field", "@JSONCatchAll member [m] cannot also be annotated @JSONField");
  }
}
