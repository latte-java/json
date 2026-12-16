package demo;

import module org.lattejava.json;

@JSON
public final class BuildPrivate {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    BuildPrivate build() {
      return null;
    }

    public Builder id(String id) {
      return this;
    }
  }
}
