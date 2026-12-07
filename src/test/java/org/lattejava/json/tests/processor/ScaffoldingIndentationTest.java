/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import java.nio.file.Files;

import static org.testng.Assert.*;

public class ScaffoldingIndentationTest {
  @Test
  public void observerMethodsAndCaseArmsAreNotOverIndented() throws Exception {
    // Use case: The generated companion indents its observer methods as class members, with each switch and its case
    // arms nested one level deeper in turn.
    // Compile the fixture and read its generated companion source.
    var result = ProcessorHarness.compile("simple");
    assertTrue(result.success(), "fixture must compile: " + result.diagnostics());

    Path companion;
    try (var walk = Files.walk(result.outputDir())) {
      companion = walk.filter(p -> p.getFileName().toString().endsWith("JSON.java"))
                      .filter(p -> !p.getFileName().toString().equals("JSONProcessor.java"))
                      .findFirst()
                      .orElseThrow(() -> new AssertionError("no generated *JSON.java companion found"));
    }
    String src = Files.readString(companion, StandardCharsets.UTF_8);

    // Verify the indent of each observer method, switch and case arm.
    assertTrue(src.contains("\n  @Override public void string(String key, String value) {\n"),
        "string(...) observer must be at 2-space indent; companion was:\n" + src);
    assertTrue(src.contains("\n    switch (field) {\n"),
        "switch must be at 4-space indent; companion was:\n" + src);
    assertTrue(src.contains("\n  @Override public void nullValue(String key) {\n"),
        "non-first observer (nullValue) must be at 2-space indent; companion was:\n" + src);
    assertTrue(src.contains("\n      case "),
        "case arms must be at 6-space indent; companion was:\n" + src);
    assertTrue(src.contains("\n  @Override public ") && src.contains(" finish() {\n"),
        "finish() must be a 2-space member; companion was:\n" + src);

    // Verify no observer method sits one level too deep.
    assertFalse(src.contains("\n    @Override public void string(String key, String value) {\n"),
        "string(...) observer is over-indented (4 spaces); companion was:\n" + src);
  }

  @Test
  public void collectionPlanConstantsAreCorrectlyIndented() throws Exception {
    // Use case: Collection plans are generated as member-level constants, and no inner observer class is generated for
    // them.
    // Compile the fixture and read the generated companion source.
    var result = ProcessorHarness.compile("collections");
    assertTrue(result.success(), "collections fixture must compile: " + result.diagnostics());
    Path companion;
    try (var walk = Files.walk(result.outputDir())) {
      companion = walk.filter(p -> p.getFileName().toString().equals("MapsJSON.java"))
                      .findFirst().orElseThrow(() -> new AssertionError("no MapsJSON.java companion"));
    }
    String src = Files.readString(companion, StandardCharsets.UTF_8);

    // Verify the plan constants.
    assertTrue(src.contains("\n  private static final JSONPlan."),
        "plan constant must be a 2-space member; was:\n" + src);
    assertFalse(src.contains("\n    private static final JSONPlan."),
        "plan constant must not be over-indented; was:\n" + src);
    assertFalse(src.contains("private static final class "),
        "inner observer classes must no longer be generated; was:\n" + src);
  }
}
