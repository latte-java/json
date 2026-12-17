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

The processor only works in a named module. Require the annotations in your `module-info.java`:

```java
module com.example {
  requires static org.lattejava.json;
}
```

`static` is enough. The annotations are source-only and the processor generates its runtime into your module (see [Exporting the config types](#exporting-the-config-types)), so this jar isn't needed at run time.

## Usage

Annotate a type with `@JSON`:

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

Parse failures throw `JSONProcessingException`. Catch the copy generated into your module, `<module>.internal.JSONProcessingException` (`com.example.internal.JSONProcessingException` for the module above), not `org.lattejava.json.JSONProcessingException`, which the generated code never throws.

### Member types

| Kind        | Types                                                                                                   |
|-------------|---------------------------------------------------------------------------------------------------------|
| Scalars     | primitives, boxed primitives, `String`, `BigInteger`, `BigDecimal`, enums, `UUID`, `java.time` types    |
| Nested      | other `@JSON` records and classes, and sealed `@JSONTypeInfo` interfaces                                |
| Collections | `List`, `Set`, and `Map`, nested to any depth; `Map` keys must be `String`, `UUID`, an enum, or a `java.time` type |
| Dynamic     | `Map<String, Object>` (see [Dynamic JSON values](#dynamic-json-values))                                 |

Any other type is a compile error unless the member opts into `@JSONField(asString = true)` or `@JSONField(asNumber = true)`.

### Polymorphism

Annotate a sealed interface with both `@JSON` and `@JSONTypeInfo`, and each permitted subtype with `@JSON`. `@JSONSubtype` sets a subtype's discriminator value; without it the value is the subtype's simple class name.

```java
@JSON
@JSONTypeInfo(property = "type")
public sealed interface Pet permits Cat, Dog {}

@JSON
@JSONSubtype("cat")
public record Cat(String name, boolean indoor) implements Pet {}

@JSON
@JSONSubtype("dog")
public record Dog(String name, String breed) implements Pet {}
```

```java
Pet pet = PetJSON.fromJSON("""
    {"type": "cat", "name": "Tom", "indoor": true}""");  // a Cat
```

### Annotations

| Annotation         | Applies to                  | Purpose                                                                                                                             |
|--------------------|-----------------------------|-------------------------------------------------------------------------------------------------------------------------------------|
| `@JSON`            | type                        | Marks a type for code generation. Options: `naming` (default `IDENTITY`), `omitNulls` (default `true`), `strict` (default `false`). |
| `@JSONField`       | member                      | Per-member config: `name`, `ignore`, `format`, `instant`, `readOnly`, `writeOnly`, `asString`, `asNumber`.                          |
| `@JSONCatchAll`    | `Map<String, Object>` member | Bucket that collects unknown JSON keys.                                                                                             |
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

Members typed as `Map<String, Object>`, including `@JSONCatchAll` buckets, accept arbitrary JSON values, mapped to natural Java shapes. `Map<String, Object>` must be the member's own type: a member typed `Object`, or `Object` inside a `List` or a nested `Map`, is a compile error.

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

### `@JSONField` options

| Option      | Applies to                                                             | Effect                                                                                                    |
|-------------|------------------------------------------------------------------------|-----------------------------------------------------------------------------------------------------------|
| `name`      | any member                                                             | Explicit JSON key, used verbatim in place of the `naming` strategy.                                       |
| `ignore`    | any member                                                             | Leave the member out of JSON in both directions.                                                          |
| `readOnly`  | any member                                                             | Serialize only; an incoming key for it is treated as unknown.                                             |
| `writeOnly` | any member                                                             | Deserialize only; never written.                                                                          |
| `format`    | `LocalDate`, `LocalDateTime`, `OffsetDateTime`, `ZonedDateTime`, `Instant` | A `DateTimeFormatter` pattern in place of ISO-8601, checked at compile time. `Instant` patterns use UTC. |
| `instant`   | `Instant`                                                              | `ISO` (default), `EPOCH_SECONDS`, or `EPOCH_MILLIS`. Can't be combined with `format`.                     |
| `asString`  | any unsupported type                                                   | Carry the member as a JSON string, read through its `public T(String)` constructor or `public static T of(String)` factory and written through `toString()`. Opt-in only, never inferred. |
| `asNumber`  | any unsupported type, or the elements of a `List`, `Set`, or `Map` of one | Carry the member as a bare JSON integer, read through its `public static T of(long)` or `of(int)` factory (preferred) or a `public T(long)` or `T(int)` constructor, and written through `longValue()` or `intValue()`. A JSON string, fraction, or out-of-range value fails the parse. Opt-in only, never inferred. |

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

## Performance

Benchmarked with JMH against Jackson databind and Gson; full methodology in [`benchmarks/`](benchmarks/).

- 2026-12-17T05:07:45Z · MacBook Air (Apple M4) · openjdk version "25.0.4" 2026-07-21 LTS
- Versions: latte 0.5.1, jackson 2.23.1, gson 2.15.0, JMH 1.37

### serialize (ops/sec; alloc bytes/op in parentheses — higher ops and lower alloc are better)

| Scenario | latte                | jackson               | gson                  |
|----------|----------------------|-----------------------|-----------------------|
| api      | 704,521 (1640 B/op)  | 560,185 (3048 B/op)   | 331,980 (10456 B/op)  |
| deep     | 1,202,009 (848 B/op) | 1,114,746 (1904 B/op) | 625,489 (4976 B/op)   |
| jwt      | 4,491,722 (232 B/op) | 4,078,222 (760 B/op)  | 2,410,575 (1560 B/op) |
| large    | 8,517 (110120 B/op)  | 8,866 (225408 B/op)   | 4,316 (587745 B/op)   |
| numbers  | 63,967 (13176 B/op)  | 62,588 (50949 B/op)   | 36,560 (98384 B/op)   |
| strings  | 140,286 (9992 B/op)  | 118,670 (19197 B/op)  | 51,698 (131952 B/op)  |

### deserialize (ops/sec; alloc bytes/op in parentheses — higher ops and lower alloc are better)

| Scenario | latte                 | jackson               | gson                  |
|----------|-----------------------|-----------------------|-----------------------|
| api      | 318,569 (12000 B/op)  | 257,523 (12824 B/op)  | 216,906 (19088 B/op)  |
| deep     | 1,493,005 (1744 B/op) | 727,229 (4128 B/op)   | 516,893 (7312 B/op)   |
| jwt      | 4,680,823 (688 B/op)  | 3,258,521 (1480 B/op) | 1,606,767 (3920 B/op) |
| large    | 7,273 (343848 B/op)   | 5,639 (352753 B/op)   | 3,179 (772482 B/op)   |
| numbers  | 30,306 (85888 B/op)   | 22,714 (98760 B/op)   | 14,768 (147744 B/op)  |
| strings  | 161,008 (21376 B/op)  | 183,357 (22120 B/op)  | 72,614 (82872 B/op)   |

## License

MIT
