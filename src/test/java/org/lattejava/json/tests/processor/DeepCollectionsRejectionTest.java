/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class DeepCollectionsRejectionTest {
  @Test
  public void nestedObjectValueTypesRejected() throws Exception {
    // Use case: A dynamic value type anywhere below a member's own type is a compile error naming the member, for a
    // nested map value and for a list element alike.
    ClassRejectionTest.assertFailsWith("baddeep_objectvalue", "@JSON member [nestedDynamic] has an unsupported Map value type [java.lang.Object]");
    ClassRejectionTest.assertFailsWith("baddeep_objectvalue", "@JSON member [anyList] has an unsupported List element type [java.lang.Object]");
  }

  @Test
  public void nonStringFormKeyAtDepthRejected() throws Exception {
    // Use case: A nested map keyed by a type with no string form is a compile error naming the member and the key type.
    ClassRejectionTest.assertFailsWith("baddeep_key", "@JSON member [byNumber] has an unsupported Map key type [java.lang.Integer]");
  }

  @Test
  public void rawCollectionAtDepthRejected() throws Exception {
    // Use case: A nested collection declared without a type argument is a compile error naming the member.
    ClassRejectionTest.assertFailsWith("baddeep_raw", "@JSON member [rawList] uses a raw or wildcard List which is not supported");
  }

  @Test
  public void unannotatedRecordAtDepthRejected() throws Exception {
    // Use case: A nested collection whose leaf type lacks the type annotation is a compile error naming the member and
    // the type.
    ClassRejectionTest.assertFailsWith("baddeep_plain", "@JSON member [deep] references type [demo.Plain] which is not @JSON-annotated");
  }

  @Test
  public void wildcardElementAtDepthRejected() throws Exception {
    // Use case: A nested collection with an unbounded wildcard element is a compile error naming the member.
    ClassRejectionTest.assertFailsWith("baddeep_raw", "@JSON member [wildGrid] has an unsupported List element type [?]");
  }
}
