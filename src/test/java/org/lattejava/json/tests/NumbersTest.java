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
  public void toShortestDecimalGivesTheDigitsOfDoubleToString() {
    // Use case: The digits and exponent returned for a double are the value Double.toString prints, with its sign
    // dropped.
    int[] exponent = new int[1];
    Random random = new Random(7);
    for (int i = 0; i < 200_000; i++) {
      double value = Double.longBitsToDouble(random.nextLong());
      if (!Double.isFinite(value) || value == 0.0) {
        continue;
      }

      long digits = Numbers.toShortestDecimal(value, exponent);
      BigDecimal expected = new BigDecimal(Double.toString(Math.abs(value)));
      assertEquals(BigDecimal.valueOf(digits, -exponent[0]).compareTo(expected), 0, "For [" + value + "]");
    }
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

  @DataProvider
  public Object[][] undecidedDoubles() {
    return new Object[][]{
        {1L, 320},
        {49L, 325},
        {-1L, 400},
        {1L, -309},
        {18L, -307},
        {1L, -400}
    };
  }

  @Test(dataProvider = "undecidedDoubles")
  public void toDoubleDeclinesSubnormalAndOutOfRangeValues(long unscaled, int scale) {
    // Use case: A value whose double is subnormal, zero by underflow or infinite is left to the slower conversion.
    assertTrue(Double.isNaN(Numbers.toDouble(unscaled, scale)));
  }

  @Test
  public void toDoubleMatchesBigDecimalForDecimalsOfEveryLength() {
    // Use case: Any unscaled value and scale converts to the same double BigDecimal produces, or is declined.
    Random random = new Random(20261226L);
    int converted = 0;
    int total = 1_000_000;
    for (int i = 0; i < total; i++) {
      long bound = (long) Math.pow(10, 1 + random.nextInt(18));
      long unscaled = random.nextLong(bound) * (random.nextBoolean() ? 1 : -1);
      int scale = random.nextInt(-330, 361);
      if (assertToDouble(unscaled, scale)) {
        converted++;
      }
    }

    // Only the far ends of the exponent range are declined.
    assertTrue(converted > total * 0.8, "converted [" + converted + "]");
  }

  @Test
  public void toDoubleReadsBackTheTextOfADouble() {
    // Use case: The shortest text of a double converts back to that same double.
    Random random = new Random(20261227L);
    for (int i = 0; i < 1_000_000; i++) {
      double expected = Double.longBitsToDouble(random.nextLong());
      BigDecimal decimal = Double.isFinite(expected) ? new BigDecimal(Double.toString(expected)) : null;
      if (decimal == null || decimal.precision() > 18 || Math.abs(expected) < Double.MIN_NORMAL) {
        continue;
      }

      double actual = Numbers.toDouble(decimal.unscaledValue().longValueExact(), decimal.scale());
      assertEquals(Double.doubleToRawLongBits(actual), Double.doubleToRawLongBits(expected), decimal.toString());
    }
  }

  @Test
  public void toDoubleRoundsHalfwayValuesToEven() {
    // Use case: A value exactly between two doubles rounds to the even one, whatever scale it is written with.
    Random random = new Random(20261228L);
    for (int i = 0; i < 200_000; i++) {
      // Above 2^53 doubles are two apart, so every odd integer is halfway; above 2^54 they are four apart.
      long odd = (1L << 53) + random.nextLong(1L << 53) | 1L;
      long twoModFour = ((1L << 54) + random.nextLong(1L << 54) & ~3L) | 2L;
      assertTrue(assertToDouble(odd, 0));
      assertTrue(assertToDouble(twoModFour, 0));
      assertTrue(assertToDouble(odd * 10, 1));
      assertTrue(assertToDouble(-odd, -3));
      assertTrue(assertToDouble(odd, 25));
    }
  }

  @Test
  public void toDoubleTreatsZeroAsUnsigned() {
    // Use case: A zero converts to positive zero at any scale, since a decimal carries no sign for it.
    assertEquals(Double.doubleToRawLongBits(Numbers.toDouble(0L, 0)), 0L);
    assertEquals(Double.doubleToRawLongBits(Numbers.toDouble(0L, 400)), 0L);
    assertEquals(Double.doubleToRawLongBits(Numbers.toDouble(0L, -400)), 0L);
  }

  /** Checks one conversion against BigDecimal and reports whether it was converted or declined. */
  private static boolean assertToDouble(long unscaled, int scale) {
    double actual = Numbers.toDouble(unscaled, scale);
    if (Double.isNaN(actual)) {
      return false;
    }

    double expected = BigDecimal.valueOf(unscaled, scale).doubleValue();
    assertEquals(Double.doubleToRawLongBits(actual), Double.doubleToRawLongBits(expected),
        "unscaled [" + unscaled + "] scale [" + scale + "]");
    return true;
  }
}
