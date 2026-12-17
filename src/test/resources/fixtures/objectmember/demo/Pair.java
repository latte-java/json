package demo;

import module org.lattejava.json;

@JSON
public class Pair {
  private final String id;
  private final Object value;

  @JSONConstructor
  public Pair(String id, Object value) {
    this.id = id;
    this.value = value;
  }

  public String getId() {
    return id;
  }

  public Object getValue() {
    return value;
  }
}
