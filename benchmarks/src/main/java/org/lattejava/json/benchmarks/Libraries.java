/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.benchmarks;

import module java.base;

import com.dslplatform.json.DslJson;
import com.dslplatform.json.runtime.Settings;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.TypeAdapter;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonWriter;
import io.avaje.jsonb.Jsonb;
import tools.jackson.databind.json.JsonMapper;

/**
 * The exact library configurations under test, set up the way a production user would configure them.
 * Verify and the JMH benchmarks share these instances so the correctness pre-flight checks precisely what
 * the benchmarks measure.
 *
 * @author Brian Pontarelli
 */
public final class Libraries {
  public static final Jsonb AVAJE_JSONB = Jsonb.builder().build();

  /**
   * The setup DSL-JSON documents: its runtime support (needed for generic collections such as List<Order>) plus the
   * converters its annotation processor generated, with nulls omitted to match the other libraries. The generated
   * converters handle every model type; the runtime support handles only the collections inside them.
   */
  public static final DslJson<Object> DSL_JSON = new DslJson<>(Settings.withRuntime()
      .includeServiceLoader()
      .skipNullValues(true));

  public static final Gson GSON = new GsonBuilder()
      .registerTypeAdapter(Instant.class, new InstantAdapter().nullSafe())
      .create();

  public static final ObjectMapper JACKSON = new ObjectMapper()
      .registerModule(new JavaTimeModule())
      .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
      .setSerializationInclusion(JsonInclude.Include.NON_NULL);

  /**
   * Jackson 3 writes java.time values as ISO-8601 strings by default, so only the null inclusion needs setting to match
   * Jackson 2.
   */
  public static final JsonMapper JACKSON3 = JsonMapper.builder()
      .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
      .build();

  /**
   * DSL-JSON writes into a reusable JsonWriter; one per thread is the pattern its documentation recommends.
   */
  private static final ThreadLocal<com.dslplatform.json.JsonWriter> DSL_JSON_WRITER = ThreadLocal.withInitial(DSL_JSON::newWriter);

  private Libraries() {
  }

  public static <T> T dslJsonDeserialize(byte[] json, Class<T> type) throws IOException {
    return DSL_JSON.deserialize(type, json, json.length);
  }

  public static byte[] dslJsonSerialize(Object value) throws IOException {
    com.dslplatform.json.JsonWriter writer = DSL_JSON_WRITER.get();
    writer.reset();
    DSL_JSON.serialize(writer, value);
    return writer.toByteArray();
  }

  /**
   * Gson has no built-in java.time support; this adapter uses ISO-8601 strings to match Jackson and
   * lattejava-json.
   */
  private static final class InstantAdapter extends TypeAdapter<Instant> {
    @Override
    public Instant read(JsonReader in) throws IOException {
      return Instant.parse(in.nextString());
    }

    @Override
    public void write(JsonWriter out, Instant value) throws IOException {
      out.value(value.toString());
    }
  }
}
