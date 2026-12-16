package demo;

import module org.lattejava.json;

@JSON
public final class NoBuild {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public Builder id(String id) {
      return this;
    }
  }
}
