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

  enum Wide {
    A00, A01, A02, A03, A04, A05, A06, A07, A08, A09, A10, A11, A12, A13, A14, A15, A16, A17, A18, A19, A20, A21, A22,
    A23, A24, A25, A26, A27, A28, A29, A30, A31, A32
  }

  /** Runs a byte reader over a value placed inside a larger array, so that it must honor both ends of its range. */
  private static <T> T fromBytes(String text, BytesReader<T> reader) {
    byte[] src = ("\"" + text + "\",").getBytes(StandardCharsets.UTF_8);
    return reader.read(src, 1, src.length - 2);
  }

  interface BytesReader<T> {
    T read(byte[] src, int start, int end);
  }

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

  @DataProvider
  public Object[][] enumTexts() {
    return new Object[][]{{"RED"}, {"GREEN"}, {"BLUE"}, {"red"}, {"RE"}, {"REDS"}, {""}, {"PURPLE"}, {"ROT\u00C9"}};
  }

  @Test(dataProvider = "enumTexts")
  public void toEnumFromBytesAgreesWithToEnumFromText(String text) {
    // Use case: Reading an enum constant from bytes returns the constant its text names, and rejects any other text
    // with the same error.
    Color[] constants = Color.values();
    byte[][] names = Conversions.enumNames(constants);
    assertEquals(names.length, constants.length);

    Color expected;
    try {
      expected = Conversions.toEnum(Color.class, text);
    } catch (JSONProcessingException e) {
      var thrown = expectThrows(JSONProcessingException.class,
          () -> fromBytes(text, (src, start, end) -> Conversions.toEnum(Color.class, constants, names, src, start, end)));
      assertEquals(thrown.getMessage(), e.getMessage());
      return;
    }

    assertSame(fromBytes(text, (src, start, end) -> Conversions.toEnum(Color.class, constants, names, src, start, end)),
        expected);
  }

  @Test
  public void toEnumFromBytesReadsAnEnumTooLargeToScan() {
    // Use case: An enum with more constants than are worth comparing one by one gets no name table, and its
    // constants are still read from bytes.
    Wide[] constants = Wide.values();
    byte[][] names = Conversions.enumNames(constants);
    assertEquals(names.length, 0);

    for (Wide constant : constants) {
      assertSame(fromBytes(constant.name(),
          (src, start, end) -> Conversions.toEnum(Wide.class, constants, names, src, start, end)), constant);
    }
  }

  @Test(dataProvider = "instantTexts")
  public void toInstantFromBytesAgreesWithInstantParse(String text) {
    // Use case: For every form, valid or not, reading an instant from bytes returns what the JDK parser returns, or
    // is rejected with the library's exception when the JDK parser rejects it.
    Instant expected;
    try {
      expected = Instant.parse(text);
    } catch (DateTimeException e) {
      var thrown = expectThrows(JSONProcessingException.class, () -> fromBytes(text, Conversions::toInstant));
      assertEquals(thrown.getMessage(), "Value [" + text + "] is not a valid Instant");
      assertTrue(thrown.getCause() instanceof DateTimeException, String.valueOf(thrown.getCause()));
      return;
    }

    assertEquals(fromBytes(text, Conversions::toInstant), expected);
  }

  @Test
  public void toInstantFromBytesMatchesInstantParseAcrossTheCalendar() {
    // Use case: The text of any instant in the four-digit years, with and without a fraction, reads back from bytes
    // to the same instant.
    long first = Instant.parse("0000-01-01T00:00:00Z").getEpochSecond();
    long last = Instant.parse("9999-12-31T23:59:59Z").getEpochSecond();
    Random random = new Random(42);
    int[] nanos = {0, 1, 120_000_000, 123_456_789, 999_999_999, 500_000_000, 1_000};
    for (int i = 0; i < 200_000; i++) {
      Instant instant = Instant.ofEpochSecond(random.nextLong(first, last + 1), nanos[i % nanos.length]);
      assertEquals(fromBytes(instant.toString(), Conversions::toInstant), instant);
    }
  }

  @Test(dataProvider = "uuidTexts")
  public void toUUIDFromBytesAgreesWithUUIDFromString(String text) {
    // Use case: For every form, valid or not, reading a UUID from bytes returns what the JDK parser returns, or is
    // rejected with the library's exception when the JDK parser rejects it.
    UUID expected;
    try {
      expected = UUID.fromString(text);
    } catch (IllegalArgumentException e) {
      var thrown = expectThrows(JSONProcessingException.class, () -> fromBytes(text, Conversions::toUUID));
      assertEquals(thrown.getMessage(), "Value [" + text + "] is not a valid UUID");
      return;
    }

    assertEquals(fromBytes(text, Conversions::toUUID), expected);
  }

  @Test
  public void toUUIDFromBytesReadsBackRandomUUIDs() {
    // Use case: The text of any UUID, in either letter case, reads back from bytes to the same UUID.
    Random random = new Random(42);
    for (int i = 0; i < 100_000; i++) {
      UUID uuid = new UUID(random.nextLong(), random.nextLong());
      assertEquals(fromBytes(uuid.toString(), Conversions::toUUID), uuid);
      assertEquals(fromBytes(uuid.toString().toUpperCase(), Conversions::toUUID), uuid);
    }
  }

  /** UUID texts in the usual form, with one thing wrong, and in the shorter forms the JDK parser also reads. */
  @DataProvider
  public Object[][] uuidTexts() {
    return new Object[][]{
        // The usual form at its limits.
        {"00000000-0000-0000-0000-000000000000"}, {"ffffffff-ffff-ffff-ffff-ffffffffffff"},
        {"FFFFFFFF-FFFF-FFFF-FFFF-FFFFFFFFFFFF"}, {"3f2504e0-4f89-11d3-9a0c-0305e82c3301"},
        // A character that is not a hex digit in each group.
        {"g0000000-0000-0000-0000-000000000000"}, {"00000000-g000-0000-0000-000000000000"},
        {"00000000-0000-000g-0000-000000000000"}, {"00000000-0000-0000-g000-000000000000"},
        {"00000000-0000-0000-0000-00000000000g"}, {"0000000/-0000-0000-0000-000000000000"},
        {"0000000:-0000-0000-0000-000000000000"}, {"0000000@-0000-0000-0000-000000000000"},
        {"0000000`-0000-0000-0000-000000000000"}, {"0000000\u00E9-0000-0000-0000-00000000000"},
        // A dash out of place, and one character short or long.
        {"000000000-000-0000-0000-000000000000"}, {"00000000-00000-000-0000-000000000000"},
        {"00000000-0000-0000-00000000-00000000"}, {"00000000-0000-0000-0000-00000000000"},
        {"00000000-0000-0000-0000-0000000000000"}, {"0000000000000000000000000000000000000"},
        // Forms left to the JDK parser.
        {"1-2-3-4-5"}, {"123-4567-89a-bcd-ef0123"}, {""}, {"-"}, {"----"}, {"not-a-uuid"}, {"+1-2-3-4-5"}
    };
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

  @Test
  public void toInstantMatchesInstantParseAcrossTheCalendar() {
    // Use case: The text of any instant in the four-digit years, with and without a fraction, reads back to the same
    // instant that the JDK parser returns.
    long first = Instant.parse("0000-01-01T00:00:00Z").getEpochSecond();
    long last = Instant.parse("9999-12-31T23:59:59Z").getEpochSecond();
    Random random = new Random(42);
    int[] nanos = {0, 1, 120_000_000, 123_456_789, 999_999_999, 500_000_000, 1_000};
    for (int i = 0; i < 200_000; i++) {
      Instant instant = Instant.ofEpochSecond(random.nextLong(first, last + 1), nanos[i % nanos.length]);
      String text = instant.toString();
      assertEquals(Conversions.toInstant(text), instant, text);
    }

    // Every day of a leap year, a common year, a century year and a four-century year.
    for (int year : new int[]{2024, 2026, 1900, 2000}) {
      for (LocalDate date = LocalDate.of(year, 1, 1); date.getYear() == year; date = date.plusDays(1)) {
        String text = date + "T23:59:59Z";
        assertEquals(Conversions.toInstant(text), Instant.parse(text), text);
      }
    }
  }

  @Test(dataProvider = "instantTexts")
  public void toInstantAgreesWithInstantParse(String text) {
    // Use case: For every form, valid or not, reading an instant returns what the JDK parser returns, or is rejected
    // with the library's exception when the JDK parser rejects it.
    Instant expected;
    try {
      expected = Instant.parse(text);
    } catch (DateTimeException e) {
      var thrown = expectThrows(JSONProcessingException.class, () -> Conversions.toInstant(text));
      assertEquals(thrown.getMessage(), "Value [" + text + "] is not a valid Instant");
      assertTrue(thrown.getCause() instanceof DateTimeException, String.valueOf(thrown.getCause()));
      return;
    }

    assertEquals(Conversions.toInstant(text), expected);
  }

  /** Instant texts at the edges of the directly read form, and forms left to the JDK parser. */
  @DataProvider
  public Object[][] instantTexts() {
    return new Object[][]{
        // Limits of each field.
        {"0000-01-01T00:00:00Z"}, {"9999-12-31T23:59:59Z"}, {"1970-01-01T00:00:00Z"}, {"1969-12-31T23:59:59Z"},
        {"2026-01-31T00:00:00Z"}, {"2026-04-30T00:00:00Z"}, {"2024-02-29T00:00:00Z"}, {"2000-02-29T12:00:00Z"},
        // One past the limit of each field.
        {"2026-00-10T00:00:00Z"}, {"2026-13-10T00:00:00Z"}, {"2026-01-00T00:00:00Z"}, {"2026-01-32T00:00:00Z"},
        {"2026-04-31T00:00:00Z"}, {"2026-02-29T00:00:00Z"}, {"1900-02-29T00:00:00Z"}, {"2024-02-30T00:00:00Z"},
        {"2026-01-01T24:00:00Z"}, {"2026-01-01T25:00:00Z"}, {"2026-01-01T00:60:00Z"}, {"2026-01-01T00:00:60Z"},
        {"2026-12-31T23:59:60Z"}, {"2026-01-01T00:00:61Z"},
        // Fractions.
        {"2026-05-16T10:15:30.1Z"}, {"2026-05-16T10:15:30.12Z"}, {"2026-05-16T10:15:30.123Z"},
        {"2026-05-16T10:15:30.000001Z"}, {"2026-05-16T10:15:30.123456789Z"}, {"2026-05-16T10:15:30.000000000Z"},
        {"2026-05-16T10:15:30.Z"}, {"2026-05-16T10:15:30.1234567890Z"}, {"2026-05-16T10:15:30,5Z"},
        {"2026-05-16T10:15:30.12a4Z"}, {"2026-05-16T10:15:30:123Z"},
        // Other forms.
        {"2026-05-16T10:15:30+01:00"}, {"2026-05-16T10:15:30-08:00"}, {"2026-05-16T10:15:30.5+01:00"},
        {"2026-05-16T10:15:30z"}, {"2026-05-16t10:15:30Z"}, {"2026-05-16 10:15:30Z"}, {"2026-05-16T10:15Z"},
        {"2026-05-16T10:15:30"}, {"2026-05-16"}, {"+10000-01-01T00:00:00Z"}, {"-0001-01-01T00:00:00Z"},
        {"12026-05-16T10:15:30Z"}, {"2026-5-16T10:15:30Z"}, {"2026-05-16T1:15:30Z"}, {"2026/05/16T10:15:30Z"},
        {"2026-05-16T10.15.30Z"}, {"2O26-05-16T10:15:30Z"}, {"2026-05-1６T10:15:30Z"}, {"-026-05-16T10:15:30Z"},
        {"2026-05-16T10:15:-1Z"}, {"2026-05-16T10:15:30ZZ"}, {" 2026-05-16T10:15:30Z"}, {""}, {"Z"}
    };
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
