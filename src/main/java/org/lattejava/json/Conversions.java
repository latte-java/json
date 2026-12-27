/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * String-form parsers for {@code @JSON} component types whose wire form is a JSON string (enums,
 * {@code UUID}, the ISO-8601 {@code java.time} types, and {@code @JSONField(asString)} user types). Each method wraps
 * the JDK's
 * {@link IllegalArgumentException} / {@link java.time.DateTimeException} in
 * {@link JSONProcessingException} so all parse failures share one exception type. Codegen calls these
 * instead of inlining try/catch at every site.
 *
 * @author Brian Pontarelli
 */
public final class Conversions {
  private static final int DISPLAY_LIMIT = 100;
  private static final int ENUM_SCAN_LIMIT = 32;
  private static final byte[] HEX_VALUES = new byte[256];

  static {
    Arrays.fill(HEX_VALUES, (byte) -1);
    for (int i = 0; i < 10; i++) {
      HEX_VALUES['0' + i] = (byte) i;
    }
    for (int i = 0; i < 6; i++) {
      HEX_VALUES['a' + i] = (byte) (10 + i);
      HEX_VALUES['A' + i] = (byte) (10 + i);
    }
  }

  private Conversions() {
  }

  /**
   * Prepares an input-derived value for an error message: at most {@value #DISPLAY_LIMIT} characters, followed by
   * {@code ...} when cut, with control characters written as Unicode escapes. Input reaches messages
   * through invalid values and unknown keys, and messages reach logs, so neither its length nor a line break in it
   * may pass through unchanged.
   */
  public static String display(String value) {
    int length = Math.min(value.length(), DISPLAY_LIMIT);
    boolean unchanged = length == value.length();
    for (int i = 0; unchanged && i < length; i++) {
      unchanged = !Character.isISOControl(value.charAt(i));
    }
    if (unchanged) {
      return value;
    }

    StringBuilder out = new StringBuilder(length + 16);
    for (int i = 0; i < length; i++) {
      char c = value.charAt(i);
      if (Character.isISOControl(c)) {
        out.append(String.format("\\u%04x", (int) c));
      } else {
        out.append(c);
      }
    }
    if (length < value.length()) {
      out.append("...");
    }
    return out.toString();
  }

  /**
   * The names of an enum's constants as bytes, for {@link #toEnum(Class, Enum[], byte[][], byte[], int, int)}. Empty
   * for an enum with many constants, where the hash lookup in {@code Enum.valueOf} beats comparing each name.
   */
  public static byte[][] enumNames(Enum<?>[] constants) {
    if (constants.length > ENUM_SCAN_LIMIT) {
      return new byte[0][];
    }

    byte[][] names = new byte[constants.length][];
    for (int i = 0; i < constants.length; i++) {
      names[i] = constants[i].name().getBytes(StandardCharsets.UTF_8);
    }
    return names;
  }

  /**
   * Builds a {@code @JSONField(asString)} member from its JSON string form. {@code factory} is the target type's
   * {@code Type::new} or {@code Type::of} method reference; {@code type} names it for the message. Failures are
   * wrapped in {@link JSONProcessingException} so they surface like a malformed {@code UUID} does.
   *
   * <p>A {@code null} return is a failure, not a value. A constructor cannot return null, but a static factory
   * often uses it for "unrecognized", which would bind an invalid value as an absent one. JSON {@code null} binds
   * directly and never reaches here.
   */
  public static <T> T fromString(Function<String, T> factory, String type, String value) {
    T converted;
    try {
      converted = factory.apply(value);
    } catch (RuntimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid [" + type + "]", e);
    }
    if (converted == null) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid [" + type + "]");
    }
    return converted;
  }

  /**
   * Decodes the verbatim JSON slice {@code [start, end)} for a {@code @JSONRaw} member: ISO-8859-1 for a pure-ASCII
   * slice, UTF-8 otherwise. This mirrors the private {@code JSONParser.stringFrom} helper's handling of unescaped
   * slices; the ASCII pre-scan is kept here for consistency with that method, not because it is faster than decoding
   * straight to UTF-8.
   */
  public static String rawString(byte[] src, int start, int end) {
    for (int i = start; i < end; i++) {
      if (src[i] < 0) {
        return new String(src, start, end - start, StandardCharsets.UTF_8);
      }
    }
    return new String(src, start, end - start, StandardCharsets.ISO_8859_1);
  }

  public static Duration toDuration(String value) {
    try {
      return Duration.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid Duration", e);
    }
  }

  /** The JDK's exception is not kept as the cause: its message repeats the whole value, unbounded and unescaped. */
  public static <E extends Enum<E>> E toEnum(Class<E> type, String value) {
    try {
      return Enum.valueOf(type, value);
    } catch (IllegalArgumentException e) {
      throw new JSONProcessingException(
          "Value [" + display(value) + "] is not a constant of enum [" + type.getSimpleName() + "]");
    }
  }

  /**
   * Reads an enum constant from the bytes of a JSON string without building the string. A value that matches no name
   * goes to {@link #toEnum(Class, String)}, which reports it.
   *
   * @param constants The enum's constants.
   * @param names     Their names, from {@link #enumNames(Enum[])}.
   */
  public static <E extends Enum<E>> E toEnum(Class<E> type, E[] constants, byte[][] names, byte[] src, int start, int end) {
    for (int i = 0; i < names.length; i++) {
      if (Arrays.equals(names[i], 0, names[i].length, src, start, end)) {
        return constants[i];
      }
    }

    return toEnum(type, new String(src, start, end - start, StandardCharsets.UTF_8));
  }

  /**
   * Parses a member that carries a custom {@code @JSONField(format)} pattern. {@code query} is the target type's
   * {@code Type::from}; {@code type} names it for the message.
   */
  public static <T> T toFormatted(DateTimeFormatter formatter, String value, TemporalQuery<T> query, String type) {
    try {
      return formatter.parse(value, query);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid " + type, e);
    }
  }

  /**
   * Reads an ISO-8601 instant. The form {@code Instant.toString()} writes, {@code 2026-05-16T10:15:30Z} with an
   * optional fraction of one to nine digits, is read directly; anything else goes to {@code Instant.parse}, which
   * decides whether it is valid, so both accept the same values and return the same result.
   */
  public static Instant toInstant(String value) {
    Instant instant = parseUTCInstant(value);
    if (instant != null) {
      return instant;
    }

    try {
      return Instant.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid Instant", e);
    }
  }

  /**
   * Reads an ISO-8601 instant from the bytes of a JSON string without building the string. Any form other than the
   * one {@code Instant.toString()} writes goes to {@link #toInstant(String)}.
   */
  public static Instant toInstant(byte[] src, int start, int end) {
    Instant instant = parseUTCInstant(src, start, end);
    return instant != null ? instant : toInstant(new String(src, start, end - start, StandardCharsets.UTF_8));
  }

  /** Builds an {@code Instant} from epoch seconds, rejecting a count outside the range {@code Instant} can hold. */
  public static Instant toInstantOfEpochSecond(long value) {
    try {
      return Instant.ofEpochSecond(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + value + "] is out of range for [Instant]", e);
    }
  }

  public static LocalDate toLocalDate(String value) {
    try {
      return LocalDate.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid LocalDate", e);
    }
  }

  public static LocalDateTime toLocalDateTime(String value) {
    try {
      return LocalDateTime.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid LocalDateTime", e);
    }
  }

  public static OffsetDateTime toOffsetDateTime(String value) {
    try {
      return OffsetDateTime.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid OffsetDateTime", e);
    }
  }

  public static Period toPeriod(String value) {
    try {
      return Period.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid Period", e);
    }
  }

  /** The JDK's exception is not kept as the cause: its message repeats the whole value, unbounded and unescaped. */
  public static UUID toUUID(String value) {
    try {
      return UUID.fromString(value);
    } catch (IllegalArgumentException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid UUID");
    }
  }

  /**
   * Reads a UUID in its usual 36-character form from the bytes of a JSON string without building the string. Any
   * other form goes to {@link #toUUID(String)}, which accepts the shorter forms the JDK does and reports the rest.
   */
  public static UUID toUUID(byte[] src, int start, int end) {
    if (end - start == 36 && src[start + 8] == '-' && src[start + 13] == '-' && src[start + 18] == '-' &&
        src[start + 23] == '-') {
      long timeLow = hex(src, start, start + 8);
      long timeMid = hex(src, start + 9, start + 13);
      long timeHigh = hex(src, start + 14, start + 18);
      long clock = hex(src, start + 19, start + 23);
      long node = hex(src, start + 24, start + 36);
      if ((timeLow | timeMid | timeHigh | clock | node) >= 0) {
        return new UUID(timeLow << 32 | timeMid << 16 | timeHigh, clock << 48 | node);
      }
    }

    return toUUID(new String(src, start, end - start, StandardCharsets.UTF_8));
  }

  public static ZonedDateTime toZonedDateTime(String value) {
    try {
      return ZonedDateTime.parse(value);
    } catch (DateTimeException e) {
      throw new JSONProcessingException("Value [" + display(value) + "] is not a valid ZonedDateTime", e);
    }
  }

  /** Reads the digits in {@code [start, end)} as a number, or returns a negative number if any byte is not a digit. */
  private static int digits(byte[] src, int start, int end) {
    int result = 0;
    for (int i = start; i < end; i++) {
      int digit = src[i] - '0';
      if (digit < 0 || digit > 9) {
        return -1;
      }
      result = result * 10 + digit;
    }
    return result;
  }

  /** Reads the digits in {@code [start, end)} as a number, or returns -1 if any character is not a digit. */
  private static int digits(String value, int start, int end) {
    int result = 0;
    for (int i = start; i < end; i++) {
      int digit = value.charAt(i) - '0';
      if (digit < 0 || digit > 9) {
        return -1;
      }
      result = result * 10 + digit;
    }
    return result;
  }

  /** Reads the hex digits in {@code [start, end)} as a number, or returns -1 if any byte is not a hex digit. */
  private static long hex(byte[] src, int start, int end) {
    long result = 0;
    int invalid = 0;
    for (int i = start; i < end; i++) {
      int digit = HEX_VALUES[src[i] & 0xFF];
      invalid |= digit;
      result = result << 4 | digit;
    }
    return invalid < 0 ? -1 : result;
  }

  /**
   * Reads {@code yyyy-MM-ddTHH:mm:ss[.fraction]Z} with a four-digit year from bytes, or returns {@code null} for any
   * other form or any field out of range. The same checks as {@link #parseUTCInstant(String)}.
   */
  private static Instant parseUTCInstant(byte[] src, int start, int end) {
    int length = end - start;
    if (length < 20 || length > 30 || src[start + 4] != '-' || src[start + 7] != '-' || src[start + 10] != 'T' ||
        src[start + 13] != ':' || src[start + 16] != ':' || src[end - 1] != 'Z') {
      return null;
    }

    int nanos = 0;
    if (length > 20) {
      // A fraction is a dot and one to nine digits, padded on the right to nanoseconds.
      if (src[start + 19] != '.' || length == 21) {
        return null;
      }

      nanos = digits(src, start + 20, end - 1);
      for (int i = length - 21; i < 9; i++) {
        nanos *= 10;
      }
    }

    return utcInstant(digits(src, start, start + 4), digits(src, start + 5, start + 7),
        digits(src, start + 8, start + 10), digits(src, start + 11, start + 13), digits(src, start + 14, start + 16),
        digits(src, start + 17, start + 19), nanos);
  }

  /**
   * Reads {@code yyyy-MM-ddTHH:mm:ss[.fraction]Z} with a four-digit year, or returns {@code null} for any other form
   * or any field out of range, leaving those to {@code Instant.parse}.
   */
  private static Instant parseUTCInstant(String value) {
    int length = value.length();
    if (length < 20 || length > 30 || value.charAt(4) != '-' || value.charAt(7) != '-' || value.charAt(10) != 'T' ||
        value.charAt(13) != ':' || value.charAt(16) != ':' || value.charAt(length - 1) != 'Z') {
      return null;
    }

    int nanos = 0;
    if (length > 20) {
      // A fraction is a dot and one to nine digits, padded on the right to nanoseconds.
      if (value.charAt(19) != '.' || length == 21) {
        return null;
      }

      nanos = digits(value, 20, length - 1);
      for (int i = length - 21; i < 9; i++) {
        nanos *= 10;
      }
    }

    return utcInstant(digits(value, 0, 4), digits(value, 5, 7), digits(value, 8, 10), digits(value, 11, 13),
        digits(value, 14, 16), digits(value, 17, 19), nanos);
  }

  /**
   * Builds an instant from fields already read as numbers, or returns {@code null} if any is out of range. A field
   * that was not all digits arrives as a negative number.
   */
  private static Instant utcInstant(int year, int month, int day, int hour, int minute, int second, int nanos) {
    if ((year | month | day | hour | minute | second | nanos) < 0 || month < 1 || month > 12 || day < 1 || hour > 23 ||
        minute > 59 || second > 59) {
      return null;
    }

    boolean leapYear = (year & 3) == 0 && (year % 100 != 0 || year % 400 == 0);
    if (day > 28) {
      int daysInMonth = switch (month) {
        case 2 -> leapYear ? 29 : 28;
        case 4, 6, 9, 11 -> 30;
        default -> 31;
      };
      if (day > daysInMonth) {
        return null;
      }
    }

    // Days since 1970-01-01, by the same arithmetic as LocalDate.toEpochDay for a year of zero or more.
    long days = 365L * year + (year + 3) / 4 - (year + 99) / 100 + (year + 399) / 400 + (367 * month - 362) / 12 + day - 1;
    if (month > 2) {
      days -= leapYear ? 1 : 2;
    }
    days -= 719528;

    return Instant.ofEpochSecond(days * 86400 + hour * 3600 + minute * 60 + second, nanos);
  }
}
