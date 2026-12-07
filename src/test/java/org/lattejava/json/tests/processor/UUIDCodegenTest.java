/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class UUIDCodegenTest {
  static ProcessorHarness.Result extras;

  @BeforeClass
  public void compileOnce() throws Exception {
    extras = ProcessorHarness.compile("extras");
    assertTrue(extras.success(), extras.diagnostics().toString());
  }

  @Test
  public void roundTripsUUID() throws Exception {
    // Use case: A UUID member binds from its canonical string and is written back unchanged.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> ids  = loader.loadClass("demo.Ids");
      Class<?> idsJson = loader.loadClass("demo.internal.IdsJSON");
      String json = """
          {"id":"12345678-1234-1234-1234-123456789abc","color":"RED"}""";
      Object obj = idsJson.getMethod("fromJSON", String.class).invoke(null, json);
      assertEquals(ids.getMethod("id").invoke(obj).toString(),
          "12345678-1234-1234-1234-123456789abc");
      assertEquals(idsJson.getMethod("toJSON", ids).invoke(null, obj), json);
    }
  }

  @Test
  public void malformedUUIDThrowsJSONProcessingException() throws Exception {
    // Use case: A string that is not a UUID is rejected for a UUID member with an error naming the value.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> idsJson = loader.loadClass("demo.internal.IdsJSON");
      var e = expectThrows(InvocationTargetException.class,
          () -> idsJson.getMethod("fromJSON", String.class).invoke(null, """
              {"id":"not-a-uuid","color":"RED"}"""));
      assertEquals(e.getCause().getClass().getSimpleName(), "JSONProcessingException", e.getCause().toString());
      assertEquals(e.getCause().getMessage(), "Value [not-a-uuid] is not a valid UUID");
    }
  }

  @Test
  public void nullUUIDOmittedByDefault() throws Exception {
    // Use case: A null UUID member is left out of the output.
    try (var loader = (URLClassLoader) extras.loader()) {
      Class<?> ids  = loader.loadClass("demo.Ids");
      Class<?> idsJson = loader.loadClass("demo.internal.IdsJSON");
      Object obj = ids.getConstructor(java.util.UUID.class, loader.loadClass("demo.Color"))
          .newInstance(null, Enum.valueOf((Class) loader.loadClass("demo.Color"), "BLUE"));
      String json = (String) idsJson.getMethod("toJSON", ids).invoke(null, obj);
      assertEquals(json, """
          {"color":"BLUE"}""",
          "null UUID must be omitted, not serialized as the string \"null\"");
    }
  }
}
