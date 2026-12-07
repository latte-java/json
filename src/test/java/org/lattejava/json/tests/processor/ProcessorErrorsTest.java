/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class ProcessorErrorsTest {
  @Test
  public void unsupportedComponentTypeIsRejected() throws Exception {
    // Use case: A record component of a type outside the supported list is a compile error naming the member and the
    // type.
    ClassRejectionTest.assertFailsWith("badtype", "@JSON member [tags] has unsupported type [java.io.File]");
  }

  @Test
  public void missingModuleIsRejected() throws Exception {
    // Use case: An annotated type outside a named module fails compilation.
    var result = ProcessorHarness.compile("nomodule");
    assertFalse(result.success(), "compilation must fail for a @JSON type in an unnamed module");
    assertTrue(result.diagnostics().stream()
            .anyMatch(d -> d.contains("named module")),
        "expected a named-module error, got: " + result.diagnostics());
  }
}
