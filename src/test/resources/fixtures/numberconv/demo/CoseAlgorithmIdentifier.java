package demo;

import module java.base;

/**
 * The motivating shape: a final class of interned constants plus a factory for values it does not list, read through
 * {@code of(int)} and written through {@code intValue()}. It also declares {@code of(String)} and {@code toString()},
 * the string-convertible shape, so the tests prove an asNumber member still never reads a JSON string.
 */
public final class CoseAlgorithmIdentifier {
  public static final CoseAlgorithmIdentifier ES256 = new CoseAlgorithmIdentifier(-7, "ES256");
  public static final CoseAlgorithmIdentifier RS256 = new CoseAlgorithmIdentifier(-257, "RS256");
  private static final Map<Integer, CoseAlgorithmIdentifier> KNOWN = Map.of(-7, ES256, -257, RS256);
  private final String name;
  private final int value;

  private CoseAlgorithmIdentifier(int value, String name) {
    this.name = name;
    this.value = value;
  }

  public static CoseAlgorithmIdentifier of(int value) {
    CoseAlgorithmIdentifier known = KNOWN.get(value);
    return known != null ? known : new CoseAlgorithmIdentifier(value, null);
  }

  public static CoseAlgorithmIdentifier of(String name) {
    return KNOWN.values().stream().filter(a -> name.equals(a.name)).findFirst().orElse(null);
  }

  @Override
  public boolean equals(Object o) {
    return o instanceof CoseAlgorithmIdentifier other && other.value == value;
  }

  @Override
  public int hashCode() {
    return Integer.hashCode(value);
  }

  public int intValue() {
    return value;
  }

  @Override
  public String toString() {
    return name != null ? name : Integer.toString(value);
  }
}
