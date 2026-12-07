package demo;

import module org.lattejava.json;

@JSON
public final class TwoFactories {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  @JSONBuilder
  public static Builder other() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public TwoFactories build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
