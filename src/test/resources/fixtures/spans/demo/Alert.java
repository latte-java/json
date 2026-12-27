/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
@JSONSubtype("alert")
public record Alert(UUID id, Instant at, Status status) implements Signal {
}
