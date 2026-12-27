/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public final class Built {
  private final int count;
  private final String name;

  private Built(Builder b) {
    this.count = b.count;
    this.name = b.name;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public int count() {
    return count;
  }

  public String name() {
    return name;
  }

  public static final class Builder {
    private int count;
    private String name;

    private Builder() {
    }

    public Built build() {
      return new Built(this);
    }

    public Builder count(int count) {
      this.count = count;
      return this;
    }

    public Builder name(String name) {
      this.name = name;
      return this;
    }
  }
}
