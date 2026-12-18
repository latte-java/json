/*
 * Copyright (c) 2026 The Latte Project
 * SPDX-License-Identifier: MIT
 */
package org.lattejava.json.benchmarks;

import module java.base;

import java.util.concurrent.TimeUnit;
import io.avaje.jsonb.JsonType;
import org.lattejava.json.benchmarks.model.Account;
import org.lattejava.json.benchmarks.model.Batch;
import org.lattejava.json.benchmarks.model.Document;
import org.lattejava.json.benchmarks.model.JWTClaims;
import org.lattejava.json.benchmarks.model.MetricSeries;
import org.lattejava.json.benchmarks.model.Node;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.annotations.BenchmarkMode;
import org.openjdk.jmh.annotations.Fork;
import org.openjdk.jmh.annotations.Measurement;
import org.openjdk.jmh.annotations.Mode;
import org.openjdk.jmh.annotations.OutputTimeUnit;
import org.openjdk.jmh.annotations.Scope;
import org.openjdk.jmh.annotations.Setup;
import org.openjdk.jmh.annotations.State;
import org.openjdk.jmh.annotations.Warmup;

/**
 * avaje-jsonb benchmarks: the generated adapters through a JsonType per model, looked up once from the shared Jsonb
 * in {@link Libraries}, byte[] in and byte[] out.
 *
 * @author Daniel DeGroff
 */
@BenchmarkMode(Mode.Throughput)
@Fork(2)
@Measurement(iterations = 5, time = 1)
@OutputTimeUnit(TimeUnit.SECONDS)
@State(Scope.Benchmark)
@Warmup(iterations = 5, time = 1)
public class AvajeJsonbBenchmark {
  private byte[] apiFixture;
  private JsonType<Account> apiType;
  private Account apiValue;
  private byte[] deepFixture;
  private JsonType<Node> deepType;
  private Node deepValue;
  private byte[] jwtFixture;
  private JsonType<JWTClaims> jwtType;
  private JWTClaims jwtValue;
  private byte[] largeFixture;
  private JsonType<Batch> largeType;
  private Batch largeValue;
  private byte[] numbersFixture;
  private JsonType<MetricSeries> numbersType;
  private MetricSeries numbersValue;
  private byte[] stringsFixture;
  private JsonType<Document> stringsType;
  private Document stringsValue;

  @Benchmark
  public Account api_deserialize() {
    return apiType.fromJson(apiFixture);
  }

  @Benchmark
  public byte[] api_serialize() {
    return apiType.toJsonBytes(apiValue);
  }

  @Benchmark
  public Node deep_deserialize() {
    return deepType.fromJson(deepFixture);
  }

  @Benchmark
  public byte[] deep_serialize() {
    return deepType.toJsonBytes(deepValue);
  }

  @Benchmark
  public JWTClaims jwt_deserialize() {
    return jwtType.fromJson(jwtFixture);
  }

  @Benchmark
  public byte[] jwt_serialize() {
    return jwtType.toJsonBytes(jwtValue);
  }

  @Benchmark
  public Batch large_deserialize() {
    return largeType.fromJson(largeFixture);
  }

  @Benchmark
  public byte[] large_serialize() {
    return largeType.toJsonBytes(largeValue);
  }

  @Benchmark
  public MetricSeries numbers_deserialize() {
    return numbersType.fromJson(numbersFixture);
  }

  @Benchmark
  public byte[] numbers_serialize() {
    return numbersType.toJsonBytes(numbersValue);
  }

  @Setup
  public void setup() {
    apiFixture = Payloads.fixture("api");
    apiType = Libraries.AVAJE_JSONB.type(Account.class);
    apiValue = Payloads.api();
    deepFixture = Payloads.fixture("deep");
    deepType = Libraries.AVAJE_JSONB.type(Node.class);
    deepValue = Payloads.deep();
    jwtFixture = Payloads.fixture("jwt");
    jwtType = Libraries.AVAJE_JSONB.type(JWTClaims.class);
    jwtValue = Payloads.jwt();
    largeFixture = Payloads.fixture("large");
    largeType = Libraries.AVAJE_JSONB.type(Batch.class);
    largeValue = Payloads.large();
    numbersFixture = Payloads.fixture("numbers");
    numbersType = Libraries.AVAJE_JSONB.type(MetricSeries.class);
    numbersValue = Payloads.numbers();
    stringsFixture = Payloads.fixture("strings");
    stringsType = Libraries.AVAJE_JSONB.type(Document.class);
    stringsValue = Payloads.strings();
  }

  @Benchmark
  public Document strings_deserialize() {
    return stringsType.fromJson(stringsFixture);
  }

  @Benchmark
  public byte[] strings_serialize() {
    return stringsType.toJsonBytes(stringsValue);
  }
}
