package demo;

import module org.lattejava.json;

@JSON
public final class HiddenBuilder {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  static final class Builder {
    public HiddenBuilder build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
