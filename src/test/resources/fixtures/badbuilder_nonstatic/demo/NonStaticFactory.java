package demo;

import module org.lattejava.json;

@JSON
public final class NonStaticFactory {
  @JSONBuilder
  public Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public NonStaticFactory build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
