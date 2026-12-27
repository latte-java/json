/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public final class EventBuilt {
  private final Instant at;
  private final UUID id;
  private final Status status;

  private EventBuilt(Builder b) {
    this.at = b.at;
    this.id = b.id;
    this.status = b.status;
  }

  @JSONBuilder
  public static Builder builder() {
    return new Builder();
  }

  public Instant at() {
    return at;
  }

  public UUID id() {
    return id;
  }

  public Status status() {
    return status;
  }

  public static final class Builder {
    private Instant at;
    private UUID id;
    private Status status;

    private Builder() {
    }

    public Builder at(Instant at) {
      this.at = at;
      return this;
    }

    public EventBuilt build() {
      return new EventBuilt(this);
    }

    public Builder id(UUID id) {
      this.id = id;
      return this;
    }

    public Builder status(Status status) {
      this.status = status;
      return this;
    }
  }
}
