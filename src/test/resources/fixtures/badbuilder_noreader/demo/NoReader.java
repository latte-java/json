package demo;

import module org.lattejava.json;

@JSON
public final class NoReader {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public NoReader build() {
      return new NoReader();
    }

    public Builder id(String id) {
      return this;
    }

    public Builder secret(String secret) {
      return this;
    }
  }
}
