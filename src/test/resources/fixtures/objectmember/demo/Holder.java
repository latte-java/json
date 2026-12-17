package demo;

import module org.lattejava.json;

@JSON
public class Holder {
  private Object value;

  public Object getValue() {
    return value;
  }

  public void setValue(Object value) {
    this.value = value;
  }
}
