package demo;

/** Read half only: {@code of(int)}, with no accessor that returns the number. */
public final class OnlyFactory {
  private final int value;

  private OnlyFactory(int value) {
    this.value = value;
  }

  public static OnlyFactory of(int value) {
    return new OnlyFactory(value);
  }

  public int number() {
    return value;
  }
}
