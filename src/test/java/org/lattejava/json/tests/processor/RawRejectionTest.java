/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class RawRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void nonStringRejected() throws Exception {
    // Use case: A raw member that is not a string is a compile error naming the member and the type found.
    assertFailsWith("badraw_type", "@JSONRaw member [bad] must be of type String but found [int]");
  }

  @Test
  public void twoRawMembersRejected() throws Exception {
    // Use case: A type with more than one raw member is a compile error naming the type.
    assertFailsWith("badraw_two", "type [demo.Two] declares [2] @JSONRaw members; at most one is allowed");
  }

  @Test
  public void rawWithFieldRejected() throws Exception {
    // Use case: A raw member that also carries the member annotation is a compile error naming the member.
    assertFailsWith("badraw_field", "@JSONRaw member [m] cannot also be annotated @JSONField");
  }

  @Test
  public void rawWithCatchAllRejected() throws Exception {
    // Use case: A raw member that is also the catch-all is a compile error naming the member.
    assertFailsWith("badraw_catchall", "@JSONRaw member [m] cannot also be annotated @JSONCatchAll");
  }

  @Test
  public void beanRawWithoutWriterRejected() throws Exception {
    // Use case: A raw bean property the companion cannot write to is a compile error naming the member and the class.
    assertFailsWith("badraw_nowriter", "@JSONRaw member [raw] on [demo.NoWriter] has no usable writer");
  }

  @Test
  public void beanSplitPlacementRejected() throws Exception {
    // Use case: A bean property with the catch-all marker on its field and the raw marker on its getter is still a
    // compile error, so the raw marker is never dropped silently.
    assertFailsWith("badraw_beansplit", "@JSONRaw member [extra] cannot also be annotated @JSONCatchAll");
  }

  @Test
  public void beanNonStringRawRejected() throws Exception {
    // Use case: A raw bean property that is not a string is a compile error naming the member and the type found, as it
    // is for a record.
    assertFailsWith("badraw_beantype", "@JSONRaw member [raw] must be of type String but found [int]");
  }

  @Test
  public void beanRawWithFieldRejected() throws Exception {
    // Use case: A raw bean property that also carries the member annotation is a compile error naming the member, as it
    // is for a record.
    assertFailsWith("badraw_beanfield", "@JSONRaw member [raw] cannot also be annotated @JSONField");
  }

  @Test
  public void beanTwoRawMembersRejected() throws Exception {
    // Use case: A bean with more than one raw property is a compile error naming the class, as it is for a record.
    assertFailsWith("badraw_beantwo", "type [demo.BeanTwo] declares [2] @JSONRaw members; at most one is allowed");
  }
}
