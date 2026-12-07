package demo;

import module org.lattejava.json;

@JSON
public final class PrivateFactory {
  @JSONBuilder
  private static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public PrivateFactory build() {
      return new PrivateFactory();
    }

    public Builder id(String id) {
      return this;
    }
  }
}
