/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public class EventBean {
  private Instant at;
  private UUID id;
  private Status status;

  public Instant getAt() {
    return at;
  }

  public UUID getId() {
    return id;
  }

  public Status getStatus() {
    return status;
  }

  public void setAt(Instant at) {
    this.at = at;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public void setStatus(Status status) {
    this.status = status;
  }
}
