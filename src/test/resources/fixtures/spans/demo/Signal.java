/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
@JSONTypeInfo(property = "type")
public sealed interface Signal permits Alert {
}
