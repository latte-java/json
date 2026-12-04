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
  public void internalHelperImportsPublicHelperItReferences() throws Exception {
    // JSONParser lives in .internal but names JSONParserConfig/DuplicateKeyPolicy from .json, so the emitter
    // must inject the cross-package imports or the emitted source will not compile.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), result.diagnostics().toString());
    String text = Files.readString(result.outputDir().resolve("demo/simple/internal/JSONParser.java"),
        StandardCharsets.UTF_8);
    assertTrue(text.contains("import demo.simple.json.JSONParserConfig;"),
        "expected injected import for JSONParserConfig");
    assertTrue(text.contains("import demo.simple.json.DuplicateKeyPolicy;"),
        "expected injected import for DuplicateKeyPolicy");
  }

  /** Every internal helper, and the public helpers whose imports it is expected to carry. */
  @DataProvider
  public Object[][] crossPackageReferences() {
    // JSONParser is the only internal helper that names the config vocabulary; the rest must come out with no
    // cross-package import at all. Spelled out per helper rather than derived, so an emitter that starts injecting
    // imports more broadly fails here instead of matching a rule the test re-implements.
    List<String> configVocabulary = List.of("DuplicateKeyPolicy", "JSONParserConfig");
    return org.lattejava.json.JSONProcessor.INTERNAL_HELPERS.stream()
        .map(helper -> new Object[]{helper, helper.equals("JSONParser") ? configVocabulary : List.of()})
        .toArray(Object[][]::new);
  }

  @Test(dataProvider = "crossPackageReferences")
  public void publicImportsInjectedOnlyWhereReferenced(String helper, List<String> expected) throws Exception {
    // An import for a type the source never names is an unused import in every consumer's build; a missing one is a
    // compile error. Both directions are asserted for every helper.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), result.diagnostics().toString());
    String text = Files.readString(result.outputDir().resolve("demo/simple/internal/" + helper + ".java"),
        StandardCharsets.UTF_8);
    for (String publicHelper : org.lattejava.json.JSONProcessor.PUBLIC_HELPERS) {
      String statement = "import demo.simple.json." + publicHelper + ";";
      assertEquals(text.contains(statement), expected.contains(publicHelper),
          "[" + helper + "] import of [" + publicHelper + "]");
    }
  }

  @Test
  public void injectedImportsFollowPublicHelperDeclarationOrder() throws Exception {
    // The emitter iterates a map to build the import block; an unordered one would make generated sources differ
    // byte-for-byte between compilations of identical input.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), result.diagnostics().toString());
    String text = Files.readString(result.outputDir().resolve("demo/simple/internal/JSONParser.java"),
        StandardCharsets.UTF_8);
    int previous = -1;
    for (String publicHelper : org.lattejava.json.JSONProcessor.PUBLIC_HELPERS) {
      int at = text.indexOf("import demo.simple.json." + publicHelper + ";");
      assertTrue(at > previous, "[" + publicHelper + "] import is out of declaration order");
      previous = at;
    }
  }

  @Test
  public void emittedHelperHasRewrittenPackage() throws Exception {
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
    // simple fixture has two @JSON records; helpers must be emitted exactly once (no Filer dup error)
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(),
        "duplicate helper emission would surface as a Filer error; diagnostics: "
        + result.diagnostics());
  }
}
