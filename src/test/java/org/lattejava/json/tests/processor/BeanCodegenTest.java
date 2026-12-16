/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class BeanCodegenTest {
  static ProcessorHarness.Result beans;

  @BeforeClass
  public void compileOnce() throws Exception {
    beans = ProcessorHarness.compile("beans");
    assertTrue(beans.success(), beans.diagnostics().toString());
  }

  @Test
  public void beanRoundTripsViaSetters() throws Exception {
    // Use case: A bean is populated through its setters and written back through its getters; a computed getter with no
    // setter is written but its key is ignored on input.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.Account");
      Class<?> j = loader.loadClass("demo.internal.AccountJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"id":"a","balance":5,"feeBps":25}""");
      assertEquals(t.getMethod("getId").invoke(o), "a");
      assertEquals(t.getMethod("getBalance").invoke(o), 5);
      // The computed property is written even though no setter received it.
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"id":"a","balance":5,"feeBps":25}""");
    }
  }

  @Test
  public void beanListPropertyRoundTrips() throws Exception {
    // Use case: A list-typed bean property is read into a list and written back unchanged.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.Account");
      Class<?> j = loader.loadClass("demo.internal.AccountJSON");
      String json = """
          {"id":"a","balance":5,"aliases":["x","y"],"feeBps":25}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("getAliases").invoke(o), java.util.List.of("x", "y"));
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void publicFieldsRoundTrip() throws Exception {
    // Use case: A class with public fields and no accessors round-trips through the fields.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.PublicFields");
      Class<?> j = loader.loadClass("demo.internal.PublicFieldsJSON");
      String json = """
          {"name":"x","active":true}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void inheritedPropertiesBaseFirst() throws Exception {
    // Use case: Properties inherited from a base class are bound and are written ahead of the subclass's own.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.Employee");
      Class<?> j = loader.loadClass("demo.internal.EmployeeJSON");
      String json = """
          {"name":"a","id":7}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(t.getMethod("getName").invoke(o), "a");
      assertEquals(t.getMethod("getId").invoke(o), 7);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }

  @Test
  public void transientAndStaticSkipped_configOnAccessor_catchAll() throws Exception {
    // Use case: Static and transient fields are left out, a rename placed on a getter sets the wire key, and unknown
    // keys go through the bean's catch-all and are written back.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.Tagged");
      Class<?> j = loader.loadClass("demo.internal.TaggedJSON");
      Object o = j.getMethod("fromJSON", String.class).invoke(null, """
          {"tag":"L","x":1,"y":true}""");
      assertEquals(t.getMethod("getLabel").invoke(o), "L");
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), """
          {"tag":"L","x":1,"y":true}""");
    }
  }

  @Test
  public void beanNestedInRecord() throws Exception {
    // Use case: A bean used as a record component round-trips inside the record.
    try (var loader = (URLClassLoader) beans.loader()) {
      Class<?> t = loader.loadClass("demo.Box");
      Class<?> j = loader.loadClass("demo.internal.BoxJSON");
      String json = """
          {"label":"b","account":{"id":"a","balance":5,"feeBps":25}}""";
      Object o = j.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(j.getMethod("toJSON", t).invoke(null, o), json);
    }
  }
}
