/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class PolyRejectionTest {
  private static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected a diagnostic containing " + Arrays.toString(needles)
            + ", got: " + r.diagnostics());
  }

  @Test
  public void nonSealedRejected() throws Exception {
    // Use case: A discriminated interface that is not sealed is a compile error naming the interface.
    assertFailsWith("badpoly_nonsealed", "@JSONTypeInfo type [demo.NonSealed] must be a sealed interface");
  }

  @Test
  public void subtypeMissingJSONRejected() throws Exception {
    // Use case: A permitted subtype without the type annotation is a compile error naming the subtype and the
    // hierarchy.
    assertFailsWith("badpoly_missingjson", "permitted subtype [demo.Impl] of @JSONTypeInfo type [demo.Base] must be annotated @JSON");
  }

  @Test
  public void duplicateDiscriminatorValueRejected() throws Exception {
    // Use case: Two subtypes that claim the same discriminator value are a compile error naming the value and both
    // subtypes.
    assertFailsWith("badpoly_dupvalue", "duplicate discriminator value [same] on subtypes [A] and [B] of @JSONTypeInfo type [demo.Base]");
  }

  @Test
  public void discriminatorCollisionRejected() throws Exception {
    // Use case: A subtype member whose JSON key equals the discriminator property is a compile error naming the
    // property, the member and the subtype.
    assertFailsWith("badpoly_collision", "discriminator property [kind] collides with the JSON key of member [kind] on subtype [C]");
  }

  @Test
  public void orphanSubtypeRejected() throws Exception {
    // Use case: A subtype annotation on a type that implements no discriminated interface is a compile error naming the
    // type.
    assertFailsWith("badpoly_orphan", "@JSONSubtype on [demo.Orphan] requires an implemented @JSONTypeInfo interface");
  }

  @Test
  public void interfaceWithoutTypeInfoRejected() throws Exception {
    // Use case: An annotated interface that declares no discriminator is a compile error naming the interface.
    assertFailsWith("badpoly_notypeinfo", "@JSON interface [demo.Bare] requires @JSONTypeInfo to declare its discriminator");
  }

  @Test
  public void interfaceSubtypeRejected() throws Exception {
    // Use case: A permitted subtype that is itself an interface is a compile error naming the subtype.
    assertFailsWith("badpoly_nonrecordsub", "permitted subtype [demo.Mid] of @JSONTypeInfo type [demo.Base] must be a record or class");
  }

  @Test
  public void renamedDiscriminatorCollisionRejected() throws Exception {
    // Use case: A subtype member renamed onto the discriminator property is a compile error naming the property, the
    // member and the subtype.
    assertFailsWith("badpoly_rename_collision", "discriminator property [kind] collides with the JSON key of member [label] on subtype [Sub]");
  }

  @Test
  public void constructorParamDiscriminatorCollisionRejected() throws Exception {
    // Use case: A constructor-class subtype whose parameter key equals the discriminator property is a compile error
    // naming the property, the member and the subtype.
    assertFailsWith("badpolysub_ctorcollision", "discriminator property [kind] collides with the JSON key of member [kind] on subtype [BadCtor]");
  }

  @Test
  public void beanPropertyDiscriminatorCollisionRejected() throws Exception {
    // Use case: A bean subtype whose property key equals the discriminator property is a compile error naming the
    // property, the member and the subtype.
    assertFailsWith("badpolysub_beancollision", "discriminator property [kind] collides with the JSON key of member [kind] on subtype [BadBean]");
  }
}
