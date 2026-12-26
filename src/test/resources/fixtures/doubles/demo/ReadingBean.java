package demo;

import module org.lattejava.json;

@JSON
public class ReadingBean {
  private double value;

  public double getValue() {
    return value;
  }

  public void setValue(double value) {
    this.value = value;
  }
}
