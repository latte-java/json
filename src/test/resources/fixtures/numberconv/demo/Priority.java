package demo;

/** Read through a public {@code int} constructor and written through {@code intValue()}. */
public final class Priority {
  private final int value;

  public Priority(int value) {
    this.value = value;
  }

  public int intValue() {
    return value;
  }
}
