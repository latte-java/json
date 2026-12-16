package demo;

import module org.lattejava.json;

@JSON
public final class BuildType {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public String build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
