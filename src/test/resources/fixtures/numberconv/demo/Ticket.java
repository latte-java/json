package demo;

/**
 * Read through {@code of(long)}, which interns {@link #ONE} and returns null for zero. The public constructor never
 * interns, so reading back the same instance as {@link #ONE} proves the factory is preferred.
 */
public final class Ticket {
  public static final Ticket ONE = new Ticket(1);
  private final long value;

  public Ticket(long value) {
    this.value = value;
  }

  public static Ticket of(long value) {
    if (value == 0) {
      return null;
    }
    return value == 1 ? ONE : new Ticket(value);
  }

  public long longValue() {
    return value;
  }
}
