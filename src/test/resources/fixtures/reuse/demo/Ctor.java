/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public class Ctor {
  private final int count;
  private final String name;

  @JSONConstructor
  public Ctor(String name, int count) {
    this.name = name;
    this.count = count;
  }

  public int getCount() {
    return count;
  }

  public String getName() {
    return name;
  }
}
