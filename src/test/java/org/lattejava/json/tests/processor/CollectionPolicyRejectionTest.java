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
    // Use case: Omit-empty on a member that is not a collection is a compile error naming the member.
    assertDiagnostic("notACollection", "omitEmpty", "List, Set, or Map");
  }

  @Test
  public void omitEmptyWithWriteOnlyRejected() {
    // Use case: Omit-empty on a write-only member is a compile error, since the member is never serialized.
    assertDiagnostic("emptyOnWriteOnly", "omitEmpty", "writeOnly");
  }

  @Test
  public void singleValueAsArrayOnAMapRejected() {
    // Use case: Single-value-as-array on a map member is a compile error, since a scalar cannot stand in for an object.
    assertDiagnostic("scalarIntoMap", "singleValueAsArray", "List or Set");
  }

  @Test
  public void singleValueAsArrayWithReadOnlyRejected() {
    // Use case: Single-value-as-array on a read-only member is a compile error, since the member is never deserialized.
    assertDiagnostic("scalarOnReadOnly", "singleValueAsArray", "readOnly");
  }

  @Test
  public void singleValueAsArrayOnAnElementTypeWithNoScalarReadingRejected() {
    // Use case: Single-value-as-array on a collection whose elements cannot be read from a JSON string is a compile
    // error.
    assertDiagnostic("scalarIntoNumbers", "singleValueAsArray", "String, enum, UUID, or java.time");
  }

  @Test
  public void ignoreCombinedWithACollectionPolicyRejected() {
    // Use case: Omit-empty on an ignored member is a compile error, since the member is never written.
    assertDiagnostic("ignoreWithPolicy", "combines ignore with another attribute");
  }

  @Test
  public void ignoreCombinedWithSingleValueAsArrayRejected() {
    // Use case: Single-value-as-array on an ignored member is a compile error, since the member is never read.
    assertDiagnostic("ignoreWithScalar", "combines ignore with another attribute");
  }
}
