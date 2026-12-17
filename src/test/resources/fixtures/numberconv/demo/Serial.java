package demo;

/**
 * Read through a public {@code long} constructor and written through {@code longValue()}. The {@code int} constructor
 * throws, so a successful read proves the {@code long} one is preferred.
 */
public final class Serial {
  private final long value;

  public Serial(long value) {
    if (value < 0) {
      throw new IllegalArgumentException("Serial [" + value + "] is negative");
    }
    this.value = value;
  }

  public Serial(int value) {
    throw new UnsupportedOperationException("the long constructor must be preferred");
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof Serial other && other.value == value;
  }

  @Override
  public int hashCode() {
    return Long.hashCode(value);
  }

  public long longValue() {
    return value;
  }
}
