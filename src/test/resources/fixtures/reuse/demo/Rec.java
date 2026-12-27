/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record Rec(String name, int count, boolean flag, double ratio, List<String> tags) {
}
