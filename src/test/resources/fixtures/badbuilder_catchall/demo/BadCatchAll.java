package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public final class BadCatchAll {
  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public Map<String, Object> extras() {
    return Map.of();
  }

  public String id() {
    return null;
  }

  public static final class Builder {
    public BadCatchAll build() {
      return new BadCatchAll();
    }

    @JSONCatchAll
    public void extras(Map<String, Object> extras) {
    }

    public Builder id(String id) {
      return this;
    }
  }
}
