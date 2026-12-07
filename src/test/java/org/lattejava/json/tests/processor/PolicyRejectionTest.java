/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests.processor;

import module java.base;
import module org.testng;

import static org.testng.Assert.*;

public class PolicyRejectionTest {
  static void assertFailsWith(String fixture, String... needles) throws Exception {
    var r = ProcessorHarness.compile(fixture);
    assertFalse(r.success(), fixture + " must fail compilation");
    assertTrue(r.diagnostics().stream().anyMatch(d ->
            Arrays.stream(needles).allMatch(d::contains)),
        "expected " + Arrays.toString(needles) + ", got: " + r.diagnostics());
  }

  @Test
  public void readOnlyWriteOnlyConflictRejected() throws Exception {
    // Use case: A member marked both read-only and write-only is a compile error naming the member.
    assertFailsWith("badpolicy_rwconflict", "@JSONField member [x] is both readOnly and writeOnly (equivalent to ignore)");
  }

  @Test
  public void ignorePlusOtherRejected() throws Exception {
    // Use case: An ignored member that sets another attribute is a compile error naming the member.
    assertFailsWith("badpolicy_ignoreplus", "@JSONField member [value] combines ignore with another attribute, which has no effect");
  }

  @Test
  public void formatOnNonTimeRejected() throws Exception {
    // Use case: A format pattern on a member that is not a date or time type is a compile error naming the member and
    // its type.
    assertFailsWith("badpolicy_formattype", "@JSONField(format) on member [notATime] requires a LocalDate, LocalDateTime, OffsetDateTime, ZonedDateTime, or Instant type, not [java.lang.String]");
  }

  @Test
  public void instantOnNonInstantRejected() throws Exception {
    // Use case: An instant format on a member that is not an instant is a compile error naming the member and its type.
    assertFailsWith("badpolicy_instanttype", "@JSONField(instant) on member [notAnInstant] requires an Instant type, not [java.lang.String]");
  }

  @Test
  public void instantPlusFormatRejected() throws Exception {
    // Use case: A member that sets both an instant format and a format pattern is a compile error naming the member.
    assertFailsWith("badpolicy_instantformat", "@JSONField member [both] sets both instant and format (integer vs string)");
  }

  @Test
  public void invalidFormatPatternRejected() throws Exception {
    // Use case: A format pattern the date-time formatter cannot compile is a compile error naming the pattern and the
    // member.
    assertFailsWith("badpolicy_badpattern", "@JSONField(format) pattern [MM/dd/uuuu'] on member [d] is not a valid DateTimeFormatter pattern");
  }

  @Test
  public void formatPatternWithQuoteRejected() throws Exception {
    // Use case: A format pattern holding a character that would break the generated string literal is a compile error
    // naming the pattern and the member.
    assertFailsWith("badpolicy_badpatternchar", "@JSONField(format) pattern [yyyy\"MM] on member [d] contains a quote or backslash");
  }
}
