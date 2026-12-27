/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public class MixedBean {
  private int count;
  private String first;
  private String last;

  public int getCount() {
    return count;
  }

  public String getFirst() {
    return first;
  }

  public String getLast() {
    return last;
  }

  public void setCount(int count) {
    this.count = count;
  }

  public void setFirst(String first) {
    this.first = first;
  }

  public void setLast(String last) {
    this.last = last;
  }
}
