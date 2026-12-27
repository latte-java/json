/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public class Bean {
  private int count;
  private String name;

  public int getCount() {
    return count;
  }

  public String getName() {
    return name;
  }

  public void setCount(int count) {
    this.count = count;
  }

  public void setName(String name) {
    this.name = name;
  }
}
