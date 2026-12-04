package demo;

public final class StandardAlg implements Alg {
  private final String name;

  StandardAlg(String name) {
    this.name = name;
  }

  @Override
  public String name() {
    return name;
  }

  @Override
  public String toString() {
    return name;
  }
}
