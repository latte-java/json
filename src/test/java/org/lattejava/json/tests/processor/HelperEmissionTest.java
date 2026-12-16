/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import java.nio.file.Files;

import static org.testng.Assert.*;

public class HelperEmissionTest {
  @Test
  public void helpersEmittedIntoModuleInternalAndCompile() throws Exception {
    // Use case: Every internal helper is emitted into the module's internal package and compiles.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(),
        "fixture compile (with helper emission) must succeed; diagnostics: " + result.diagnostics());

    // demo.simple module → internal helpers land in package demo.simple.internal
    for (String helper : org.lattejava.json.JSONProcessor.INTERNAL_HELPERS) {
      Path cls = result.outputDir().resolve("demo/simple/internal/" + helper + ".class");
      assertTrue(Files.exists(cls),
          "expected emitted+compiled internal helper [" + cls + "]");
    }
  }

  @Test
  public void publicHelpersEmittedIntoModuleJSONPackage() throws Exception {
    // Use case: Every public helper is emitted into the module's public package and not into the internal one.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(),
        "fixture compile (with helper emission) must succeed; diagnostics: " + result.diagnostics());

    // demo.simple module → public helpers land in package demo.simple.json, NOT demo.simple.internal
    for (String helper : org.lattejava.json.JSONProcessor.PUBLIC_HELPERS) {
      Path cls = result.outputDir().resolve("demo/simple/json/" + helper + ".class");
      assertTrue(Files.exists(cls), "expected emitted+compiled public helper [" + cls + "]");
      Path internalCls = result.outputDir().resolve("demo/simple/internal/" + helper + ".class");
      assertFalse(Files.exists(internalCls),
          "public helper must not also be emitted into internal [" + internalCls + "]");
    }
  }

  @Test
  public void internalHelpersImportThePublicPackage() throws Exception {
    // Use case: Every internal helper is emitted with a wildcard import of the public package, so one that names the
    // config types compiles.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), result.diagnostics().toString());
    for (String helper : org.lattejava.json.JSONProcessor.INTERNAL_HELPERS) {
      String text = Files.readString(result.outputDir().resolve("demo/simple/internal/" + helper + ".java"),
          StandardCharsets.UTF_8);
      assertTrue(text.contains("import demo.simple.json.*;"), "[" + helper + "] is missing the public package import");
    }
  }

  @Test
  public void emittedHelperHasRewrittenPackage() throws Exception {
    // Use case: An emitted helper declares the consuming module's package in place of the library's.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), result.diagnostics().toString());
    Path src = result.outputDir().resolve("demo/simple/internal/JSONParser.java");
    assertTrue(Files.exists(src), "expected emitted JSONParser.java source");
    String text = Files.readString(src, StandardCharsets.UTF_8);
    assertTrue(text.contains("package demo.simple.internal;"),
        "emitted helper must have rewritten package; head was:\n"
        + text.substring(0, Math.min(200, text.length())));
    assertFalse(text.contains("package org.lattejava.json;"),
        "original package line must be gone");
  }

  @Test
  public void helpersEmittedOnlyOnce() throws Exception {
    // Use case: A module with several annotated types gets one copy of each helper, so compilation does not fail on a
    // duplicate.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(),
        "duplicate helper emission would surface as a Filer error; diagnostics: "
        + result.diagnostics());
  }
}
