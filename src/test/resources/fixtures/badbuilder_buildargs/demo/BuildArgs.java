package demo;

import module org.lattejava.json;

@JSON
public final class BuildArgs {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public BuildArgs build(boolean validate) {
      return new BuildArgs();
    }

    public Builder id(String id) {
      return this;
    }
  }
}
