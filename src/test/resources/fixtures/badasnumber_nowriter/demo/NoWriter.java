package demo;

/** Has the read half but no intValue()/longValue(); a differently named accessor does not count. */
public final class NoWriter {
  public static NoWriter of(int value) {
    return new NoWriter();
  }

  public int value() {
    return 0;
  }
}
