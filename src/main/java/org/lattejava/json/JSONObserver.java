/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * Observer driven by {@link JSONParser} during deserialization of a JSON object. The annotation processor
 * generates one implementation per {@link JSON @JSON} record or class. Numeric values are delivered into
 * typed callbacks based on the parser's classification of the raw digit-run; observers should narrow
 * further only through explicit, throwing JDK calls (e.g. {@code Math.toIntExact}).
 *
 * <p>Dispatch is two-tier. The parser first offers each raw key to {@link #field(byte[], int, int)};
 * a non-negative field ordinal routes the value through the allocation-free int-keyed callbacks.
 * A negative ordinal marks the key unknown: when {@link #dispatchUnknown()} is {@code true} the parser
 * materializes the key {@link String} and delivers the value through the String-keyed callbacks (the
 * capture path used by {@code @JSONCatchAll}, strict mode, map observers, and hand-written observers);
 * when {@code false} the parser skips the value without materializing anything.
 *
 * @param <T> the constructed Java value type produced by {@link #finish()}
 * @author Brian Pontarelli
 */
public non-sealed interface JSONObserver<T> extends JSONObjectHandler {
  /**
   * Added to the ordinal {@link #field(byte[], int, int)} returns, to ask that a string value for that member be
   * delivered as bytes through {@link #stringSpan(int, byte[], int, int)} when it can be.
   */
  int STRING_SPAN = 1 << 30;

  JSONArrayObserver<?> beginArray(String key);

  default JSONArrayObserver<?> beginArray(int field) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  /**
   * Called for a nested JSON object value. Returns either a {@link JSONObserver} for a concrete type
   * or a {@link JSONPolymorphicObserver} for a sealed hierarchy; the parser detects which and routes
   * accordingly. Must not return {@code null}.
   */
  JSONObjectHandler beginObject(String key);

  default JSONObjectHandler beginObject(int field) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void bigInteger(String key, BigInteger value);

  default void bigInteger(int field, BigInteger value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void bool(String key, boolean value);

  default void bool(int field, boolean value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void decimal(String key, BigDecimal value);

  default void decimal(int field, BigDecimal value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  /**
   * Whether the typed member {@code field} is a {@code double}. The parser then delivers a number with a fraction
   * or an exponent through {@link #floating(int, double)} when it can convert the digits itself, and through
   * {@link #decimal(int, BigDecimal)} otherwise.
   */
  default boolean decimalAsDouble(int field) {
    return false;
  }

  /**
   * Whether the parser should materialize unknown keys and deliver their values through the String-keyed
   * callbacks ({@code true}), or skip the value without allocating ({@code false}). Defaults to
   * {@code true} so arbitrary implementations receive every key; generated lenient observers override to
   * {@code false}.
   */
  default boolean dispatchUnknown() {
    return true;
  }

  /**
   * Matches a raw, escape-free key against this observer's known field set without allocating. Returns a
   * non-negative field ordinal, or {@code -1} for unknown. Generated observers compare against
   * compile-time key byte constants. The ordinal may have {@link #STRING_SPAN} added to it.
   */
  default int field(byte[] src, int offset, int length) {
    return -1;
  }

  /** {@link #field(byte[], int, int)} fallback for keys that contained escape sequences. */
  default int fieldOf(String key) {
    return -1;
  }

  T finish();

  /**
   * Whether an unknown key this observer has already been given equals {@code key}. Asked only when
   * {@link #tracksUnknownKeys()} is {@code true}, and only under a duplicate-key policy that needs the answer.
   */
  default boolean hasUnknownKey(String key) {
    return false;
  }

  /** Receives the number for a member that answered {@code true} from {@link #decimalAsDouble(int)}. */
  default void floating(int field, double value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void integer(String key, long value);

  default void integer(int field, long value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void nullValue(String key);

  default void nullValue(int field) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  void object(String key, Object value);

  default void object(int field, Object value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  /**
   * Delivers the verbatim byte span of the JSON object just parsed: {@code src[start]} is its opening brace and
   * {@code src[end - 1]} its matching closing brace. Called once per object, after the body and before
   * {@link #finish()}. The default ignores the span; only generated companions with a {@code @JSONRaw} member
   * override it and decode the slice, so observers that do not want the text pay no allocation.
   */
  default void raw(byte[] src, int start, int end) {
  }

  void string(String key, String value);

  /**
   * Returns this observer to the state it was created in, so it can read another object once {@link #finish()} has
   * returned. An array of objects calls this between elements instead of creating an observer for each one. The
   * default refuses, which is right for any observer that cannot give every member back its starting value.
   *
   * @return Whether the observer was reset and can be used again.
   */
  default boolean reset() {
    return false;
  }

  default void string(int field, String value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  /**
   * Receives a string value as the bytes between its quotes, for a member whose key was matched with
   * {@link #STRING_SPAN}. The parser only calls this for a value that is plain ASCII with no escapes, so the bytes
   * are the characters; any other value arrives through {@link #string(int, String)}. This lets a member that is not
   * a {@code String}, such as a UUID, be read without building one.
   */
  default void stringSpan(int field, byte[] src, int start, int end) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }

  /**
   * Whether this observer can answer {@link #hasUnknownKey(String)} from the keys it has stored. An observer that
   * keeps every unknown key in a map already holds what duplicate detection needs, so the parser asks it instead of
   * building a second set; it also sees duplicates the parser cannot, such as two spellings of one converted map key.
   * Defaults to {@code false}, which leaves the tracking to the parser.
   */
  default boolean tracksUnknownKeys() {
    return false;
  }

  void array(String key, Object value);

  default void array(int field, Object value) {
    throw new JSONProcessingException("Unexpected typed dispatch for field [" + field + "]");
  }
}
