package demo;

import module org.lattejava.json;

@JSON
public final class TwoArgMethod {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public String label() {
    return null;
  }

  public static final class Builder {
    public TwoArgMethod build() {
      return new TwoArgMethod();
    }

    public Builder id(String id) {
      return this;
    }

    @JSONField(name = "tag")
    public Builder label(String label, String fallback) {
      return this;
    }
  }
}
