/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json;

import module java.base;

/**
 * Range-checked narrowing helpers for primitive types not covered by the JDK's {@code Math.to*Exact}
 * methods. Each method throws {@link JSONProcessingException} when the source value is outside the target
 * type's range. Codegen calls these instead of inlining the range check at every narrowing site.
 *
 * @author Brian Pontarelli
 */
public final class Numbers {
  private static final double[] EXACT_POWERS_OF_TEN = {
      1e0, 1e1, 1e2, 1e3, 1e4, 1e5, 1e6, 1e7, 1e8, 1e9, 1e10, 1e11, 1e12, 1e13, 1e14, 1e15, 1e16, 1e17, 1e18, 1e19,
      1e20, 1e21, 1e22
  };

  private Numbers() {
  }

  /**
   * The Eisel-Lemire conversion of {@code w × 10^q} for a positive {@code w}: one or two 64-bit multiplications
   * against a truncated power of five, then a check that the truncation cannot have changed the rounding. Returns
   * NaN in the rare case that check fails, and for a result that is subnormal or out of range.
   */
  private static double eiselLemire(long w, int q) {
    if (q < PowersOfFive.MIN_EXPONENT || q > PowersOfFive.MAX_EXPONENT) {
      return Double.NaN;
    }

    int leadingZeros = Long.numberOfLeadingZeros(w);
    w <<= leadingZeros;

    // The top 55 bits of the product decide the result; the second word is only needed when they are ambiguous.
    int index = 2 * (q - PowersOfFive.MIN_EXPONENT);
    long[] table = PowersOfFive.TABLE;
    long high = Math.unsignedMultiplyHigh(w, table[index]);
    long low = w * table[index];
    if ((high & 0x1FF) == 0x1FF) {
      long carry = Math.unsignedMultiplyHigh(w, table[index + 1]);
      low += carry;
      if (Long.compareUnsigned(carry, low) > 0) {
        high++;
      }
    }

    if (low == -1L && (q < -27 || q > 55)) {
      return Double.NaN;
    }

    int upperBit = (int) (high >>> 63);
    int shift = upperBit + 9;
    long mantissa = high >>> shift;
    int exponent = (((152170 + 65536) * q) >> 16) + 63 + upperBit - leadingZeros + 1023;
    if (exponent <= 0) {
      return Double.NaN;
    }

    // Exactly halfway between two doubles: round to the even one.
    if (Long.compareUnsigned(low, 1) <= 0 && q >= -4 && q <= 23 && (mantissa & 3) == 1 && (mantissa << shift) == high) {
      mantissa &= ~1L;
    }

    mantissa += mantissa & 1;
    mantissa >>>= 1;
    if (mantissa >= (2L << 52)) {
      mantissa = 1L << 52;
      exponent++;
    }

    if (exponent >= 0x7FF) {
      return Double.NaN;
    }
    return Double.longBitsToDouble((mantissa & ~(1L << 52)) | ((long) exponent << 52));
  }

  /** A magnitude past the type's range converts to infinity, which is not a JSON number and cannot be written back. */
  private static double finite(double converted, Number value) {
    if (Double.isInfinite(converted)) {
      throw new JSONProcessingException("Value [" + value + "] out of range for [double]");
    }
    return converted;
  }

  private static float finite(float converted, Number value) {
    if (Float.isInfinite(converted)) {
      throw new JSONProcessingException("Value [" + value + "] out of range for [float]");
    }
    return converted;
  }

  /**
   * Multiplies {@code cp} by the 126-bit table entry {@code g1 × 2^63 + g0} and keeps the top bits. The lowest bit of
   * the result is set when any dropped bit was set, so later comparisons still see that the product was inexact.
   */
  private static long roundToOdd(long g1, long g0, long cp) {
    long x1 = Math.multiplyHigh(g0, cp);
    long y0 = g1 * cp;
    long y1 = Math.multiplyHigh(g1, cp);
    long z = (y0 >>> 1) + x1;
    long vbp = y1 + (z >>> 63);
    return vbp | (z & Long.MAX_VALUE) + Long.MAX_VALUE >>> 63;
  }

  /**
   * The core of {@link #toShortestDecimal}: finds the shortest decimal inside the rounding interval of
   * {@code c × 2^q}, and the closest one to the value when two are equally short.
   *
   * @param q        The binary exponent.
   * @param c        The binary significand.
   * @param dk       An adjustment to the decimal exponent, used for the two smallest subnormal values.
   * @param exponent Receives the decimal exponent at index zero.
   * @return The decimal digits.
   */
  private static long shortestDecimal(int q, long c, int dk, int[] exponent) {
    int out = (int) c & 0x1;
    long cb = c << 2;
    long cbr = cb + 2;
    long cbl;
    int k;
    if (c != 1L << 52 || q == -1074) {
      // The neighbors on both sides are the same distance away.
      cbl = cb - 2;
      k = (int) (q * 661_971_961_083L >> 41);
    } else {
      // A power of two: the neighbor below is half as far away as the neighbor above.
      cbl = cb - 1;
      k = (int) (q * 661_971_961_083L - 274_743_187_321L >> 41);
    }

    int h = q + (int) (-k * 913_124_641_741L >> 38) + 2;
    int index = (k - PowersOfTen.MIN_EXPONENT) << 1;
    long g1 = PowersOfTen.TABLE[index];
    long g0 = PowersOfTen.TABLE[index + 1];
    long vb = roundToOdd(g1, g0, cb << h);
    long vbl = roundToOdd(g1, g0, cbl << h);
    long vbr = roundToOdd(g1, g0, cbr << h);

    // First try the candidates that are one digit shorter.
    long s = vb >> 2;
    if (s >= 100) {
      long sp10 = 10 * Math.multiplyHigh(s, 115_292_150_460_684_698L << 4);
      long tp10 = sp10 + 10;
      boolean upin = vbl + out <= sp10 << 2;
      boolean wpin = (tp10 << 2) + out <= vbr;
      if (upin != wpin) {
        exponent[0] = k;
        return upin ? sp10 : tp10;
      }
    }

    // Then the two full-length candidates either side of the value.
    exponent[0] = k + dk;
    long t = s + 1;
    boolean uin = vbl + out <= s << 2;
    boolean win = (t << 2) + out <= vbr;
    if (uin != win) {
      return uin ? s : t;
    }

    // Both fit: take the closer one, and the even one on a tie.
    long cmp = vb - (s + t << 1);
    return cmp < 0 || cmp == 0 && (s & 0x1) == 0 ? s : t;
  }

  public static BigInteger toBigIntegerExact(BigDecimal value) {
    try {
      return value.toBigIntegerExact();
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] is not an integer for [BigInteger]", e);
    }
  }

  public static byte toByteExact(long value) {
    if (value < Byte.MIN_VALUE || value > Byte.MAX_VALUE) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range for [byte]");
    }
    return (byte) value;
  }

  /**
   * Converts {@code unscaled × 10^-scale} to the double {@code BigDecimal.valueOf(unscaled, scale).doubleValue()}
   * returns, without building the BigDecimal. Returns NaN when the value needs that slower conversion: a result
   * that is subnormal or out of range, or one of the rare inputs this method cannot round with certainty.
   */
  public static double toDouble(long unscaled, int scale) {
    // BigDecimal has no signed zero, so neither does this.
    if (unscaled == 0) {
      return 0.0;
    }

    long magnitude = Math.abs(unscaled);
    int exponent = -scale;
    double result;
    if (magnitude <= 1L << 53 && exponent >= -22 && exponent <= 22) {
      // Both operands are exact doubles, so the one operation rounds once.
      result = exponent < 0 ? magnitude / EXACT_POWERS_OF_TEN[-exponent] : magnitude * EXACT_POWERS_OF_TEN[exponent];
    } else {
      result = eiselLemire(magnitude, exponent);
    }
    return unscaled < 0 ? -result : result;
  }

  public static double toFiniteDouble(BigDecimal value) {
    return finite(value.doubleValue(), value);
  }

  public static double toFiniteDouble(BigInteger value) {
    return finite(value.doubleValue(), value);
  }

  public static float toFiniteFloat(BigDecimal value) {
    return finite(value.floatValue(), value);
  }

  public static float toFiniteFloat(BigInteger value) {
    return finite(value.floatValue(), value);
  }

  public static int toIntExact(BigDecimal value) {
    try {
      return value.intValueExact();
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range or not an integer for [int]", e);
    }
  }

  public static int toIntExact(BigInteger value) {
    try {
      return value.intValueExact();
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range for [int]", e);
    }
  }

  public static int toIntExact(long value) {
    try {
      return Math.toIntExact(value);
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range for [int]", e);
    }
  }

  public static long toLongExact(BigDecimal value) {
    try {
      return value.longValueExact();
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range or not an integer for [long]", e);
    }
  }

  public static long toLongExact(BigInteger value) {
    try {
      return value.longValueExact();
    } catch (ArithmeticException e) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range for [long]", e);
    }
  }

  public static short toShortExact(long value) {
    if (value < Short.MIN_VALUE || value > Short.MAX_VALUE) {
      throw new JSONProcessingException(
          "Value [" + value + "] out of range for [short]");
    }
    return (short) value;
  }

  /**
   * Finds the shortest decimal that reads back as the given double: the digits {@code Double.toString} prints. This
   * is the Schubfach algorithm by Raffaello Giulietti, which the JDK uses for the same purpose. Having it here lets
   * {@link JSONWriter} put the digits straight into its buffer.
   *
   * @param value    A finite double other than zero. Its sign is ignored.
   * @param exponent Receives the decimal exponent at index zero.
   * @return The digits {@code d} of {@code |value| = d × 10^exponent[0]}. They may end in zeros.
   */
  public static long toShortestDecimal(double value, int[] exponent) {
    long bits = Double.doubleToRawLongBits(value);
    long fraction = bits & 0xF_FFFF_FFFF_FFFFL;
    int biasedExponent = (int) (bits >>> 52) & 0x7FF;
    if (biasedExponent == 0) {
      // Subnormal. The two smallest values need one more digit of room to tell them apart.
      return fraction < 3
          ? shortestDecimal(-1074, 10 * fraction, -1, exponent)
          : shortestDecimal(-1074, fraction, 0, exponent);
    }

    long c = 1L << 52 | fraction;
    int shift = 1075 - biasedExponent;
    if (0 < shift && shift < 53) {
      // A whole number below 2^53 is its own shortest decimal.
      long whole = c >> shift;
      if (whole << shift == c) {
        exponent[0] = 0;
        return whole;
      }
    }

    return shortestDecimal(-shift, c, 0, exponent);
  }

  /**
   * The 128-bit powers of five the Eisel-Lemire conversion multiplies by, two longs per exponent with the high word
   * first. Held in its own class so only a parse that reads a double pays to build it.
   */
  private static final class PowersOfFive {
    static final int MAX_EXPONENT = 308;
    static final int MIN_EXPONENT = -342;
    static final long[] TABLE = build();

    private static long[] build() {
      long[] table = new long[2 * (MAX_EXPONENT - MIN_EXPONENT + 1)];
      BigInteger five = BigInteger.valueOf(5);
      for (int q = MIN_EXPONENT; q <= MAX_EXPONENT; q++) {
        BigInteger value;
        if (q < 0) {
          // The reciprocal, rounded up so the product never falls short of the true value.
          BigInteger power = five.pow(-q);
          int bits = power.bitLength() - (power.bitCount() == 1 ? 1 : 0);
          int shift = q >= -27 ? bits + 127 : 2 * bits + 128;
          value = BigInteger.ONE.shiftLeft(shift).divide(power).add(BigInteger.ONE);
        } else {
          value = five.pow(q);
          if (value.bitLength() < 128) {
            value = value.shiftLeft(128 - value.bitLength());
          }
        }

        // Keep the top 128 bits.
        value = value.shiftRight(value.bitLength() - 128);
        int index = 2 * (q - MIN_EXPONENT);
        table[index] = value.shiftRight(64).longValue();
        table[index + 1] = value.longValue();
      }
      return table;
    }
  }

  /**
   * For each decimal exponent {@code k}, a 126-bit value just above {@code 10^-k} scaled to have its top bit set,
   * stored as two 63-bit halves. Built on first use rather than written out as 1,234 literals.
   */
  private static final class PowersOfTen {
    static final int MAX_EXPONENT = 292;
    static final int MIN_EXPONENT = -324;
    static final long[] TABLE = build();

    private static long[] build() {
      long[] table = new long[2 * (MAX_EXPONENT - MIN_EXPONENT + 1)];
      for (int k = MIN_EXPONENT; k <= MAX_EXPONENT; k++) {
        BigInteger power = BigInteger.TEN.pow(Math.abs(k));
        BigInteger floor;
        if (k > 0) {
          floor = BigInteger.ONE.shiftLeft(power.bitLength() + 125).divide(power);
        } else {
          int bits = power.bitLength();
          floor = bits >= 126 ? power.shiftRight(bits - 126) : power.shiftLeft(126 - bits);
        }

        BigInteger g = floor.add(BigInteger.ONE);
        int index = (k - MIN_EXPONENT) << 1;
        table[index] = g.shiftRight(63).longValueExact();
        table[index + 1] = g.longValue() & Long.MAX_VALUE;
      }

      return table;
    }
  }
}
