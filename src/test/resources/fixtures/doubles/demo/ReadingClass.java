package demo;

import module org.lattejava.json;

@JSON
public class ReadingClass {
  private final double value;

  @JSONConstructor
  public ReadingClass(double value) {
    this.value = value;
  }

  public double getValue() {
    return value;
  }
}
