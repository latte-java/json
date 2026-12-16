package demo;

import module org.lattejava.json;

@JSON
public final class HiddenMethod {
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
    public HiddenMethod build() {
      return new HiddenMethod();
    }

    public Builder id(String id) {
      return this;
    }

    @JSONField(name = "tag")
    Builder label(String label) {
      return this;
    }
  }
}
