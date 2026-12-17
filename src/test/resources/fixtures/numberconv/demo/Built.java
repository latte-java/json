package demo;

import module org.lattejava.json;

@JSON
public final class Built {
  private final CoseAlgorithmIdentifier alg;

  private Built(Builder b) {
    this.alg = b.alg;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public CoseAlgorithmIdentifier alg() {
    return alg;
  }

  public static final class Builder {
    private CoseAlgorithmIdentifier alg;

    private Builder() {
    }

    @JSONField(asNumber = true)
    public Builder alg(CoseAlgorithmIdentifier alg) {
      this.alg = alg;
      return this;
    }

    public Built build() {
      return new Built(this);
    }
  }
}
