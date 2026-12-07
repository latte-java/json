/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import java.nio.file.Files;

import static org.testng.Assert.*;

/**
 * A consuming module can {@code exports} the generated {@code <module>.json} package even though it exists only
 * because annotation processing created it in the same compilation. This is what lets a consumer name
 * {@code JSONParserConfig} / {@code DuplicateKeyPolicy} in its own public API instead of re-declaring a parallel
 * copy of them.
 *
 * @author Brian Pontarelli
 */
public class ExportedGeneratedPackageTest {

  private static ProcessorHarness.Result exportgen;

  @BeforeClass
  public void compileOnce() throws Exception {
    // The fixture's module-info exports demo.exportgen.json, so a successful compile is itself the assertion that
    // exporting an annotation-processor-generated package works.
    exportgen = ProcessorHarness.compile("exportgen");
    assertTrue(exportgen.success(), "compile must succeed; " + exportgen.diagnostics());
  }

  @Test
  public void exportedPackageHoldsTheConfigTypes() {
    // Use case: A module that exports the generated public package compiles, and that package holds every public
    // helper.
    for (String helper : org.lattejava.json.JSONProcessor.PUBLIC_HELPERS) {
      Path cls = exportgen.outputDir().resolve("demo/exportgen/json/" + helper + ".class");
      assertTrue(Files.exists(cls), "expected [" + helper + "] in the exported package at [" + cls + "]");
    }
  }
}
