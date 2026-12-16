/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class CollectionRejectionTest {
  @Test
  public void nonStringFormMapKeyRejected() throws Exception {
    // Use case: A map keyed by a type with no string form is a compile error naming the member and the key type.
    ClassRejectionTest.assertFailsWith("badcollections", "@JSON member [m] has an unsupported Map key type [java.lang.Integer]");
  }

  @Test
  public void rawCollectionRejected() throws Exception {
    // Use case: A collection member declared without a type argument is a compile error naming the member.
    ClassRejectionTest.assertFailsWith("badcollections", "@JSON member [raw] uses a raw or wildcard List which is not supported");
  }

  @Test
  public void wildcardCollectionRejected() throws Exception {
    // Use case: A collection member with an unbounded wildcard element is a compile error naming the member.
    ClassRejectionTest.assertFailsWith("badcollections", "@JSON member [anySet] has an unsupported Set element type [?]");
  }
}
