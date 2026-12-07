package demo;

import module org.lattejava.json;

@JSON
public final class FactoryPrimitive {
  @JSONBuilder
  public static int builder() {
    return 0;
  }

  public String id() {
    return null;
  }
}
