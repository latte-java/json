/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module org.testng;

public class BuilderRejectionTest {
  @Test
  public void annotatedMethodThatIsNotFluentRejected() throws Exception {
    // Use case: a void catch-all setter must not be dropped silently, which would lose every unknown key.
    ClassRejectionTest.assertFailsWith("badbuilder_catchall", "builder method [extras]", "is not a public single-argument method returning the builder");
  }

  @Test
  public void memberWithNoReaderRejected() throws Exception {
    ClassRejectionTest.assertFailsWith("badbuilder_noreader", "no usable reader for builder method [secret]");
  }

  @Test
  public void missingBuildRejected() throws Exception {
    ClassRejectionTest.assertFailsWith("badbuilder_nobuild", "must declare a public no-argument build()", "NoBuild");
  }

  @Test
  public void nonPublicFactoryRejected() throws Exception {
    ClassRejectionTest.assertFailsWith("badbuilder_private", "@JSONBuilder", "public static no-argument");
  }
}
