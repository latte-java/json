/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class BeanRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void noPublicNoArgCtorRejected() throws Exception {
    // Use case: A bean with no public no-argument constructor and no JSON constructor is a compile error naming the
    // class.
    assertFailsWith("badbean_noctor", "@JSON class [demo.NoCtor] requires a public no-arg constructor, or a @JSONConstructor");
  }

  @Test
  public void emptyBeanRejected() throws Exception {
    // Use case: A bean with nothing to serialize is a compile error naming the class.
    assertFailsWith("badbean_empty", "@JSON class [demo.Empty] has no serializable properties");
  }

  @Test
  public void noAccessorPropertyRejected() throws Exception {
    // Use case: An annotated bean member the companion can neither read nor write is a compile error naming the member.
    assertFailsWith("badbean_noaccessor", "member [secret] on [demo.NoAccessor] has neither a usable reader nor writer");
  }

  @Test
  public void unsupportedPropertyTypeRejected() throws Exception {
    // Use case: A bean property of a type outside the supported list is a compile error naming the member and the type.
    assertFailsWith("badbean_unsupported", "@JSON member [worker] has unsupported type [java.lang.Thread]");
  }

  @Test
  public void conflictingDirectionRejected() throws Exception {
    // Use case: A direction attribute that leaves a bean property neither serialized nor deserialized is a compile
    // error naming the member.
    assertFailsWith("badbean_conflictdir", "@JSONField direction on member [computed] on [demo.Conflict] leaves it neither serialized nor deserialized");
  }
}
