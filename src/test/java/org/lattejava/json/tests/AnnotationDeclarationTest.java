/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class AnnotationDeclarationTest {
  @Test
  public void jsonAnnotationHasExpectedAttributes() throws Exception {
    // Use case: The type annotation defaults to identity naming, omitted nulls and lenient unknown keys.
    var ann = JSON.class;
    assertEquals(ann.getDeclaredMethod("naming").getDefaultValue(), NamingStrategy.IDENTITY);
    assertEquals(ann.getDeclaredMethod("omitNulls").getDefaultValue(), Boolean.TRUE);
    assertEquals(ann.getDeclaredMethod("strict").getDefaultValue(), Boolean.FALSE);
  }

  @Test
  public void jsonFieldAnnotationHasExpectedAttributes() throws Exception {
    // Use case: Every member attribute defaults to off, so a bare annotation changes nothing.
    var ann = JSONField.class;
    assertEquals(ann.getDeclaredMethod("asString").getDefaultValue(), Boolean.FALSE);
    assertEquals(ann.getDeclaredMethod("format").getDefaultValue(), "");
    assertEquals(ann.getDeclaredMethod("ignore").getDefaultValue(), Boolean.FALSE);
    assertEquals(ann.getDeclaredMethod("name").getDefaultValue(), "");
    assertEquals(ann.getDeclaredMethod("instant").getDefaultValue(), InstantFormat.ISO);
    assertEquals(ann.getDeclaredMethod("readOnly").getDefaultValue(), Boolean.FALSE);
    assertEquals(ann.getDeclaredMethod("writeOnly").getDefaultValue(), Boolean.FALSE);
  }

  @Test
  public void jsonTypeInfoRequiresProperty() throws Exception {
    // Use case: The discriminator property has no default, so a hierarchy must name it.
    var method = JSONTypeInfo.class.getDeclaredMethod("property");
    assertNull(method.getDefaultValue(), "property() must be required (no default)");
  }

  @Test
  public void jsonSubtypeValueDefaultsToEmpty() throws Exception {
    // Use case: A subtype that names no discriminator value gets the empty default.
    assertEquals(JSONSubtype.class.getDeclaredMethod("value").getDefaultValue(), "");
  }

  @Test
  public void jsonConstructorHasNoAttributes() {
    // Use case: The constructor marker declares no attributes.
    assertEquals(JSONConstructor.class.getDeclaredMethods().length, 0);
  }

  @Test
  public void jsonCatchAllHasNoAttributes() {
    // Use case: The catch-all marker declares no attributes.
    assertEquals(JSONCatchAll.class.getDeclaredMethods().length, 0);
  }

  @Test
  public void jsonFieldTargetsMethod() {
    // Use case: The member annotation may be placed on a method.
    var target = JSONField.class.getAnnotation(Target.class);
    assertTrue(Arrays.asList(target.value()).contains(ElementType.METHOD), "@JSONField must target METHOD");
  }

  @Test
  public void jsonCatchAllTargetsMethod() {
    // Use case: The catch-all marker may be placed on a method.
    var target = JSONCatchAll.class.getAnnotation(Target.class);
    assertTrue(Arrays.asList(target.value()).contains(ElementType.METHOD), "@JSONCatchAll must target METHOD");
  }

  @Test
  public void jsonFieldTargetsParameter() {
    // Use case: The member annotation may be placed on a parameter.
    var target = JSONField.class.getAnnotation(Target.class);
    assertTrue(Arrays.asList(target.value()).contains(ElementType.PARAMETER),
        "@JSONField must target PARAMETER");
  }

  @Test
  public void jsonCatchAllTargetsParameter() {
    // Use case: The catch-all marker may be placed on a parameter.
    var target = JSONCatchAll.class.getAnnotation(Target.class);
    assertTrue(Arrays.asList(target.value()).contains(ElementType.PARAMETER),
        "@JSONCatchAll must target PARAMETER");
  }

  @Test
  public void jsonRawHasNoAttributes() {
    // Use case: The raw marker declares no attributes.
    assertEquals(JSONRaw.class.getDeclaredMethods().length, 0);
  }

  @Test
  public void jsonRawTargetsMembersAndParameters() {
    // Use case: The raw marker may be placed on fields, methods, parameters and record components, and nowhere else.
    var target = JSONRaw.class.getAnnotation(Target.class);
    assertNotNull(target, "@JSONRaw must declare @Target");
    assertEquals(Set.of(target.value()),
        Set.of(ElementType.FIELD, ElementType.METHOD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT));
  }

  @Test
  public void jsonRawIsSourceRetained() {
    // Use case: The raw marker is kept in source only, since the processor reads it at compile time.
    assertEquals(JSONRaw.class.getAnnotation(Retention.class).value(), RetentionPolicy.SOURCE);
  }
}
