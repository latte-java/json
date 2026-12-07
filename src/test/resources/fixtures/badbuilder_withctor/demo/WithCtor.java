package demo;

import module org.lattejava.json;

@JSON
public final class WithCtor {
  private final String id;

  @JSONConstructor
  public WithCtor(String id) {
    this.id = id;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public String id() {
    return id;
  }

  public static final class Builder {
    public WithCtor build() {
      return new WithCtor(null);
    }

    public Builder id(String id) {
      return this;
    }
  }
}
