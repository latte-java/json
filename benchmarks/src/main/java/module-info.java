/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
module org.lattejava.json.benchmarks {
  requires com.dslplatform.json;
  requires com.fasterxml.jackson.databind;
  requires com.fasterxml.jackson.datatype.jsr310;
  requires com.google.gson;
  requires io.avaje.jsonb;
  requires jmh.core;
  requires tools.jackson.databind;

  // DSL-JSON marks its generated converters with @javax.annotation.processing.Generated.
  requires static java.compiler;
  requires static org.lattejava.json;

  provides io.avaje.jsonb.spi.JsonbExtension with org.lattejava.json.benchmarks.model.jsonb.GeneratedJsonComponent;
}
