package demo;

import module org.lattejava.json;

@JSON
public final class ReadingBuilt {
  private final double value;

  private ReadingBuilt(Builder b) {
    this.value = b.value;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public double value() {
    return value;
  }

  public static final class Builder {
    private double value;

    private Builder() {
    }

    public ReadingBuilt build() {
      return new ReadingBuilt(this);
    }

    public Builder value(double value) {
      this.value = value;
      return this;
    }
  }
}
