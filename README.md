# Latte JSON [![test](https://github.com/latte-java/json/actions/workflows/test.yml/badge.svg?branch=main)](https://github.com/latte-java/json/actions/workflows/test.yml)

A small, hardened JSON library for Java 25, built as a **compile-time annotation processor**. Annotate a record, class, or sealed interface with `@JSON` and the processor generates a companion serializer/deserializer for it — there is no reflection and no runtime configuration.

Built for use cases like JWT and OpenAPI DTO processing, where the top-level JSON value is always an object.

## Requirements

- Java 25
- [Latte](https://lattejava.org) build tool

## Install

Add the dependency in `project.latte`:

```groovy
dependencies {
  group(name: "compile-processors") {
    dependency(id: "org.lattejava:json:0.5.1")
  }
}
```

## Usage

Annotate a type with `@JSON` (the type must live in a named module — i.e. have a `module-info.java`):

```java
import org.lattejava.json.JSON;

@JSON
public record Claims(String sub, long exp) {}
```

The processor generates a companion named `{Type}JSON` in the type's `.internal` subpackage. Call its static methods:

```java
import demo.internal.ClaimsJSON; // generated

Claims claims = new Claims("alice", 1_700_000_000L);

String json  = ClaimsJSON.toJSON(claims);       // String
byte[] bytes = ClaimsJSON.toJSONBytes(claims);  // UTF-8 bytes

Claims a = ClaimsJSON.fromJSON(json);
Claims b = ClaimsJSON.fromJSON(bytes);

String pretty = ClaimsJSON.toPrettyString(claims);  // indented two spaces per level
```

Records, classes (with a `@JSONConstructor`, a `@JSONBuilder`, or bean accessors), and sealed `@JSONTypeInfo` interfaces (polymorphic hierarchies) are all supported.

### Annotations

| Annotation         | Applies to                  | Purpose                                                                                                                             |
|--------------------|-----------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| `@JSON`            | type                        | Marks a type for code generation. Options: `naming` (default `IDENTITY`), `omitNulls` (default `true`), `strict` (default `false`). |
| `@JSONField`       | member                      | Per-member config: `name`, `ignore`, `format`, `instant`, `readOnly`, `writeOnly`, `asString`.                                      |
| `@JSONCatchAll`    | `Map<String, Object>` field | Bucket that collects unknown JSON keys.                                                                                             |
| `@JSONRaw`         | `String` member             | Receives the verbatim JSON text of the object being deserialized. Deserialize-only; it owns no JSON key.                            |
| `@JSONConstructor` | constructor                 | The constructor to use when deserializing a non-record class.                                                                       |
| `@JSONBuilder`     | static factory method       | The no-argument factory returning a builder to deserialize an immutable class through.                                              |
| `@JSONTypeInfo`    | sealed interface            | Declares a polymorphic hierarchy; `property` names the discriminator key.                                                           |
| `@JSONSubtype`     | subtype                     | The discriminator value for a subtype.                                                                                              |

`naming` converts Java identifiers to wire keys at compile time: `IDENTITY`, `CAMEL_CASE`, `SNAKE_CASE`, `KEBAB_CASE`, or `PASCAL_CASE`. By default (`strict = false`) unknown JSON keys are ignored on deserialization; with `strict = true` they are rejected. That choice covers only keys the type does not declare. A declared key carrying a JSON type its member cannot read, such as a string for an `int`, throws `JSONProcessingException` in every mode, including on a type with a `@JSONCatchAll` bucket.

### Builders

An immutable class with a builder needs no public constructor. Mark the static factory `@JSONBuilder`, and every public fluent single-argument method on the builder becomes a member, read back through the class's same-named accessor.

```java
@JSON
public final class Token {
  @JSONBuilder
  public static Builder builder() { ... }

  public String id() { ... }

  public Map<String, Object> claims() { ... }

  public static final class Builder {
    public Token build() { ... }

    @JSONCatchAll
    public Builder claims(Map<String, Object> claims) { ... }

    public Builder id(String id) { ... }
  }
}
```

`@JSONField`, `@JSONCatchAll` and `@JSONRaw` go on the builder method, as they would on a bean setter. A builder method with no matching accessor is a compile error until it is marked `@JSONField(writeOnly = true)` or `@JSONField(ignore = true)`.

Every member method is called once per parse, with `null` for a key the document omits, so the result reflects the document alone and a value the builder would default is cleared. Exceptions thrown by a builder method or by `build()` reach the caller unchanged, so the class's own validation applies to parsed input.

### Dynamic JSON values

Members typed as `Map<String, Object>`, `@JSONCatchAll` buckets, and `Object`-typed values accept arbitrary JSON, mapped to natural Java shapes:

| JSON                        | Java                                      |
|-----------------------------|-------------------------------------------|
| object                      | `LinkedHashMap<String, Object>`           |
| array                       | `ArrayList<Object>`                       |
| integer (≤ 18 digits)       | `Long`                                    |
| integer (> 18 digits)       | `BigInteger`                              |
| number with `.` or exponent | `BigDecimal`                              |
| string                      | `String`                                  |
| `true` / `false`            | `Boolean`                                 |
| `null`                      | `null`                                    |

Serializing dynamic values additionally accepts `Integer`, `Short`, `Byte`, `Float`, `Double` (NaN and infinity are rejected), `Instant`, and `UUID`.

### Top-level object constraint

Deserialization rejects any top-level value that is not a JSON object. Top-level arrays, strings, numbers, booleans, and `null` all throw `JSONProcessingException`. The library targets JWT and OpenAPI DTOs, which guarantee object envelopes.

### Member options

| Option               | Applies to           | Effect                                                                                              |
|----------------------|----------------------|-----------------------------------------------------------------------------------------------------|
| `asString`           | any unsupported type | Carry the member as a JSON string, read through its `public T(String)` constructor or `public static T of(String)` factory and written through `toString()`. Opt-in only — never inferred. |

### Parse-time defense

Parse caps are carried by `JSONParserConfig`, which is immutable and safe to share:

```java
JSONParserConfig config = JSONParserConfig.builder()
                                          .maxNestingDepth(16)
                                          .duplicateKeyPolicy(DuplicateKeyPolicy.REJECT)
                                          .build();

Claims claims = ClaimsJSON.fromJSON(json, config);
```

| Parameter            | Default     | Description                                                              |
|----------------------|-------------|--------------------------------------------------------------------------|
| `maxNestingDepth`    | 64          | Combined object + array depth; the top-level object is level one         |
| `maxNumberLength`    | 1000        | Digit-run length of one number (integer + fraction + exponent), and the largest exponent value |
| `maxObjectMembers`   | 1000        | Members in one object; every member counts, including repeats            |
| `maxArrayElements`   | 10000       | Elements in one array                                                    |
| `duplicateKeyPolicy` | `KEEP_LAST` | `KEEP_FIRST` / `KEEP_LAST` / `REJECT` for a repeated member name         |

A non-positive cap is rejected. `FooJSON.fromJSON(json)` uses `JSONParserConfig.DEFAULT`; pass a config to override. The overload takes a config rather than a `JSONParser` because a parser holds per-parse cursor state and must not be shared across threads.

`duplicateKeyPolicy` defaults to `KEEP_LAST`, matching what most JSON parsers do. Use `REJECT` where a document is security-relevant and two systems disagreeing about which occurrence wins would matter.

A repeated `@JSONTypeInfo` discriminator key is rejected under every policy. The subtype is chosen from the first occurrence before the object is read, so no policy can be applied to it after the fact.

Malformed JSON and a value its member can't read throw `JSONProcessingException`, including a string that a member's `format` pattern can't parse. A number too large for a `float` or `double` member is rejected rather than read as infinity, because infinity can't be written back as JSON. Input quoted in an error message is cut at 100 characters and has its control characters escaped, so a hostile document can't flood a log or forge a line in it.

### Exporting the config types

The processor emits the runtime into two packages of the consuming module: `<module>.internal` for the parser, writer, and observers, and `<module>.json` for `JSONParserConfig` and `DuplicateKeyPolicy`. Add

```java
exports com.example.json;
```

to your `module-info.java` to name those two types in your own public API. Without it they are non-exported, and nothing else changes.

## Build

```
latte build      # compile + jar
latte test       # run the TestNG suite
latte clean      # remove build outputs
```

Run a single test:

```
latte test --test=JSONWriterTest
```

## License

MIT

## Performance

Benchmarked with JMH against Jackson databind and Gson; full methodology in [`benchmarks/`](benchmarks/).

- 2026-06-15T00:09:12Z · MacBook Air (Apple M4) · openjdk version "25.0.2" 2026-01-20 LTS
- Versions: latte 0.4.0, jackson 2.19.0, gson 2.14.0, JMH 1.37

### serialize (ops/sec; alloc bytes/op in parentheses — higher ops and lower alloc are better)

| Scenario | latte                | jackson               | gson                  |
|----------|----------------------|-----------------------|-----------------------|
| api      | 702,250 (1640 B/op)  | 602,511 (3048 B/op)   | 345,743 (10456 B/op)  |
| deep     | 1,221,873 (848 B/op) | 1,140,479 (1904 B/op) | 634,186 (4976 B/op)   |
| jwt      | 4,568,832 (232 B/op) | 4,069,549 (760 B/op)  | 2,387,330 (1560 B/op) |
| large    | 8,781 (110120 B/op)  | 8,990 (225407 B/op)   | 4,421 (587745 B/op)   |
| numbers  | 65,491 (13176 B/op)  | 63,743 (50949 B/op)   | 36,744 (98372 B/op)   |
| strings  | 140,574 (9992 B/op)  | 137,004 (19197 B/op)  | 50,039 (131952 B/op)  |

### deserialize (ops/sec; alloc bytes/op in parentheses — higher ops and lower alloc are better)

| Scenario | latte                 | jackson               | gson                  |
|----------|-----------------------|-----------------------|-----------------------|
| api      | 311,358 (11984 B/op)  | 261,740 (12736 B/op)  | 221,359 (19072 B/op)  |
| deep     | 1,502,094 (1728 B/op) | 753,220 (4016 B/op)   | 539,450 (7296 B/op)   |
| jwt      | 5,005,977 (672 B/op)  | 3,217,211 (1472 B/op) | 1,646,201 (3904 B/op) |
| large    | 7,370 (343848 B/op)   | 5,764 (344745 B/op)   | 3,105 (772466 B/op)   |
| numbers  | 29,713 (85872 B/op)   | 23,186 (97552 B/op)   | 14,811 (147728 B/op)  |
| strings  | 161,630 (21360 B/op)  | 186,747 (22112 B/op)  | 69,609 (82856 B/op)   |

