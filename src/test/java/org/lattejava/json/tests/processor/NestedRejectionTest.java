/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class NestedRejectionTest {
  @Test
  public void directNonJSONRecordRejected() throws Exception {
    // Use case: A member whose type lacks the type annotation is a compile error naming the member and the type.
    ClassRejectionTest.assertFailsWith("badnested", "@JSON member [p] references type [demo.Plain] which is not @JSON-annotated");
  }

  @Test
  public void listOfNonJSONRecordRejected() throws Exception {
    // Use case: A list whose element type lacks the type annotation is a compile error naming the member and the type.
    ClassRejectionTest.assertFailsWith("badnested", "@JSON member [ps] references type [demo.Plain] which is not @JSON-annotated");
  }

  @Test
  public void mapValueNonJSONRecordRejected() throws Exception {
    // Use case: A map whose value type lacks the type annotation is a compile error naming the member and the type.
    ClassRejectionTest.assertFailsWith("badnested", "@JSON member [m] references type [demo.Plain] which is not @JSON-annotated");
  }
}
