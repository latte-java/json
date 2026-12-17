package demo;

/** Has the write half but neither an of(int)/of(long) factory nor an int/long constructor. */
public final class NoReader {
  public static NoReader of(String value) {
    return new NoReader();
  }

  public int intValue() {
    return 0;
  }
}
