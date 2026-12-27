/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * Streaming JSON writer over a single growable UTF-8 byte buffer. Generated companion code acquires one
 * writer per serialization call and every nested companion writes into the same buffer, so a payload is
 * encoded exactly once regardless of nesting. {@link #finishString()} / {@link #finishBytes()} produce the
 * result and release the writer.
 *
 * <p>Buffers are recycled per thread: {@link #acquire(boolean)} reuses a thread-local instance (falling
 * back to a fresh one if the cached instance is mid-serialization, which only happens when a component
 * accessor itself serializes). Buffers larger than 1 MB are not retained.
 *
 * <p>Keyed member methods follow {@link JSON @JSON} null semantics: a {@code null} value is omitted when
 * the writer was acquired with {@code omitNulls = true}, else written as {@code null}. Array element
 * methods always write {@code null} elements — elements are positional.
 *
 * @author Brian Pontarelli
 */
@SuppressWarnings({"UnusedReturnValue", "unused"})
public final class JSONWriter {
  private static final ThreadLocal<JSONWriter> CACHED = ThreadLocal.withInitial(JSONWriter::new);
  private static final byte[] DIGIT_PAIRS = new byte[200];
  private static final char[] HEX = "0123456789abcdef".toCharArray();
  private static final int INITIAL_CAPACITY = 512;
  private static final int MAX_CAPACITY = Integer.MAX_VALUE - 8;
  private static final boolean[] NEEDS_ESCAPE = new boolean[128];
  private static final long[] POWERS_OF_TEN = {
      1L, 10L, 100L, 1_000L, 10_000L, 100_000L, 1_000_000L, 10_000_000L, 100_000_000L, 1_000_000_000L, 10_000_000_000L,
      100_000_000_000L, 1_000_000_000_000L, 10_000_000_000_000L, 100_000_000_000_000L, 1_000_000_000_000_000L,
      10_000_000_000_000_000L, 100_000_000_000_000_000L, 1_000_000_000_000_000_000L
  };
  private static final int RETAIN_LIMIT = 1 << 20;

  static {
    for (int i = 0; i < 100; i++) {
      DIGIT_PAIRS[i << 1] = (byte) ('0' + i / 10);
      DIGIT_PAIRS[(i << 1) + 1] = (byte) ('0' + i % 10);
    }

    for (int i = 0; i < 0x20; i++) {
      NEEDS_ESCAPE[i] = true;
    }
    NEEDS_ESCAPE['"'] = true;
    NEEDS_ESCAPE['\\'] = true;
  }
  private byte[] buf = new byte[INITIAL_CAPACITY];
  private int depth;
  private final int[] doubleExponent = new int[1];
  private long[] firstBits = new long[1];
  private boolean inUse;
  private boolean omitNulls = true;
  private boolean pendingValue;
  private int pos;
  private boolean pretty;
  private char[] stringScratch = new char[256];

  private JSONWriter() {
  }

  /** Acquires a writer that emits compact JSON. */
  public static JSONWriter acquire(boolean omitNulls) {
    return acquire(omitNulls, false);
  }

  /**
   * Acquires a writer, optionally in pretty mode: each member and array element on its own line, indented
   * two spaces per level, with a space after every member colon. Empty objects and arrays stay inline as
   * {@code {}} and {@code []}. The flag lives on the writer, so nested companions sharing the buffer inherit it.
   */
  public static JSONWriter acquire(boolean omitNulls, boolean pretty) {
    JSONWriter w = CACHED.get();
    if (w.inUse) {
      w = new JSONWriter();
    }
    w.inUse = true;
    w.omitNulls = omitNulls;
    w.pendingValue = false;
    w.pretty = pretty;
    w.depth = 0;
    w.pos = 0;
    return w;
  }

  /**
   * Encodes a member key once, as its quoted and escaped UTF-8 bytes followed by the colon. Generated companions hold
   * the result in a constant and pass it to the {@code byte[]} key methods, which copy it into the output instead of
   * escaping the key on every write. The array must not be modified.
   */
  public static byte[] encodeKey(String key) {
    return encodeKey(key, false);
  }

  /**
   * Encodes a member key as {@link #encodeKey(String)} does. With {@code following} set, the bytes start with the
   * comma that separates the member from the one before it, so the writer copies both at once and does not check
   * whether the member is the first in its object.
   * <p>
   * Only set {@code following} for a member that can never be the first one written in its object: an earlier member
   * of the same object must be written on every call. A key encoded this way that is written first produces invalid
   * JSON.
   *
   * @param key       The member key.
   * @param following Whether a member is always written before this one in the same object.
   * @return The encoded key, which must not be modified.
   */
  public static byte[] encodeKey(String key, boolean following) {
    JSONWriter w = new JSONWriter();
    if (following) {
      w.buf[w.pos++] = ',';
    }
    w.writeStringValue(key);
    w.ensure(1);
    w.buf[w.pos++] = ':';
    return Arrays.copyOf(w.buf, w.pos);
  }

  /** The number of decimal digits in a value that is zero or more. */
  private static int digitCount(long value) {
    if (value < 10) {
      return 1;
    }

    // The bit length gives the count to within one; the table settles which.
    int count = (int) ((64 - Long.numberOfLeadingZeros(value)) * 661_971_961_083L >> 41);
    return value >= POWERS_OF_TEN[count] ? count + 1 : count;
  }

  /** Same as {@link #any(String, Object)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter any(byte[] key, Object value) {
    switch (value) {
      case null -> nullValue(key);
      case String s -> string(key, s);
      case Boolean b -> bool(key, b.booleanValue());
      case BigInteger bi -> bigInteger(key, bi);
      case BigDecimal bd -> decimal(key, bd);
      case Double d -> decimal(key, d);
      case Float f -> decimal(key, f);
      case Number n -> integer(key, n);
      case Map<?, ?> m -> {
        key(key);
        beginObject();
        for (Map.Entry<?, ?> e : m.entrySet()) {
          any(String.valueOf(e.getKey()), e.getValue());
        }
        endObject();
      }
      case List<?> list -> {
        key(key);
        beginArray();
        for (Object element : list) {
          anyElement(element);
        }
        endArray();
      }
      default -> throw new JSONProcessingException("Unsupported catch-all value type [" + value.getClass() + "]");
    }
    return this;
  }

  /**
   * Writes {@code value} at {@code key} as its natural JSON shape, recursing into {@code Map}/{@code List}. Used to
   * spread a {@code @JSONCatchAll} map; throws on a value type outside the natural shapes that the parser produces.
   */
  public JSONWriter any(String key, Object value) {
    switch (value) {
      case null -> nullValue(key);
      case String s -> string(key, s);
      case Boolean b -> bool(key, b.booleanValue());
      case BigInteger bi -> bigInteger(key, bi);
      case BigDecimal bd -> decimal(key, bd);
      case Double d -> decimal(key, d);
      case Float f -> decimal(key, f);
      case Number n -> integer(key, n);
      case Map<?, ?> m -> {
        key(key);
        beginObject();
        for (Map.Entry<?, ?> e : m.entrySet()) {
          any(String.valueOf(e.getKey()), e.getValue());
        }
        endObject();
      }
      case List<?> list -> {
        key(key);
        beginArray();
        for (Object element : list) {
          anyElement(element);
        }
        endArray();
      }
      default -> throw new JSONProcessingException("Unsupported catch-all value type [" + value.getClass() + "]");
    }
    return this;
  }

  /** Array-element variant of {@link #any(String, Object)}. */
  public JSONWriter anyElement(Object value) {
    switch (value) {
      case null -> nullElement();
      case String s -> stringElement(s);
      case Boolean b -> boolElement(b.booleanValue());
      case BigInteger bi -> bigIntegerElement(bi);
      case BigDecimal bd -> decimalElement(bd);
      case Double d -> decimalElement(d);
      case Float f -> decimalElement(f);
      case Number n -> integerElement(n.longValue());
      case Map<?, ?> m -> {
        beginObject();
        for (Map.Entry<?, ?> e : m.entrySet()) {
          any(String.valueOf(e.getKey()), e.getValue());
        }
        endObject();
      }
      case List<?> list -> {
        beginArray();
        for (Object element : list) {
          anyElement(element);
        }
        endArray();
      }
      default -> throw new JSONProcessingException("Unsupported catch-all value type [" + value.getClass() + "]");
    }
    return this;
  }

  public JSONWriter beginArray() {
    valueStart();
    push();
    ensure(1);
    buf[pos++] = '[';
    return this;
  }

  public JSONWriter beginObject() {
    valueStart();
    push();
    ensure(1);
    buf[pos++] = '{';
    return this;
  }

  /** Same as {@link #bigInteger(String, BigInteger)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter bigInteger(byte[] key, BigInteger value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeAscii(value.toString());
    return this;
  }

  public JSONWriter bigInteger(String key, BigInteger value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeAscii(value.toString());
    return this;
  }

  public JSONWriter bigIntegerElement(BigInteger value) {
    if (value == null) {
      return nullElement();
    }
    valueStart();
    writeAscii(value.toString());
    return this;
  }

  /** Same as {@link #bool(String, boolean)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter bool(byte[] key, boolean value) {
    writeKey(key);
    writeAscii(value ? "true" : "false");
    return this;
  }

  public JSONWriter bool(String key, boolean value) {
    writeKey(key);
    writeAscii(value ? "true" : "false");
    return this;
  }

  /** Same as {@link #bool(String, Boolean)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter bool(byte[] key, Boolean value) {
    if (value == null) {
      return nullValue(key);
    }
    return bool(key, value.booleanValue());
  }

  public JSONWriter bool(String key, Boolean value) {
    if (value == null) {
      return nullValue(key);
    }
    return bool(key, value.booleanValue());
  }

  public JSONWriter boolElement(boolean value) {
    valueStart();
    writeAscii(value ? "true" : "false");
    return this;
  }

  public JSONWriter boolElement(Boolean value) {
    if (value == null) {
      return nullElement();
    }
    return boolElement(value.booleanValue());
  }

  /** Same as {@link #decimal(String, BigDecimal)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter decimal(byte[] key, BigDecimal value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeBigDecimal(value);
    return this;
  }

  public JSONWriter decimal(String key, BigDecimal value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeBigDecimal(value);
    return this;
  }

  /** Same as {@link #decimal(String, double)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter decimal(byte[] key, double value) {
    writeKey(key);
    writeDouble(value);
    return this;
  }

  public JSONWriter decimal(String key, double value) {
    writeKey(key);
    writeDouble(value);
    return this;
  }

  /** Same as {@link #decimal(String, Double)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter decimal(byte[] key, Double value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeDouble(value);
    return this;
  }

  public JSONWriter decimal(String key, Double value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeDouble(value);
    return this;
  }

  /** Same as {@link #decimal(String, Float)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter decimal(byte[] key, Float value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeDouble(value.doubleValue());
    return this;
  }

  public JSONWriter decimal(String key, Float value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeDouble(value.doubleValue());
    return this;
  }

  public JSONWriter decimalElement(BigDecimal value) {
    if (value == null) {
      return nullElement();
    }
    valueStart();
    writeBigDecimal(value);
    return this;
  }

  public JSONWriter decimalElement(double value) {
    valueStart();
    writeDouble(value);
    return this;
  }

  public JSONWriter decimalElement(Double value) {
    if (value == null) {
      return nullElement();
    }
    return decimalElement(value.doubleValue());
  }

  public JSONWriter decimalElement(Float value) {
    if (value == null) {
      return nullElement();
    }
    return decimalElement(value.doubleValue());
  }

  public JSONWriter endArray() {
    depth--;
    if (pretty) {
      closeIndent();
    }
    ensure(1);
    buf[pos++] = ']';
    return this;
  }

  public JSONWriter endObject() {
    depth--;
    if (pretty) {
      closeIndent();
    }
    ensure(1);
    buf[pos++] = '}';
    return this;
  }

  public byte[] finishBytes() {
    byte[] result = Arrays.copyOf(buf, pos);
    release();
    return result;
  }

  public String finishString() {
    String result = new String(buf, 0, pos, StandardCharsets.UTF_8);
    release();
    return result;
  }

  /** Same as {@link #instant(String, Instant)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter instant(byte[] key, Instant value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeInstant(value);
    return this;
  }

  /** Writes an Instant as an ISO-8601 string with output identical to {@code Instant.toString()}. */
  public JSONWriter instant(String key, Instant value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeInstant(value);
    return this;
  }

  public JSONWriter instantElement(Instant value) {
    if (value == null) {
      return nullElement();
    }
    valueStart();
    writeInstant(value);
    return this;
  }

  /** Same as {@link #integer(String, long)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter integer(byte[] key, long value) {
    writeKey(key);
    writeLong(value);
    return this;
  }

  public JSONWriter integer(String key, long value) {
    writeKey(key);
    writeLong(value);
    return this;
  }

  /** Same as {@link #integer(String, Number)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter integer(byte[] key, Number value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeAscii(value.toString());
    return this;
  }

  public JSONWriter integer(String key, Number value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeAscii(value.toString());
    return this;
  }

  public JSONWriter integerElement(long value) {
    valueStart();
    writeLong(value);
    return this;
  }

  public JSONWriter integerElement(Long value) {
    if (value == null) {
      return nullElement();
    }
    return integerElement(value.longValue());
  }

  /** Same as {@link #key(String)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter key(byte[] key) {
    writeKey(key);
    pendingValue = true;
    return this;
  }

  /** Writes the member key and separator, leaving the writer expecting the member value next. */
  public JSONWriter key(String key) {
    writeKey(key);
    pendingValue = true;
    return this;
  }

  public JSONWriter nullElement() {
    valueStart();
    writeAscii("null");
    return this;
  }

  /** Same as {@link #nullValue(String)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter nullValue(byte[] key) {
    if (omitNulls) {
      return this;
    }
    writeKey(key);
    writeAscii("null");
    return this;
  }

  public JSONWriter nullValue(String key) {
    if (omitNulls) {
      return this;
    }
    writeKey(key);
    writeAscii("null");
    return this;
  }

  /**
   * Swaps the null-omission flag and returns the previous value. Generated {@code write} methods swap in
   * their own type's {@code omitNulls} on entry and restore on exit, since nested types may differ.
   */
  public boolean omitNulls(boolean omitNulls) {
    boolean previous = this.omitNulls;
    this.omitNulls = omitNulls;
    return previous;
  }

  /**
   * Returns this writer to its thread's cache, discarding what it holds. {@link #finishBytes()} and
   * {@link #finishString()} do this themselves; call it when a write fails before reaching them, or the thread's
   * cached writer stays marked in use and every later {@link #acquire(boolean)} on that thread allocates a new one.
   */
  public void release() {
    inUse = false;
    if (buf.length > RETAIN_LIMIT) {
      buf = new byte[INITIAL_CAPACITY];
    }
    if (stringScratch.length > RETAIN_LIMIT) {
      stringScratch = new char[256];
    }
  }

  /** Same as {@link #string(String, String)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter string(byte[] key, String value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeStringValue(value);
    return this;
  }

  public JSONWriter string(String key, String value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeStringValue(value);
    return this;
  }

  public JSONWriter stringElement(String value) {
    if (value == null) {
      return nullElement();
    }
    valueStart();
    writeStringValue(value);
    return this;
  }

  /** Same as {@link #uuid(String, UUID)}, with a key encoded by {@link #encodeKey(String)}. */
  public JSONWriter uuid(byte[] key, UUID value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeUUID(value);
    return this;
  }

  /** Writes a UUID as a string with output identical to {@code UUID.toString()}. */
  public JSONWriter uuid(String key, UUID value) {
    if (value == null) {
      return nullValue(key);
    }
    writeKey(key);
    writeUUID(value);
    return this;
  }

  public JSONWriter uuidElement(UUID value) {
    if (value == null) {
      return nullElement();
    }
    valueStart();
    writeUUID(value);
    return this;
  }

  /**
   * Writes the newline and indent that precede a container's closing byte in pretty mode. Call after
   * {@code depth} has been decremented. A container that is still holding its own first-element bit never
   * had a member or element clear it, so it is empty and stays inline as {@code {}} / {@code []}.
   */
  private void closeIndent() {
    int idx = depth >> 6;
    if ((firstBits[idx] & (1L << (depth & 63))) != 0) {
      return;
    }
    newlineIndent(depth);
  }

  private void ensure(int needed) {
    // Compute the requirement in long so a large output can't wrap pos + needed into a negative int
    // and silently skip the grow (which would later index past the buffer). Growth doubles but is
    // clamped to the max array size; an output that genuinely needs more fails loudly.
    long required = (long) pos + needed;
    if (required <= buf.length) {
      return;
    }
    if (required > MAX_CAPACITY) {
      throw new JSONProcessingException("JSON output exceeds the maximum supported size [" + MAX_CAPACITY + " bytes]");
    }
    buf = Arrays.copyOf(buf, (int) Math.min(Math.max((long) buf.length << 1, required), MAX_CAPACITY));
  }

  /** Writes a newline followed by two spaces per {@code level} of nesting. */
  /** Writes the comma before every member but the first in its object, and the line break in pretty mode. */
  private void memberStart() {
    int top = depth - 1;
    int idx = top >> 6;
    long bit = 1L << (top & 63);
    if ((firstBits[idx] & bit) != 0) {
      firstBits[idx] &= ~bit;
    } else {
      ensure(1);
      buf[pos++] = ',';
    }
    if (pretty) {
      newlineIndent(depth);
    }
  }

  private void newlineIndent(int level) {
    int spaces = level << 1;
    ensure(1 + spaces);
    buf[pos++] = '\n';
    Arrays.fill(buf, pos, pos + spaces, (byte) ' ');
    pos += spaces;
  }

  private void push() {
    int idx = depth >> 6;
    if (idx >= firstBits.length) {
      firstBits = Arrays.copyOf(firstBits, idx + 1);
    }
    firstBits[idx] |= 1L << (depth & 63);
    depth++;
  }

  private void valueStart() {
    if (pendingValue) {
      pendingValue = false;
      return;
    }
    if (depth == 0) {
      return;
    }
    int top = depth - 1;
    int idx = top >> 6;
    long bit = 1L << (top & 63);
    if ((firstBits[idx] & bit) != 0) {
      firstBits[idx] &= ~bit;
    } else {
      ensure(1);
      buf[pos++] = ',';
    }
    if (pretty) {
      newlineIndent(depth);
    }
  }

  @SuppressWarnings("deprecation") // String.getBytes(int,int,byte[],int) truncates chars, which is correct for ASCII.
  private void writeAscii(String s) {
    int len = s.length();
    ensure(len);
    s.getBytes(0, len, buf, pos);
    pos += len;
  }

  /**
   * Writes a BigDecimal in plain notation. {@code toString()} (which BigDecimal caches) is used when its
   * output is provably plain-form — scale ≥ 0 and adjusted exponent ≥ -6 per its contract — so repeated
   * serialization of the same value allocates nothing; otherwise {@code toPlainString()}.
   */
  private void writeBigDecimal(BigDecimal value) {
    int scale = value.scale();
    if (scale >= 0 && value.precision() - 1 - scale >= -6) {
      writeAscii(value.toString());
    } else {
      writeAscii(value.toPlainString());
    }
  }

  /**
   * Writes the decimal digits of a value that is zero or more, most significant first, without checking capacity.
   * Digits are taken two at a time from the low end and looked up, which halves the divisions.
   *
   * @param value The value.
   * @param at    Where the first digit goes.
   * @param count How many digits the value has.
   */
  private void writeDigits(long value, int at, int count) {
    int i = at + count;

    // Whole pieces of eight digits. The four pairs of a piece do not wait on each other, and all but one division
    // per piece is 32-bit.
    while (value >= 100_000_000L) {
      long rest = value / 100_000_000L;
      int piece = (int) (value - rest * 100_000_000L);
      value = rest;

      int high = piece / 10_000;
      int low = piece - high * 10_000;
      int first = high / 100;
      int third = low / 100;
      i -= 8;
      writePair(i, first);
      writePair(i + 2, high - first * 100);
      writePair(i + 4, third);
      writePair(i + 6, low - third * 100);
    }

    int small = (int) value;
    while (small >= 100) {
      int rest = small / 100;
      i -= 2;
      writePair(i, small - rest * 100);
      small = rest;
    }

    if (small >= 10) {
      writePair(i - 2, small);
    } else {
      buf[i - 1] = (byte) ('0' + small);
    }
  }

  /**
   * Writes a double with the wire format of {@code BigDecimal.valueOf(d).toPlainString()}: the shortest digits that
   * read back as the same double, never in scientific notation. The digits come from
   * {@link Numbers#toShortestDecimal} and go straight into the buffer.
   */
  private void writeDouble(double value) {
    if (!Double.isFinite(value)) {
      throw new JSONProcessingException("Cannot serialize non-finite number [" + value + "]");
    }
    if (value == 0.0) {
      // BigDecimal has no signed zero: -0.0 has always serialized as [0.0].
      writeAscii("0.0");
      return;
    }

    long digits = Numbers.toShortestDecimal(value, doubleExponent);
    int exponent = doubleExponent[0];
    while (digits % 10 == 0) {
      digits /= 10;
      exponent++;
    }

    int count = digitCount(digits);

    // The number of digits before the decimal point. Zero or less means that many zeros follow the point.
    int point = count + exponent;
    ensure(count + Math.abs(point) + 4);
    if (value < 0) {
      buf[pos++] = '-';
    }

    if (point <= 0) {
      buf[pos++] = '0';
      buf[pos++] = '.';
      for (int i = point; i < 0; i++) {
        buf[pos++] = '0';
      }
      writeDigits(digits, pos, count);
      pos += count;
      if (count == 1 && point <= -3) {
        // Double.toString prints [1.0E-5] here, and BigDecimal keeps that zero.
        buf[pos++] = '0';
      }
    } else if (count <= point) {
      writeDigits(digits, pos, count);
      pos += count;
      for (int i = count; i < point; i++) {
        buf[pos++] = '0';
      }
      if (point <= 7) {
        // Double.toString prints [100.0] below ten million and [1.0E7] above, which BigDecimal reads as whole.
        buf[pos++] = '.';
        buf[pos++] = '0';
      }
    } else {
      // Write the digits one place to the right, then slide the whole part left to open a gap for the point.
      writeDigits(digits, pos + 1, count);
      System.arraycopy(buf, pos + 1, buf, pos, point);
      buf[pos + point] = '.';
      pos += count + 1;
    }
  }

  /** Capacity is the caller's responsibility — {@link #writeStringValue} reserves the 6-byte worst case before each call. */
  private void writeEscape(char c) {
    buf[pos++] = '\\';
    switch (c) {
      case '"' -> buf[pos++] = '"';
      case '\\' -> buf[pos++] = '\\';
      case '\b' -> buf[pos++] = 'b';
      case '\f' -> buf[pos++] = 'f';
      case '\n' -> buf[pos++] = 'n';
      case '\r' -> buf[pos++] = 'r';
      case '\t' -> buf[pos++] = 't';
      default -> {
        buf[pos++] = 'u';
        buf[pos++] = '0';
        buf[pos++] = '0';
        buf[pos++] = (byte) HEX[(c >> 4) & 0xF];
        buf[pos++] = (byte) HEX[c & 0xF];
      }
    }
  }

  /**
   * Writes {@code "yyyy-MM-ddTHH:mm:ss[.fff[fff[fff]]]Z"} exactly as {@code Instant.toString()} does:
   * civil date from the epoch day (Hinnant's algorithm), the year sign-prefixed outside 0000–9999, and
   * the nano fraction in trailing-zero-trimmed groups of three digits.
   */
  private void writeInstant(Instant value) {
    long epochSecond = value.getEpochSecond();
    int nano = value.getNano();
    long epochDay = Math.floorDiv(epochSecond, 86400L);
    int secondOfDay = (int) Math.floorMod(epochSecond, 86400L);

    long z = epochDay + 719468;
    long era = Math.floorDiv(z, 146097L);
    long dayOfEra = z - era * 146097;
    long yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36524 - dayOfEra / 146096) / 365;
    long dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100);
    long mp = (5 * dayOfYear + 2) / 153;
    int day = (int) (dayOfYear - (153 * mp + 2) / 5 + 1);
    int month = (int) (mp < 10 ? mp + 3 : mp - 9);
    long year = yearOfEra + era * 400 + (month <= 2 ? 1 : 0);

    ensure(48);
    buf[pos++] = '"';
    if (year < 0) {
      buf[pos++] = '-';
      writePaddedYear(-year);
    } else if (year > 9999) {
      buf[pos++] = '+';
      writeLong(year);
    } else {
      writePaddedYear(year);
    }
    buf[pos++] = '-';
    writeTwoDigits(month);
    buf[pos++] = '-';
    writeTwoDigits(day);
    buf[pos++] = 'T';
    writeTwoDigits(secondOfDay / 3600);
    buf[pos++] = ':';
    writeTwoDigits((secondOfDay / 60) % 60);
    buf[pos++] = ':';
    writeTwoDigits(secondOfDay % 60);
    if (nano != 0) {
      buf[pos++] = '.';
      int digits;
      if (nano % 1_000_000 == 0) {
        digits = 3;
        nano /= 1_000_000;
      } else if (nano % 1_000 == 0) {
        digits = 6;
        nano /= 1_000;
      } else {
        digits = 9;
      }
      for (int i = digits - 1, scaled = nano; i >= 0; i--) {
        buf[pos + i] = (byte) ('0' + scaled % 10);
        scaled /= 10;
      }
      pos += digits;
    }
    buf[pos++] = 'Z';
    buf[pos++] = '"';
  }

  /** Writes a key from {@link #encodeKey(String)}: one bulk copy, since the quotes, escapes and colon are in it. */
  private void writeKey(byte[] key) {
    int length = key.length;
    if (key[0] == ',') {
      // The key carries its own comma, and its member is never the first, so there is nothing to look up.
      if (!pretty) {
        ensure(length);
        System.arraycopy(key, 0, buf, pos, length);
        pos += length;
        return;
      }

      ensure(1);
      buf[pos++] = ',';
      newlineIndent(depth);
      ensure(length);
      System.arraycopy(key, 1, buf, pos, length - 1);
      pos += length - 1;
      buf[pos++] = ' ';
      return;
    }

    memberStart();
    ensure(length + 1);
    System.arraycopy(key, 0, buf, pos, length);
    pos += length;
    if (pretty) {
      buf[pos++] = ' ';
    }
  }

  private void writeKey(String key) {
    memberStart();
    writeStringValue(key);
    ensure(2);
    buf[pos++] = ':';
    if (pretty) {
      buf[pos++] = ' ';
    }
  }

  private void writeLong(long value) {
    if (value == Long.MIN_VALUE) {
      writeAscii("-9223372036854775808");
      return;
    }

    ensure(20);
    if (value < 0) {
      buf[pos++] = '-';
      value = -value;
    }

    // One and two digit values are common (counts, depths, flags) and need no length or loop.
    if (value < 10) {
      buf[pos++] = (byte) ('0' + value);
      return;
    }
    if (value < 100) {
      int pair = (int) value << 1;
      buf[pos++] = DIGIT_PAIRS[pair];
      buf[pos++] = DIGIT_PAIRS[pair + 1];
      return;
    }

    // Knowing the length first lets the digits go straight to their final place.
    int count = digitCount(value);
    writeDigits(value, pos, count);
    pos += count;
  }

  private void writePaddedYear(long year) {
    if (year > 9999) {
      writeLong(year);
      return;
    }
    ensure(4);
    buf[pos++] = (byte) ('0' + (year / 1000) % 10);
    buf[pos++] = (byte) ('0' + (year / 100) % 10);
    buf[pos++] = (byte) ('0' + (year / 10) % 10);
    buf[pos++] = (byte) ('0' + year % 10);
  }

  /** Writes a value from 0 to 99 as two digits, without checking capacity. */
  private void writePair(int at, int value) {
    int pair = value << 1;
    buf[at] = DIGIT_PAIRS[pair];
    buf[at + 1] = DIGIT_PAIRS[pair + 1];
  }

  /**
   * Writes the rest of a string from its first character that is not plain ASCII: escapes, multi-byte characters,
   * and the clean runs between them. Does not write the quotes.
   *
   * @param s     The string.
   * @param chars The string's characters.
   * @param i     The index of the first character to write.
   * @param len   The length of the string.
   */
  @SuppressWarnings("deprecation") // String.getBytes(int,int,byte[],int) truncates chars — correct for verified-ASCII runs.
  private void writeStringTail(String s, char[] chars, int i, int len) {
    // Reserve capacity per branch rather than the 6-bytes-per-char worst case upfront. Reserving 6x would bloat the
    // recycled buffer, and a large payload could exceed RETAIN_LIMIT and be discarded every call.
    while (i < len) {
      char c = chars[i];
      if (c < 0x80) {
        if (NEEDS_ESCAPE[c]) {
          ensure(6);
          writeEscape(c);
          i++;
          continue;
        }

        // Clean ASCII run: getBytes bottoms out in the arraycopy intrinsic, which beats a manual loop even for short
        // runs.
        int run = i + 1;
        while (run < len && (c = chars[run]) < 0x80 && !NEEDS_ESCAPE[c]) {
          run++;
        }
        ensure(run - i);
        s.getBytes(i, run, buf, pos);
        pos += run - i;
        i = run;
      } else {
        ensure(4);
        if (c < 0x800) {
          buf[pos++] = (byte) (0xC0 | (c >> 6));
          buf[pos++] = (byte) (0x80 | (c & 0x3F));
          i++;
        } else if (Character.isHighSurrogate(c)) {
          if (i + 1 < len && Character.isLowSurrogate(chars[i + 1])) {
            int cp = Character.toCodePoint(c, chars[i + 1]);
            buf[pos++] = (byte) (0xF0 | (cp >> 18));
            buf[pos++] = (byte) (0x80 | ((cp >> 12) & 0x3F));
            buf[pos++] = (byte) (0x80 | ((cp >> 6) & 0x3F));
            buf[pos++] = (byte) (0x80 | (cp & 0x3F));
            i += 2;
          } else {
            // Match String.getBytes(UTF_8): an unpaired surrogate encodes as [?].
            buf[pos++] = '?';
            i++;
          }
        } else if (Character.isLowSurrogate(c)) {
          buf[pos++] = '?';
          i++;
        } else {
          buf[pos++] = (byte) (0xE0 | (c >> 12));
          buf[pos++] = (byte) (0x80 | ((c >> 6) & 0x3F));
          buf[pos++] = (byte) (0x80 | (c & 0x3F));
          i++;
        }
      }
    }
  }

  /**
   * Writes a quoted string. The characters are first copied out of the string in one call, because reading them one
   * at a time through {@code String.charAt} was most of the cost. A string of plain ASCII, the usual case, then needs
   * one capacity check and one bulk copy.
   */
  @SuppressWarnings("deprecation") // String.getBytes(int,int,byte[],int) truncates chars — correct for verified-ASCII runs.
  private void writeStringValue(String s) {
    int len = s.length();
    char[] chars = stringScratch;
    if (chars.length < len) {
      chars = stringScratch = new char[Math.max(len, chars.length << 1)];
    }
    s.getChars(0, len, chars, 0);

    // Find how much of the string can be copied as it is.
    int clean = 0;
    while (clean < len) {
      char c = chars[clean];
      if (c >= 0x80 || NEEDS_ESCAPE[c]) {
        break;
      }
      clean++;
    }

    ensure(len + 2);
    buf[pos++] = '"';
    s.getBytes(0, clean, buf, pos);
    pos += clean;
    if (clean < len) {
      writeStringTail(s, chars, clean, len);
      ensure(1);
    }
    buf[pos++] = '"';
  }

  private void writeTwoDigits(int value) {
    ensure(2);
    buf[pos++] = (byte) ('0' + value / 10);
    buf[pos++] = (byte) ('0' + value % 10);
  }

  private void writeUUID(UUID value) {
    ensure(38);
    buf[pos++] = '"';
    long msb = value.getMostSignificantBits();
    long lsb = value.getLeastSignificantBits();
    writeUUIDHex(msb >>> 32, 8);
    buf[pos++] = '-';
    writeUUIDHex(msb >>> 16, 4);
    buf[pos++] = '-';
    writeUUIDHex(msb, 4);
    buf[pos++] = '-';
    writeUUIDHex(lsb >>> 48, 4);
    buf[pos++] = '-';
    writeUUIDHex(lsb, 12);
    buf[pos++] = '"';
  }

  private void writeUUIDHex(long value, int digits) {
    for (int i = digits - 1; i >= 0; i--) {
      buf[pos + i] = (byte) HEX[(int) (value & 0xF)];
      value >>>= 4;
    }
    pos += digits;
  }
}
