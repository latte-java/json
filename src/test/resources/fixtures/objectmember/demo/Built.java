package demo;

import module org.lattejava.json;

@JSON
public final class Built {
  private final Object value;

  private Built(Builder b) {
    this.value = b.value;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public Object value() {
    return value;
  }

  public static final class Builder {
    private Object value;

    private Builder() {
    }

    public Built build() {
      return new Built(this);
    }

    public Builder value(Object value) {
      this.value = value;
      return this;
    }
  }
}
