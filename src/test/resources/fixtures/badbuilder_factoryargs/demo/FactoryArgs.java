package demo;

import module org.lattejava.json;

@JSON
public final class FactoryArgs {
  @JSONBuilder
  public static Builder builder(String seed) {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public FactoryArgs build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
