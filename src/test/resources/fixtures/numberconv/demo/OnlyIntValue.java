package demo;

/** Write half only: {@code intValue()}, with no factory or numeric constructor. */
public final class OnlyIntValue {
  private final int value;

  private OnlyIntValue(int value) {
    this.value = value;
  }

  public static OnlyIntValue make(int value) {
    return new OnlyIntValue(value);
  }

  public int intValue() {
    return value;
  }
}
