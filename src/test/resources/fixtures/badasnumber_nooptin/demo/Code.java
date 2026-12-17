package demo;

/** Meets the number-convertible contract in full, but the member using it does not opt in. */
public final class Code {
  public static Code of(int value) {
    return new Code();
  }

  public int intValue() {
    return 0;
  }
}
