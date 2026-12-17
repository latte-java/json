/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

/** Compile-time rejections for {@code @JSONField(asNumber = true)}, whose contract is checked, never inferred. */
public class NumberConvertibleRejectionTest {
  @Test
  public void missingReadHalfRejected() throws Exception {
    // Use case: A number-convertible member whose type offers neither a numeric factory nor a numeric constructor is a
    // compile error naming the member and the type.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_noreader", "@JSONField(asNumber) on member [code] requires type [demo.NoReader] to declare either a public static [of(long)] or [of(int)] returning that type, or a public constructor taking a single long or int");
  }

  @Test
  public void missingWriteHalfRejected() throws Exception {
    // Use case: A number-convertible member whose type has no accessor returning its number is a compile error naming
    // the member and the type.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_nowriter", "@JSONField(asNumber) on member [code] requires type [demo.NoWriter] to declare a public [longValue()] or [intValue()] returning the number it is written as");
  }

  @Test
  public void alreadySupportedTypeRejected() throws Exception {
    // Use case: The opt-in on a type the library already supports, directly or as a collection's element, is a
    // compile error naming the member and the type.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_supported", "@JSONField(asNumber) on member [count] has no effect on type [java.lang.Integer], which is already supported");
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_supported", "@JSONField(asNumber) on member [counts] has no effect on type [java.lang.Long], which is already supported");
  }

  @Test
  public void combinedWithAsStringRejected() throws Exception {
    // Use case: Asking for both a string and a number wire form is a compile error naming the member.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_withstring", "@JSONField member [code] sets both asString and asNumber; a member has one wire form");
  }

  @Test
  public void combinedWithIgnoreRejected() throws Exception {
    // Use case: The opt-in on an ignored member is a compile error, since it can have no effect.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_ignore", "@JSONField member [count] combines ignore with another attribute, which has no effect");
  }

  @Test
  public void unannotatedTypeStillRejected() throws Exception {
    // Use case: A member whose type meets the number-convertible contract but does not opt in stays an
    // unsupported-type error, so the contract is never inferred.
    StringConvertibleRejectionTest.assertFailsWith("badasnumber_nooptin", "@JSON member [code] has unsupported type [demo.Code]");
  }
}
