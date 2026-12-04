/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

/**
 * Compile-time rejection of every misuse of {@code @JSONField(omitEmpty)} and {@code @JSONField(singleValueAsArray)}.
 * Both attributes affect one direction only, so pairing either with the attribute that suppresses that direction is
 * a silent no-op worth failing on.
 *
 * @author Brian Pontarelli
 */
public class CollectionPolicyRejectionTest {

  private static ProcessorHarness.Result bad;

  @BeforeClass
  public void compileOnce() throws Exception {
    bad = ProcessorHarness.compile("collectionpolicyreject");
    assertFalse(bad.success(), "fixture must fail compilation");
  }

  private static void assertDiagnostic(String member, String... needles) {
    assertTrue(bad.diagnostics().stream().anyMatch(d ->
            d.contains("[" + member + "]") && Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + " for [" + member + "], got: " + bad.diagnostics());
  }

  @Test
  public void omitEmptyOnANonCollectionRejected() {
    assertDiagnostic("notACollection", "omitEmpty", "List, Set, or Map");
  }

  @Test
  public void omitEmptyWithWriteOnlyRejected() {
    // omitEmpty only affects serialization, which a writeOnly member never undergoes.
    assertDiagnostic("emptyOnWriteOnly", "omitEmpty", "writeOnly");
  }

  @Test
  public void singleValueAsArrayOnAMapRejected() {
    // A bare scalar can stand in for an array, but never for an object.
    assertDiagnostic("scalarIntoMap", "singleValueAsArray", "List or Set");
  }

  @Test
  public void singleValueAsArrayWithReadOnlyRejected() {
    // singleValueAsArray only affects deserialization, which a readOnly member never undergoes.
    assertDiagnostic("scalarOnReadOnly", "singleValueAsArray", "readOnly");
  }

  @Test
  public void singleValueAsArrayOnAnElementTypeWithNoScalarReadingRejected() {
    // The scalar arrives as a JSON string, so the element must be readable from one. Integer is not.
    assertDiagnostic("scalarIntoNumbers", "singleValueAsArray", "String, enum, UUID, or java.time");
  }

  @Test
  public void ignoreCombinedWithACollectionPolicyRejected() {
    // An ignored member is never written or read, so any policy on it is dead configuration.
    assertDiagnostic("ignoreWithPolicy", "ignore");
  }
}
