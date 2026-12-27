/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package demo;

import module java.base;
import module org.lattejava.json;

@JSON
public record Holder(List<Bean> beans, List<Built> builts, List<Ctor> ctors, List<Extra> extras, List<Rec> recs,
                     List<Text> texts) {
}
