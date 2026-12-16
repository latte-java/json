/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Compile-time rejections for {@code @JSONField(asString = true)}. The opt-in exists precisely so that a type with an
 * unrelated single-String constructor is never bound by accident, so the contract is checked, not inferred.
 *
 * @author Brian Pontarelli
 */
public class StringConvertibleRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void missingStringConstructorRejected() throws Exception {
    // Use case: A string-convertible member whose type offers neither a string constructor nor a string factory is a
    // compile error naming the member and the type.
    assertFailsWith("badasstring_nostringctor", "@JSONField(asString) on member [tag] requires type [demo.NoCtor] to declare either a public constructor taking a single String, or a public static [of(String)] returning that type");
  }

  @Test
  public void missingToStringRejected() throws Exception {
    // Use case: A string-convertible member whose type declares no string rendering of its own is a compile error
    // naming the member and the type.
    assertFailsWith("badasstring_notostring", "@JSONField(asString) on member [tag] requires type [demo.NoToString] to declare toString()");
  }

  @Test
  public void alreadySupportedTypeRejected() throws Exception {
    // Use case: The string-convertible opt-in on a type the library already supports is a compile error naming the
    // member and the type.
    assertFailsWith("badasstring_supported", "@JSONField(asString) on member [id] has no effect on type [java.util.UUID], which is already supported");
  }

  @Test
  public void collectionTypeRejected() throws Exception {
    // Use case: The string-convertible opt-in on a collection is a compile error, since it converts the member's own
    // type and never its elements.
    assertFailsWith("badasstring_collection", "@JSONField(asString) on member [tags] cannot be used on collection type [java.util.List<java.lang.String>]; it converts the member's own type, not its elements");
  }

  @Test
  public void combinedWithFormatRejected() throws Exception {
    // Use case: The string-convertible opt-in combined with a format pattern is a compile error naming the member.
    assertFailsWith("badasstring_format", "@JSONField member [when] sets asString with format or instant");
  }

  @Test
  public void unannotatedTypeStillRejected() throws Exception {
    // Use case: A member whose type meets the string-convertible contract but does not opt in stays an unsupported-type
    // error, so the contract is never inferred.
    assertFailsWith("badasstring_nooptin", "@JSON member [version] references type [demo.SemVer] which is not @JSON-annotated");
  }
}
