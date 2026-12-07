/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class ClassRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void twoConstructorsRejected() throws Exception {
    // Use case: A class with more than one JSON constructor is a compile error naming the class.
    assertFailsWith("badclass_twoctor", "@JSON class [demo.TwoCtor] has [2] @JSONConstructor constructors; exactly one is allowed");
  }

  @Test
  public void noReaderRejected() throws Exception {
    // Use case: A constructor parameter with no matching reader on the class is a compile error naming the member.
    assertFailsWith("badclass_noreader", "no usable reader for member [secret] on [demo.NoReader]");
  }

  @Test
  public void constructorOnRecordRejected() throws Exception {
    // Use case: A JSON constructor on a record is a compile error, since a record already binds through its canonical
    // constructor.
    assertFailsWith("badrecord_jsonctor", "@JSONConstructor on record [demo.Bad] is redundant; records use their canonical constructor");
  }

  @Test
  public void nonPublicConstructorRejected() throws Exception {
    // Use case: A JSON constructor the companion cannot call is a compile error naming the class.
    assertFailsWith("badclass_privatector", "@JSONConstructor on [demo.PrivateCtor] must be public");
  }
}
