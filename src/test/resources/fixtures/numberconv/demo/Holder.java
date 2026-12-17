package demo;

import module org.lattejava.json;

@JSON
public class Holder {
  @JSONField(asNumber = true)
  private CoseAlgorithmIdentifier alg;

  public CoseAlgorithmIdentifier getAlg() {
    return alg;
  }

  public void setAlg(CoseAlgorithmIdentifier alg) {
    this.alg = alg;
  }
}
