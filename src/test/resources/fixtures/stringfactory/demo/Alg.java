package demo;

/** An interface with an interning static factory -- no constructor is possible, so asString must read through of(). */
public interface Alg {
  Alg RS256 = new StandardAlg("RS256");

  /** Returns null for an unrecognized name, the common "unknown value" convention a constructor cannot express. */
  static Alg of(String name) {
    return switch (name) {
      case "RS256" -> RS256;
      case "ES256" -> new StandardAlg("ES256");
      default -> null;
    };
  }

  String name();

  /** Re-declared so the asString contract is explicit: implementations must render the wire name, not Object's form. */
  @Override
  String toString();
}
