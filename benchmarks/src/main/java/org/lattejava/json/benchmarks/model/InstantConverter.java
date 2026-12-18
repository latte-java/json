/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.benchmarks.model;

import module java.base;

import com.dslplatform.json.JsonConverter;
import com.dslplatform.json.JsonReader;
import com.dslplatform.json.JsonWriter;

/**
 * DSL-JSON has no built-in Instant support; this converter uses ISO-8601 strings to match the other libraries. The
 * DSL-JSON annotation processor finds it through {@link JsonConverter} and uses it for every Instant property.
 *
 * @author Daniel DeGroff
 */
@JsonConverter(target = Instant.class)
public abstract class InstantConverter {
  public static final JsonReader.ReadObject<Instant> JSON_READER = reader -> reader.wasNull() ? null : Instant.parse(reader.readString());

  public static final JsonWriter.WriteObject<Instant> JSON_WRITER = (writer, value) -> {
    if (value == null) {
      writer.writeNull();
    } else {
      writer.writeString(value.toString());
    }
  };
}
