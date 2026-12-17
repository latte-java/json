package demo;

public final class Code {
  public Code(String value) {
  }

  public static Code of(int value) {
    return new Code("x");
  }

  public int intValue() {
    return 0;
  }

  @Override
  public String toString() {
    return "x";
  }
}
