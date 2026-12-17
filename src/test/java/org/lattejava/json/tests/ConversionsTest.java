/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class ConversionsTest {
  enum Color { RED, GREEN, BLUE }

  @Test
  public void toEnumValid() {
    // Use case: A string naming a constant converts to that constant.
    assertEquals(Conversions.toEnum(Color.class, "GREEN"), Color.GREEN);
  }

  @Test
  public void toEnumInvalid() {
    // Use case: A string naming no constant is rejected with an error naming the value and the enum.
    var e = expectThrows(JSONProcessingException.class, () -> Conversions.toEnum(Color.class, "PURPLE"));
    assertEquals(e.getMessage(), "Value [PURPLE] is not a constant of enum [Color]");
  }

  @Test
  public void toUUIDValid() {
    // Use case: A canonical UUID string converts to the matching UUID.
    var u = UUID.fromString("00000000-0000-0000-0000-000000000001");
    assertEquals(Conversions.toUUID("00000000-0000-0000-0000-000000000001"), u);
  }

  @Test
  public void toUUIDInvalid() {
    // Use case: A string that is not a UUID is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Conversions.toUUID("not-a-uuid"));
    assertEquals(e.getMessage(), "Value [not-a-uuid] is not a valid UUID");
  }

  @Test
  public void timeParsersValid() {
    // Use case: Each java.time parser accepts the ISO form of its type and returns the matching value.
    assertEquals(Conversions.toInstant("2026-05-16T10:15:30Z"),
        Instant.parse("2026-05-16T10:15:30Z"));
    assertEquals(Conversions.toLocalDate("2026-05-16"), LocalDate.parse("2026-05-16"));
    assertEquals(Conversions.toLocalDateTime("2026-05-16T10:15:30"),
        LocalDateTime.parse("2026-05-16T10:15:30"));
    assertEquals(Conversions.toOffsetDateTime("2026-05-16T10:15:30+01:00"),
        OffsetDateTime.parse("2026-05-16T10:15:30+01:00"));
    assertEquals(Conversions.toZonedDateTime("2026-05-16T10:15:30+01:00[Europe/Paris]"),
        ZonedDateTime.parse("2026-05-16T10:15:30+01:00[Europe/Paris]"));
    assertEquals(Conversions.toDuration("PT1H30M"), Duration.parse("PT1H30M"));
    assertEquals(Conversions.toPeriod("P1Y2M3D"), Period.parse("P1Y2M3D"));
  }

  @Test(dataProvider = "timeParsers")
  public void timeParserInvalidWraps(String type, Function<String, Object> parser) {
    // Use case: Each java.time parser wraps a malformed value in the library's exception, naming the value and the
    // type and keeping the original failure as the cause.
    var e = expectThrows(JSONProcessingException.class, () -> parser.apply("nope"));
    assertEquals(e.getMessage(), "Value [nope] is not a valid " + type);
    assertTrue(e.getCause() instanceof DateTimeException, String.valueOf(e.getCause()));
  }

  /** The type name a parser reports, and the parser. */
  @DataProvider
  public Object[][] timeParsers() {
    return new Object[][]{
        {"Duration", (Function<String, Object>) Conversions::toDuration},
        {"Instant", (Function<String, Object>) Conversions::toInstant},
        {"LocalDate", (Function<String, Object>) Conversions::toLocalDate},
        {"LocalDateTime", (Function<String, Object>) Conversions::toLocalDateTime},
        {"OffsetDateTime", (Function<String, Object>) Conversions::toOffsetDateTime},
        {"Period", (Function<String, Object>) Conversions::toPeriod},
        {"ZonedDateTime", (Function<String, Object>) Conversions::toZonedDateTime}
    };
  }

  @Test
  public void rawStringDecodesASCIISlice() {
    // Use case: An ASCII slice of a larger buffer decodes to exactly the bytes inside the slice.
    byte[] src = """
        xx{"a":1}yy""".getBytes(StandardCharsets.UTF_8);
    assertEquals(Conversions.rawString(src, 2, 9), """
        {"a":1}""");
  }

  @Test
  public void rawStringDecodesMultiByteSlice() {
    // Use case: A slice holding multi-byte characters decodes as UTF-8.
    String json = """
        {"k":"é€漢"}""";
    byte[] src = json.getBytes(StandardCharsets.UTF_8);
    assertEquals(Conversions.rawString(src, 0, src.length), json);
  }

  @Test
  public void rawStringOfEmptySliceIsEmpty() {
    // Use case: A zero-length slice decodes to the empty string.
    assertEquals(Conversions.rawString("{}".getBytes(StandardCharsets.UTF_8), 1, 1), "");
  }

  @Test
  public void fromStringReturnsTheFactoryResult() {
    // Use case: A string-convertible value is built by handing the string to the type's factory.
    assertEquals(Conversions.fromString(StringBuilder::new, "StringBuilder", "abc").toString(), "abc");
  }

  @Test
  public void fromStringWrapsAFactoryFailure() {
    // Use case: A factory that throws is wrapped in the library's exception, naming the value and the type and keeping
    // the original failure as the cause.
    var e = expectThrows(JSONProcessingException.class,
        () -> Conversions.fromString(Integer::valueOf, "Integer", "abc"));
    assertEquals(e.getMessage(), "Value [abc] is not a valid [Integer]");
    assertTrue(e.getCause() instanceof NumberFormatException, String.valueOf(e.getCause()));
  }

  @Test
  public void fromStringRejectsANullFactoryResult() {
    // Use case: A factory that returns null for a value is a failure, so an unrecognized value never binds as absent.
    var e = expectThrows(JSONProcessingException.class,
        () -> Conversions.fromString(value -> null, "Thing", "abc"));
    assertEquals(e.getMessage(), "Value [abc] is not a valid [Thing]");
    assertNull(e.getCause());
  }

  @Test(dataProvider = "epochSecondLimits")
  public void toInstantOfEpochSecondAcceptsTheLimitAndRejectsOnePast(long limit, long over) {
    // Use case: An epoch-second count at the edge of what an Instant holds converts, and one past it is rejected with
    // an error naming the value.
    assertEquals(Conversions.toInstantOfEpochSecond(limit).getEpochSecond(), limit);

    var e = expectThrows(JSONProcessingException.class, () -> Conversions.toInstantOfEpochSecond(over));
    assertEquals(e.getMessage(), "Value [" + over + "] is out of range for [Instant]");
  }

  /** An epoch-second count at one end of the {@code Instant} range, and the count one past that end. */
  @DataProvider
  public Object[][] epochSecondLimits() {
    return new Object[][]{
        {Instant.MAX.getEpochSecond(), Instant.MAX.getEpochSecond() + 1},
        {Instant.MIN.getEpochSecond(), Instant.MIN.getEpochSecond() - 1}
    };
  }

  @DataProvider
  public Object[][] displayValues() {
    return new Object[][]{
        {"plain", "plain"},
        {"", ""},
        {"é日本", "é日本"},
        {"a\nb\rc\td", "a\\u000ab\\u000dc\\u0009d"},
        {"a\u0000b\u007fc", "a\\u0000b\\u007fc"},
        {"x".repeat(100), "x".repeat(100)},
        {"x".repeat(101), "x".repeat(100) + "..."},
        {"\n".repeat(200), "\\u000a".repeat(100) + "..."}
    };
  }

  @Test(dataProvider = "displayValues")
  public void displayBoundsAndEscapesAValueForAMessage(String value, String expected) {
    // Use case: A value quoted in an error message is cut off past a fixed length and has its control characters
    // escaped, and an ordinary short value is unchanged.
    assertEquals(Conversions.display(value), expected);
  }

  @Test
  public void conversionFailureQuotesABoundedValue() {
    // Use case: A very long invalid value is quoted in the error only up to the display limit, and no cause carries
    // the rest of it.
    var e = expectThrows(JSONProcessingException.class, () -> Conversions.toUUID("A".repeat(1 << 20)));
    assertEquals(e.getMessage(), "Value [" + "A".repeat(100) + "...] is not a valid UUID");
    assertNull(e.getCause());

    e = expectThrows(JSONProcessingException.class, () -> Conversions.toEnum(Color.class, "A".repeat(1 << 20)));
    assertEquals(e.getMessage(), "Value [" + "A".repeat(100) + "...] is not a constant of enum [Color]");
    assertNull(e.getCause());
  }

  @Test
  public void formattedParsesWithTheGivenFormatter() {
    // Use case: A string in the formatter's pattern converts to the queried type.
    var formatter = DateTimeFormatter.ofPattern("MM/dd/yyyy");
    assertEquals(Conversions.toFormatted(formatter, "03/14/2026", LocalDate::from, "LocalDate"), LocalDate.of(2026, 3, 14));
  }
}
