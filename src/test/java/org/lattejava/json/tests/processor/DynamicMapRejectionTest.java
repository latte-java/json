/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class DynamicMapRejectionTest {
  @Test
  public void nonStringKeyWithObjectValueRejected() throws Exception {
    // Use case: A dynamic map keyed by a type with no string form is a compile error naming the member and the key
    // type.
    ClassRejectionTest.assertFailsWith("baddynamicmap", "@JSON member [m] has an unsupported Map key type [java.lang.Integer]");
  }
}
