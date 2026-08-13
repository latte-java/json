/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import java.nio.file.Files;

import static org.testng.Assert.*;

/** A consuming module can {@code exports} the generated {@code <module>.json} package even though it exists only
 * because annotation processing created it in the same compilation. This is what lets a consumer name
 * {@code JSONParserConfig} / {@code DuplicateKeyPolicy} in its own public API instead of re-declaring a parallel
 * copy of them. */
public class ExportedGeneratedPackageTest {

  @Test
  public void moduleCanExportTheGeneratedJSONPackage() throws Exception {
    ProcessorHarness.Result result = ProcessorHarness.compile("exportgen");
    assertTrue(result.success(), "compile must succeed; " + result.diagnostics());
  }

  @Test
  public void exportedPackageHoldsTheConfigTypes() throws Exception {
    ProcessorHarness.Result result = ProcessorHarness.compile("exportgen");
    assertTrue(result.success(), result.diagnostics().toString());
    for (String helper : org.lattejava.json.JSONProcessor.PUBLIC_HELPERS) {
      Path cls = result.outputDir().resolve("demo/exportgen/json/" + helper + ".class");
      assertTrue(Files.exists(cls), "expected [" + helper + "] in the exported package at [" + cls + "]");
    }
  }
}
