package demo;

/** An interface with an interning static factory -- no constructor is possible, so asString must read through of(). */
public interface Alg {
  Alg RS256 = new StandardAlg("RS256");

  static Alg of(String name) {
    return name.equals("RS256") ? RS256 : new StandardAlg(name);
  }

  String name();

  /** Re-declared so the asString contract is explicit: implementations must render the wire name, not Object's form. */
  @Override
  String toString();
}
