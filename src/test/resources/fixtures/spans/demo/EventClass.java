/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public class EventClass {
  private final Instant at;
  private final UUID id;
  private final Status status;

  @JSONConstructor
  public EventClass(UUID id, Instant at, Status status) {
    this.id = id;
    this.at = at;
    this.status = status;
  }

  public Instant getAt() {
    return at;
  }

  public UUID getId() {
    return id;
  }

  public Status getStatus() {
    return status;
  }
}
