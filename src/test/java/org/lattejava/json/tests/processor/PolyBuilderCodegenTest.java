/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class PolyBuilderCodegenTest {
  static ProcessorHarness.Result polybuilder;

  @Test
  public void builderSubtypeNestedInARecordRoundTrips() throws Exception {
    // Use case: A member typed as the sealed interface is read into the builder-backed subtype its discriminator names
    // and written back unchanged.
    try (var loader = (URLClassLoader) polybuilder.loader()) {
      Class<?> audit = loader.loadClass("demo.Audit");
      Class<?> auditJSON = loader.loadClass("demo.internal.AuditJSON");
      String json = """
          {"id":"e1","event":{"kind":"login","attempts":2,"user":"sam"}}""";

      // Parse the document.
      Object o = auditJSON.getMethod("fromJSON", String.class).invoke(null, json);
      Object event = audit.getMethod("event").invoke(o);
      assertEquals(event.getClass().getName(), "demo.Login");
      assertEquals(event.getClass().getMethod("user").invoke(event), "sam");

      // Write it back.
      assertEquals(auditJSON.getMethod("toJSON", audit).invoke(null, o), json);
    }
  }

  @Test
  public void builderSubtypeRoundTrips() throws Exception {
    // Use case: A sealed subtype with a builder factory is read through its builder, with the discriminator not passed
    // to it, and written back with the discriminator first.
    try (var loader = (URLClassLoader) polybuilder.loader()) {
      Class<?> event = loader.loadClass("demo.Event");
      Class<?> eventJSON = loader.loadClass("demo.internal.EventJSON");
      Class<?> login = loader.loadClass("demo.Login");
      String json = """
          {"kind":"login","attempts":2,"user":"sam"}""";

      // Parse the document.
      Object o = eventJSON.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(login.getMethod("attempts").invoke(o), 2);
      assertEquals(login.getMethod("user").invoke(o), "sam");

      // Write it back.
      assertEquals(eventJSON.getMethod("toJSON", event).invoke(null, o), json);
    }
  }

  @BeforeClass
  public void compileOnce() throws Exception {
    polybuilder = ProcessorHarness.compile("polybuilder");
    assertTrue(polybuilder.success(), polybuilder.diagnostics().toString());
  }

  @Test
  public void recordSubtypeBesideABuilderSubtypeRoundTrips() throws Exception {
    // Use case: A record subtype in the same hierarchy as a builder-backed one still reads and writes as itself.
    try (var loader = (URLClassLoader) polybuilder.loader()) {
      Class<?> event = loader.loadClass("demo.Event");
      Class<?> eventJSON = loader.loadClass("demo.internal.EventJSON");
      String json = """
          {"kind":"logout","user":"sam"}""";
      Object o = eventJSON.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(o.toString(), "Logout[user=sam]");
      assertEquals(eventJSON.getMethod("toJSON", event).invoke(null, o), json);
    }
  }
}
