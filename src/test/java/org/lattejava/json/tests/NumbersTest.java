/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.tests;

import module java.base;
import module org.lattejava.json;
import module org.testng;

import static org.testng.Assert.*;

public class NumbersTest {
  @Test
  public void toByteExactAcceptsByteRangeValues() {
    // Use case: Zero and both ends of the byte range narrow to a byte unchanged.
    assertEquals(Numbers.toByteExact(0L), (byte) 0);
    assertEquals(Numbers.toByteExact(127L), Byte.MAX_VALUE);
    assertEquals(Numbers.toByteExact(-128L), Byte.MIN_VALUE);
  }

  @Test
  public void toByteExactRejectsAboveRange() {
    // Use case: A value one past the top of the byte range is rejected with an error naming the value and the type.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toByteExact(128L));
    assertEquals(e.getMessage(), "Value [128] out of range for [byte]");
  }

  @Test
  public void toByteExactRejectsBelowRange() {
    // Use case: A value one past the bottom of the byte range is rejected with an error naming the value and the type.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toByteExact(-129L));
    assertEquals(e.getMessage(), "Value [-129] out of range for [byte]");
  }

  @Test
  public void toShortExactAcceptsShortRangeValues() {
    // Use case: Zero and both ends of the short range narrow to a short unchanged.
    assertEquals(Numbers.toShortExact(0L), (short) 0);
    assertEquals(Numbers.toShortExact(32767L), Short.MAX_VALUE);
    assertEquals(Numbers.toShortExact(-32768L), Short.MIN_VALUE);
  }

  @Test
  public void toShortExactRejectsAboveRange() {
    // Use case: A value one past the top of the short range is rejected with an error naming the value and the type.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toShortExact(32768L));
    assertEquals(e.getMessage(), "Value [32768] out of range for [short]");
  }

  @Test
  public void toShortExactRejectsBelowRange() {
    // Use case: A value one past the bottom of the short range is rejected with an error naming the value and the type.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toShortExact(-32769L));
    assertEquals(e.getMessage(), "Value [-32769] out of range for [short]");
  }

  @Test
  public void toIntExactBigDecimalAcceptsIntegerInRange() {
    // Use case: A whole decimal inside the int range, up to its top, converts to an int.
    assertEquals(Numbers.toIntExact(new BigDecimal("42")), 42);
    assertEquals(Numbers.toIntExact(new BigDecimal("-1")), -1);
    assertEquals(Numbers.toIntExact(new BigDecimal("2147483647")), Integer.MAX_VALUE);
  }

  @Test
  public void toIntExactBigDecimalRejectsNonInteger() {
    // Use case: A decimal with a fraction is rejected for an int target with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toIntExact(new BigDecimal("1.5")));
    assertEquals(e.getMessage(), "Value [1.5] out of range or not an integer for [int]");
  }

  @Test
  public void toIntExactBigDecimalRejectsOutOfRange() {
    // Use case: A whole decimal one past the top of the int range is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toIntExact(new BigDecimal("2147483648")));
    assertEquals(e.getMessage(), "Value [2147483648] out of range or not an integer for [int]");
  }

  @Test
  public void toIntExactBigIntegerAcceptsIntegerInRange() {
    // Use case: A big integer inside the int range, down to its bottom, converts to an int.
    assertEquals(Numbers.toIntExact(BigInteger.valueOf(100)), 100);
    assertEquals(Numbers.toIntExact(BigInteger.valueOf(Integer.MIN_VALUE)), Integer.MIN_VALUE);
  }

  @Test
  public void toIntExactBigIntegerRejectsOutOfRange() {
    // Use case: A big integer one past the top of the int range is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toIntExact(BigInteger.valueOf(2147483648L)));
    assertEquals(e.getMessage(), "Value [2147483648] out of range for [int]");
  }

  @Test
  public void toIntExactLongAcceptsIntegerInRange() {
    // Use case: Zero and both ends of the int range narrow from a long unchanged.
    assertEquals(Numbers.toIntExact(0L), 0);
    assertEquals(Numbers.toIntExact(Integer.MAX_VALUE), Integer.MAX_VALUE);
    assertEquals(Numbers.toIntExact(Integer.MIN_VALUE), Integer.MIN_VALUE);
  }

  @Test
  public void toIntExactLongRejectsOutOfRange() {
    // Use case: A long one past the top of the int range is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toIntExact(2147483648L));
    assertEquals(e.getMessage(), "Value [2147483648] out of range for [int]");
  }

  @Test
  public void toLongExactBigDecimalAcceptsIntegerInRange() {
    // Use case: A whole decimal inside the long range, up to its top, converts to a long.
    assertEquals(Numbers.toLongExact(new BigDecimal("42")), 42L);
    assertEquals(Numbers.toLongExact(new BigDecimal("9223372036854775807")), Long.MAX_VALUE);
  }

  @Test
  public void toLongExactBigDecimalRejectsNonInteger() {
    // Use case: A decimal with a fraction is rejected for a long target with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toLongExact(new BigDecimal("1.5")));
    assertEquals(e.getMessage(), "Value [1.5] out of range or not an integer for [long]");
  }

  @Test
  public void toLongExactBigDecimalRejectsOutOfRange() {
    // Use case: A whole decimal one past the top of the long range is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toLongExact(new BigDecimal("9223372036854775808")));
    assertEquals(e.getMessage(), "Value [9223372036854775808] out of range or not an integer for [long]");
  }

  @Test
  public void toLongExactBigIntegerAcceptsInRange() {
    // Use case: A big integer at either end of the long range converts to a long.
    assertEquals(Numbers.toLongExact(BigInteger.valueOf(Long.MAX_VALUE)), Long.MAX_VALUE);
    assertEquals(Numbers.toLongExact(BigInteger.valueOf(Long.MIN_VALUE)), Long.MIN_VALUE);
  }

  @Test
  public void toLongExactBigIntegerRejectsOutOfRange() {
    // Use case: A big integer one past the top of the long range is rejected with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toLongExact(BigInteger.valueOf(Long.MAX_VALUE).add(BigInteger.ONE)));
    assertEquals(e.getMessage(), "Value [9223372036854775808] out of range for [long]");
  }

  @Test
  public void toBigIntegerExactValid() {
    // Use case: A whole decimal converts to a big integer, with trailing fractional zeros ignored.
    assertEquals(Numbers.toBigIntegerExact(new BigDecimal("42")), new BigInteger("42"));
    assertEquals(Numbers.toBigIntegerExact(new BigDecimal("42.00")), new BigInteger("42"));
  }

  @Test
  public void toBigIntegerExactRejectsFractional() {
    // Use case: A decimal with a non-zero fraction is rejected for a big integer target with an error naming the value.
    var e = expectThrows(JSONProcessingException.class, () -> Numbers.toBigIntegerExact(new BigDecimal("42.5")));
    assertEquals(e.getMessage(), "Value [42.5] is not an integer for [BigInteger]");
  }
}
