/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class StringSpanCodegenTest {
  private static final String DOCUMENT = """
      {
        "type": "alert",
        "id": "{{id}}",
        "at": "{{at}}",
        "status": "{{status}}"
      }""";
  private static final String[][] TARGETS = {
      {"demo.internal.EventJSON", "id", "at", "status"},
      {"demo.internal.EventBeanJSON", "getId", "getAt", "getStatus"},
      {"demo.internal.EventClassJSON", "getId", "getAt", "getStatus"},
      {"demo.internal.EventBuiltJSON", "id", "at", "status"},
      {"demo.internal.SignalJSON", "id", "at", "status"}
  };
  private static ProcessorHarness.Result spans;

  @BeforeClass
  public void compileOnce() throws Exception {
    spans = ProcessorHarness.compile("spans");
    assertTrue(spans.success(), "fixture compile must succeed; " + spans.diagnostics());
  }

  private static String document(String id, String at, String status) {
    return DOCUMENT.replace("{{id}}", id).replace("{{at}}", at).replace("{{status}}", status);
  }

  private static Object parse(URLClassLoader loader, String companion, String json) throws Throwable {
    try {
      return loader.loadClass(companion).getMethod("fromJSON", String.class).invoke(null, json);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  @Test
  public void duplicateKeyPoliciesApplyToMembersReadFromBytes() throws Throwable {
    // Use case: A repeated key of a member read from bytes keeps its first value, keeps its last value or is
    // rejected, as the policy says.
    String json = """
        {
          "id": "00000000-0000-0000-0000-000000000001",
          "id": "00000000-0000-0000-0000-000000000002"
        }""";
    try (var loader = (URLClassLoader) spans.loader()) {
      Class<?> configClass = loader.loadClass("demo.spans.json.JSONParserConfig");
      Class<?> policyClass = loader.loadClass("demo.spans.json.DuplicateKeyPolicy");
      Method fromJSON = loader.loadClass("demo.internal.EventJSON").getMethod("fromJSON", String.class, configClass);
      Map<String, Object> results = new LinkedHashMap<>();
      for (Object policy : policyClass.getEnumConstants()) {
        // Build a config with this policy and parse the document with it.
        Object builder = configClass.getMethod("builder").invoke(null);
        builder.getClass().getMethod("duplicateKeyPolicy", policyClass).invoke(builder, policy);
        Object config = builder.getClass().getMethod("build").invoke(builder);
        try {
          Object event = fromJSON.invoke(null, json, config);
          results.put(policy.toString(), event.getClass().getMethod("id").invoke(event).toString());
        } catch (InvocationTargetException e) {
          results.put(policy.toString(), e.getCause().getClass().getSimpleName() + ": " + e.getCause().getMessage());
        }
      }

      assertEquals(results, Map.of(
          "KEEP_FIRST", "00000000-0000-0000-0000-000000000001",
          "KEEP_LAST", "00000000-0000-0000-0000-000000000002",
          "REJECT", "JSONProcessingException: Duplicate JSON key [id] at path [$.id] position [57]"));
    }
  }

  @DataProvider
  public Object[][] invalidValues() {
    Object[][] values = {
        {document("not-a-uuid", "2026-05-16T10:15:30Z", "ACTIVE"), "Value [not-a-uuid] is not a valid UUID"},
        {document("0000000g-0000-0000-0000-000000000001", "2026-05-16T10:15:30Z", "ACTIVE"),
            "Value [0000000g-0000-0000-0000-000000000001] is not a valid UUID"},
        {document("00000000-0000-0000-0000-000000000001", "2026-02-30T10:15:30Z", "ACTIVE"),
            "Value [2026-02-30T10:15:30Z] is not a valid Instant"},
        {document("00000000-0000-0000-0000-000000000001", "yesterday", "ACTIVE"),
            "Value [yesterday] is not a valid Instant"},
        {document("00000000-0000-0000-0000-000000000001", "2026-05-16T10:15:30Z", "active"),
            "Value [active] is not a constant of enum [Status]"},
        {document("00000000-0000-0000-0000-000000000001", "2026-05-16T10:15:30Z", ""),
            "Value [] is not a constant of enum [Status]"}
    };
    return rows(values);
  }

  @Test
  public void escapeAtAnyPositionOfTheValueIsDecoded() throws Throwable {
    // Use case: A value with one character written as an escape binds to the same member value, wherever in the
    // string the escape sits.
    String id = "123e4567-e89b-12d3-a456-426614174000";
    try (var loader = (URLClassLoader) spans.loader()) {
      for (int i = 0; i < id.length(); i++) {
        // Replace one character of the value with its escape.
        String escaped = id.substring(0, i) + String.format("\\u%04x", (int) id.charAt(i)) + id.substring(i + 1);
        Object parsed = parse(loader, "demo.internal.EventJSON", document(escaped, "2026-06-12T00:00:00Z", "ACTIVE"));
        assertEquals(parsed.getClass().getMethod("id").invoke(parsed), UUID.fromString(id), "position " + i);
      }
    }
  }

  @Test(dataProvider = "invalidValues")
  public void invalidValueIsRejectedWithTheValueInTheMessage(String[] target, String json, String message)
      throws Throwable {
    // Use case: A string that is not a UUID, an instant or an enum constant is rejected on every kind of target with
    // an error naming the value.
    try (var loader = (URLClassLoader) spans.loader()) {
      try {
        parse(loader, target[0], json);
        fail("Expected a failure for [" + json + "]");
      } catch (RuntimeException e) {
        assertEquals(e.getClass().getSimpleName(), "JSONProcessingException");
        assertTrue(e.getMessage().startsWith(message), e.getMessage());
      }
    }
  }

  @Test
  public void nullAndUnterminatedValuesTakeTheUsualPath() throws Throwable {
    // Use case: A null for a member read from bytes binds null, and a string that never ends is reported as such.
    try (var loader = (URLClassLoader) spans.loader()) {
      Object event = parse(loader, "demo.internal.EventJSON", """
          {
            "id": null,
            "at": null,
            "status": null
          }""");
      assertEquals(event.toString(), "Event[id=null, at=null, status=null]");

      try {
        parse(loader, "demo.internal.EventJSON", "{\"id\":\"00000000-0000-0000");
        fail("Expected a failure");
      } catch (RuntimeException e) {
        assertEquals(e.getClass().getSimpleName(), "JSONProcessingException");
        assertTrue(e.getMessage().startsWith("Unterminated string"), e.getMessage());
      }
    }
  }

  private static Object[][] rows(Object[][] values) {
    List<Object[]> rows = new ArrayList<>();
    for (String[] target : TARGETS) {
      for (Object[] value : values) {
        Object[] row = new Object[value.length + 1];
        row[0] = target;
        System.arraycopy(value, 0, row, 1, value.length);
        rows.add(row);
      }
    }
    return rows.toArray(Object[][]::new);
  }

  @DataProvider
  public Object[][] validValues() {
    Object[][] values = {
        // The usual forms, read straight from the bytes.
        {document("3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30Z", "ACTIVE"),
            "3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30Z", "ACTIVE"},
        {document("3F2504E0-4F89-11D3-9A0C-0305E82C3301", "2026-05-16T10:15:30.123456789Z", "CLOSED"),
            "3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30.123456789Z", "CLOSED"},
        {document("ffffffff-ffff-ffff-ffff-ffffffffffff", "0000-01-01T00:00:00Z", "ACTIVE"),
            "ffffffff-ffff-ffff-ffff-ffffffffffff", "0000-01-01T00:00:00Z", "ACTIVE"},
        // Forms only the JDK parsers read: a short UUID and an instant with an offset.
        {document("1-2-3-4-5", "2026-05-16T10:15:30+02:00", "ACTIVE"),
            "00000001-0002-0003-0004-000000000005", "2026-05-16T08:15:30Z", "ACTIVE"},
        // Escapes and characters outside ASCII, which the parser decodes into a string first.
        {document("3f2504e0\\u002d4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10\\u003a15:30Z", "CLO\\u0053ED"),
            "3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30Z", "CLOSED"},
        {document("3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30Z", "ÉTÉ"),
            "3f2504e0-4f89-11d3-9a0c-0305e82c3301", "2026-05-16T10:15:30Z", "ÉTÉ"}
    };
    return rows(values);
  }

  @Test(dataProvider = "validValues")
  public void valueBindsOnEveryTarget(String[] target, String json, String id, String at, String status)
      throws Throwable {
    // Use case: A UUID, an instant and an enum constant written as JSON strings bind to their members on every kind
    // of target, whichever way the parser reads the string.
    try (var loader = (URLClassLoader) spans.loader()) {
      Object parsed = parse(loader, target[0], json);
      assertEquals(parsed.getClass().getMethod(target[1]).invoke(parsed), UUID.fromString(id));
      assertEquals(parsed.getClass().getMethod(target[2]).invoke(parsed), Instant.parse(at));
      assertEquals(parsed.getClass().getMethod(target[3]).invoke(parsed).toString(), status);
    }
  }
}
