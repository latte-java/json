# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Documentation

- `docs/design/` — all design documents and specs (filenames prefixed with `YYYY-MM-DD-` creation date)
- `docs/implementation/` — all implementation plans (filenames prefixed with `YYYY-MM-DD-` creation date)

## Build system

Built with **Latte** (`project.latte`), not Maven/Gradle. Targets are invoked via the `latte` CLI from the repo root:

- `latte clean` — clean build outputs
- `latte build` — compile + JAR (no tests)
- `latte test` — runs TestNG suite (depends on `build`)
- `latte int` — local integration publish (depends on `test`)
- `latte release` — full release (depends on `clean` + `test`)
- `latte idea` — regenerate the IntelliJ `.iml`
- `latte print-dependency-tree`

Requires **Java 25** on the PATH. The `latte` CLI will tell you if it isn't.

### Running a single test

Use the `--test` flag on the `test` target:

```
latte test --test=JSONWriterTest
```

## Git worktrees

Create all git worktrees inside the project directory under `.worktrees/` (e.g. `git worktree add .worktrees/<branch-name> <branch>`). Never create worktrees in the home directory or anywhere else outside the repo.

## Architecture

This module is a **compile-time annotation processor**, not a runtime JSON library. `org.lattejava.json.JSONProcessor` implements `javax.annotation.processing.Processor` (registered via `provides` in `module-info.java`) and runs during the **consumer's** compilation. For every type annotated `@JSON` it generates a companion serializer/deserializer. The module ships **no runtime classes of its own** — the runtime is copied into each consuming module (see below). There is no reflection and no intermediate `Map`; binding is generated, observer-driven code.

### Public surface

The module `exports org.lattejava.json`, which contains:

- **Annotations** — `@JSON` (type-level; elements `naming`, `omitNulls` default `true`, `strict` default `false`), `@JSONField` (per-member: `name`, `ignore`, `format`, `instant`, `readOnly`, `writeOnly`, `asString`, `omitEmpty`, `singleValueAsArray`), `@JSONCatchAll` (one `Map<String, Object>` bucket for unknown keys), `@JSONRaw` (one `String` member receiving the verbatim JSON text of the object being deserialized; deserialize-only, owns no wire key), `@JSONConstructor` (deserialization constructor for non-record classes), `@JSONTypeInfo` (`property` discriminator on a sealed interface) + `@JSONSubtype` (a subtype's discriminator value).
- **Enums** — `NamingStrategy` (`IDENTITY`, `CAMEL_CASE`, `SNAKE_CASE`, `KEBAB_CASE`, `PASCAL_CASE`; applied at compile time) and `InstantFormat` (`ISO`, `EPOCH_SECONDS`, `EPOCH_MILLIS`).
- **`JSONProcessor`** — the processor itself. It owns only round-level guards and a dispatch table; member discovery, validation, helper emission, and companion generation live in `org.lattejava.json.processor.*`.
- **`JSONProcessingException`** — the runtime exception used by generated code and by the parser/writer.

### Generated code

For a type `Foo`, the processor generates **`FooJSON`** (in `Foo`'s `.internal` subpackage) with this static API:

```java
String  FooJSON.toJSON(Foo value)                          // → JSON String
byte[]  FooJSON.toJSONBytes(Foo value)                     // → UTF-8 bytes
String  FooJSON.toPrettyString(Foo value)                  // → JSON String, indented two spaces per level
Foo     FooJSON.fromJSON(String json)                      // uses new JSONParser() (defaults)
Foo     FooJSON.fromJSON(byte[] json)                      // uses new JSONParser() (defaults)
Foo     FooJSON.fromJSON(String json, JSONParser parser)   // caller-supplied parser, e.g. non-default caps
Foo     FooJSON.fromJSON(byte[] json, JSONParser parser)   // caller-supplied parser, e.g. non-default caps
void    FooJSON.write(JSONWriter w, Foo value)             // shared-buffer path nested companions call
```

`FooJSON implements JSONObserver<Foo>`, so deserialization is observer-driven. Records, classes (via `@JSONConstructor` or bean accessors), and sealed `@JSONTypeInfo` hierarchies are all supported. Companions are rendered from JTE templates under `src/main/jte/*.jte`.

`toPrettyString` is the same JSON as `toJSON`, only formatted: it acquires the writer with `JSONWriter.acquire(omitNulls, true)`. Indentation is fixed at two spaces and is not configurable — the whole feature is a flag on the writer, so nested companions sharing the buffer inherit it and every path that writes structure (nested companions, `JSONPlan` collections, `@JSONCatchAll` spreads) formats without knowing about the mode.

### Runtime helpers and the `.internal` copy

The runtime — `JSONParser`, `JSONParserConfig`, `DuplicateKeyPolicy`, `JSONWriter`, `JSONObserver`, `JSONPlan`, `AnyObjectObserver`/`AnyArrayObserver`, `JSONPlanArrayObserver`/`JSONPlanMapObserver`, `JSONPolymorphicObserver`, `SkipObserver`/`SkipArrayObserver`, `Conversions`, `Numbers`, `JSONProcessingException` — lives as ordinary classes in `src/main/java/org/lattejava/json/`.

**Helpers are emitted into two packages, not one.** `HelperEmitter.INTERNAL_HELPERS` (the parser, writer, observers, and support types) go to `<module>.internal`; `HelperEmitter.PUBLIC_HELPERS` (`JSONParserConfig`, `DuplicateKeyPolicy` — the config vocabulary) go to `<module>.json`. The split exists so a consumer can name the config types in its own public API: it adds `exports <module>.json;` to its `module-info.java` and is done. Without the split, a consumer wrapping the parser would have to re-declare parallel copies of the config types, because a public API may not expose types from an unexported package. **`exports` in the consumer's `module-info.java` is the entire opt-in mechanism** — the processor always emits both packages; a consumer that exports neither simply has two non-public packages, exactly as before.

Cross-package references run one way only: an internal helper may name a public one (`HelperEmitter` injects the `import <module>.json.X;` when the source references `X`), never the reverse. A public helper reaching into `<module>.internal` would pull an unexported type into the consumer's exported surface. For the same reason, javadoc on `JSONParserConfig`/`DuplicateKeyPolicy` must not `{@link}` internal runtime types.

**Watch for same-name collisions in consumers.** A consumer that has its own class with a helper's simple name (e.g. `org.lattejava.jwt.JSONProcessingException` alongside the emitted `org.lattejava.jwt.internal.JSONProcessingException`) gets two unrelated types. Java resolves an unqualified name to the same-package one over a wildcard import, and because these are unchecked exceptions a wrong `catch` still compiles and silently never fires. Fully qualify at those sites. The build (`project.latte`) copies these sources into `build/classes/main/org/lattejava/json/internal/` so they ship as resources; at the consumer's compile time `HelperEmitter` reads them, rewrites the package to `<module>.internal`, and emits one copy into the consuming module. **Edit the canonical class in `src/main/java/org/lattejava/json/` — the build re-copies it into `.internal`. Never edit a generated `.internal` copy.**

### Parser

`JSONParser` is a single-pass, observer-driven byte parser (the `String` overloads UTF-8-encode once and delegate). Keys are matched against the observer without allocation; escape-free strings are sliced in one exact-size allocation; integers accumulate during the digit scan. Diagnostic `$...` JSON paths in error messages are reconstructed lazily — nothing is tracked on the hot path; on failure the input is re-walked to the failure position.

#### Top-level-object constraint

`parse(...)` **rejects any top-level value that is not a JSON object** — top-level arrays, strings, numbers, booleans, and `null` all throw. This is intentional: the library targets OpenAPI DTOs and JWT payloads/headers (RFC 7519 §7.2 guarantees objects). Don't "fix" this by relaxing it; it's load-bearing for downstream callers.

#### Parse-time defense

Configured via {@code JSONParserConfig} (`JSONParserConfig.builder()...build()`, passed to `new JSONParser(config)`), or the `JSONParser()` / `JSONParser(int maxNestingDepth)` convenience constructors for the defaults:

- **`maxNestingDepth`** (default **64**) — object/array nesting depth, counted together, checked before recursing.
- **`maxNumberLength`** (default **1000**) — digit-run length of a single JSON number (integer + fraction + exponent digits, sign excluded).
- **`maxObjectMembers`** (default **1000**) — members in a single JSON object. A repeated key that `duplicateKeyPolicy` resolves without adding a new member does not count twice.
- **`maxArrayElements`** (default **10000**) — elements in a single JSON array.
- **`duplicateKeyPolicy`** (default **`KEEP_LAST`**) — `KEEP_FIRST` / `KEEP_LAST` / `REJECT` for a repeated JSON object member name; the earlier design's `allowDuplicateJSONKeys` boolean has been replaced by this three-way policy.

`JSONParserConfig.Builder.build()` rejects any cap `<= 0` — a 0/negative cap would silently disable the defense. New caps should follow that pattern. `JSONParserConfig` and `DuplicateKeyPolicy` are both in `HelperEmitter.HELPERS`, so they get copied into a consumer's `.internal` package alongside `JSONParser` itself — any new class `JSONParser` references at runtime must be added there (and to `project.latte`'s `file.copy` `includePatterns` if its name doesn't already match `JSON.*`/`Any.*`/`Conversion.*`/`Numbers.*`/`Skip.*`).

Generated companions accept an optional pre-configured parser: `FooJSON.fromJSON(bytes, parser)` / `FooJSON.fromJSON(json, parser)`, alongside the no-arg overloads that use `new JSONParser()`.

#### Raw object capture

`JSONObserver.raw(byte[] src, int start, int end)` is a no-op `default` that `parseObjectBody` calls once per object with the span from its `{` through its `}`. Only companions with a `@JSONRaw` member override it (decoding through `Conversions.rawString`), so non-users pay one empty call and no allocation. Every object body — top level, nested, array element, and polymorphic subtype — routes through `parseObjectBody`, so all four get it.

### Thread-safety

- **`JSONParser` is NOT thread-safe** — it holds per-parse cursor state. Create a new `JSONParser` per parse call (generated companions do exactly this).
- **`JSONWriter` is thread-confined via a thread-local recycled buffer** (`acquire` → `write` → `finishString`/`finishBytes` → `release`). Buffers larger than 1 MB are not retained.

### String-convertible members (`@JSONField(asString = true)`)

The supported-type list is closed. To bind a type outside it — a third-party type like `org.lattejava.version.Version`, which is neither `@JSON`-annotated nor annotatable across a module boundary — mark the member `@JSONField(asString = true)`. It is then carried as a JSON string, read through the type's **public single-`String` constructor** and written through its **`toString()`**.

This is **opt-in and never inferred**: a single-`String` constructor is frequently not a parse constructor (`new Thread(String)`, `new Exception(String)`), so auto-detection would silently misbind. `TypeView.isStringConvertible()` is a purely structural predicate used by the templates; `AbstractValidator.validateStringConvertible` is the only place the opt-in is enforced. Don't move the annotation check into `TypeView` — that turns the whole thing into the auto-detection it exists to avoid.

Validated at compile time: the type must not already be supported, must not be a collection (`asString` converts the member's own type, not its elements), and must declare whichever half the member's direction uses. The requirement is **per-direction**, because the generated code is: a `readOnly` member (or a getter-only bean property) emits no constructor call and needs only `toString()`; a `writeOnly` member emits no `toString()` call and needs only the constructor. `AbstractValidator.Direction` carries this, derived from `readOnly`/`writeOnly` for records and from accessor presence for beans. Constructor failures are wrapped by `Conversions.fromString` so they surface as `JSONProcessingException` like any other parse failure; `null` binds directly without invoking the constructor.

The read half may instead be a **`public static T of(String)`** factory, for a type that cannot offer a constructor at all — an interface with an interning factory is the motivating case (`Algorithm.of("RS256")` returns a shared constant, and an interface can never satisfy `hasStringConstructor()`). The name `of` is fixed rather than configurable because two of the templates that emit this call (`planLeaf`, `planKeyReader`) receive only a type, never the member carrying the opt-in, so a per-member factory name has nowhere to travel. Fixing the name is not auto-detection: like the constructor half, it is only reached for a member that explicitly set `asString = true`.

Note that an **interface must re-declare `toString()`** to satisfy the write half — the inherited `Object.toString()` is correctly rejected, and `@Override String toString();` in the interface both passes the check and documents that implementations owe a wire-form rendering.

### Collection member policies

- **`@JSONField(omitEmpty)`** — omit a `List`/`Set`/`Map` member entirely when it is empty, rather than writing `[]` or `{}`. `null` is still governed by `@JSON(omitNulls)`, so an absent member and an empty one serialize identically.
- **`@JSONField(singleValueAsArray)`** — accept a bare JSON scalar where a `List`/`Set` is expected, reading it as a one-element collection (the JWT `aud` claim shape; Jackson calls this `ACCEPT_SINGLE_VALUE_AS_ARRAY`). **Deserialize-only** — serialization always writes an array, so a document read from the scalar form is written back as a one-element array. Restricted to `String`, enum, and `asString`-convertible element types, because the scalar is read from a JSON string.

A wire form that varies **per instance** cannot be expressed by either attribute, or by any annotation: annotations are compile-time constants, and such a choice depends on runtime state. The JWT `aud` claim is exactly this case — whether it serializes as a string or an array is recorded per token — which is why that library keeps a hand-written serializer for its `JWT` type while using `@JSON` for `Header` and `JSONWebKey`.

Known limitation: a **record's** compiler-generated `toString()` (`Foo[a=1, b=2]`) is indistinguishable from a hand-written one through the `Elements` API, so `hasDeclaredToString()` cannot reject it. The check does catch the inherited `Object.toString()`.

### Type mapping (dynamic / "Any" values)

Typed members deserialize straight into the target type. Arbitrary-JSON members — `Map<String, Object>`, `@JSONCatchAll`, and `Object`-typed values — map JSON to natural Java shapes:

- JSON object → `LinkedHashMap<String, Object>` (insertion-order preserving — tests assert this)
- JSON array → `ArrayList<Object>`
- JSON integer (no `.`, no `e`/`E`): `Long` if digit-run ≤ 18, else `BigInteger`. The 18-digit cutoff is deliberate (`Long.MAX_VALUE` is 19 digits) and avoids overflow checks.
- JSON number with `.` or exponent → `BigDecimal`
- string/boolean/null → `String` / `Boolean` / `null`

Serialization (`JSONWriter`, e.g. `w.any(...)` for catch-all values) accepts `String`, `Boolean`, `Integer`/`Long`/`Short`/`Byte`/`BigInteger`, `BigDecimal`, `Float`/`Double` (NaN/Infinity rejected), `Instant`, `UUID`, `Map`, `List`, and `null`. Anything else throws.

## Java module system

Both main and test source roots have a `module-info.java`. The test module is `org.lattejava.json.tests` and `opens` itself to `org.testng` for reflection. Tests use `import module java.base;` / `import module org.testng;` — JDK 25 module imports, not class imports. New code should follow the same style.

## Code conventions

Authoritative rules live in `.claude/rules/` (auto-loaded for `**/*.java`):

- `code-conventions.md` — acronyms stay uppercase (`JSONProcessor`, not `JsonProcessor`), alphabetization defaults, in-class member order, prefer module imports
- `error-messages.md` — wrap runtime values in `[brackets]` in exception messages, log lines, and `toString()` output (not single or double quotes)

Don't reintroduce title-cased acronyms or quoted error values — both are inconsistent with the existing code.
