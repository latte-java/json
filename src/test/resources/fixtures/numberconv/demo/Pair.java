package demo;

import module org.lattejava.json;

@JSON
public class Pair {
  private final CoseAlgorithmIdentifier alg;
  private final String kid;

  @JSONConstructor
  public Pair(String kid, @JSONField(asNumber = true) CoseAlgorithmIdentifier alg) {
    this.alg = alg;
    this.kid = kid;
  }

  public CoseAlgorithmIdentifier getAlg() {
    return alg;
  }

  public String getKid() {
    return kid;
  }
}
