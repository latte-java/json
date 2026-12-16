package demo;

import module org.lattejava.json;

@JSON
public final class StaticMethod {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return null;
  }

  public String label() {
    return null;
  }

  public static final class Builder {
    @JSONField(name = "tag")
    public static Builder label(String label) {
      return new Builder();
    }

    public StaticMethod build() {
      return new StaticMethod();
    }

    public Builder id(String id) {
      return this;
    }
  }
}
