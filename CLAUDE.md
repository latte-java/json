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

- **Annotations** — `@JSON` (type-level; elements `naming`, `omitNulls` default `true`, `strict` default `false`), `@JSONField` (per-member: `name`, `ignore`, `format`, `instant`, `readOnly`, `writeOnly`, `asString`, `asNumber`), `@JSONCatchAll` (one `Map<String, Object>` bucket for unknown keys), `@JSONRaw` (one `String` member receiving the verbatim JSON text of the object being deserialized; deserialize-only, owns no wire key), `@JSONConstructor` (deserialization constructor for non-record classes), `@JSONBuilder` (static builder factory for immutable classes; see "Builder targets"), `@JSONTypeInfo` (`property` discriminator on a sealed interface) + `@JSONSubtype` (a subtype's discriminator value).
- **Enums** — `NamingStrategy` (`IDENTITY`, `CAMEL_CASE`, `SNAKE_CASE`, `KEBAB_CASE`, `PASCAL_CASE`; applied at compile time) and `InstantFormat` (`ISO`, `EPOCH_SECONDS`, `EPOCH_MILLIS`).
- **`JSONProcessor`** — the processor itself. It owns only round-level guards and a dispatch table; member discovery, validation, helper emission, and companion generation live in `org.lattejava.json.processor.*`.
- **`JSONProcessingException`** — the runtime exception used by generated code and by the parser/writer.

### Generated code

For a type `Foo`, the processor generates **`FooJSON`** (in `Foo`'s `.internal` subpackage) with this static API:

```java
String  FooJSON.toJSON(Foo value)                              // → JSON String
byte[]  FooJSON.toJSONBytes(Foo value)                         // → UTF-8 bytes
String  FooJSON.toPrettyString(Foo value)                      // → JSON String, indented two spaces per level
Foo     FooJSON.fromJSON(String json)                          // uses JSONParserConfig.DEFAULT
Foo     FooJSON.fromJSON(byte[] json)                          // uses JSONParserConfig.DEFAULT
Foo     FooJSON.fromJSON(String json, JSONParserConfig config) // caller-supplied caps
Foo     FooJSON.fromJSON(byte[] json, JSONParserConfig config) // caller-supplied caps
void    FooJSON.write(JSONWriter w, Foo value)                 // shared-buffer path nested companions call
```

**A declared key with the wrong JSON type is always an error.** `strict` and `@JSONCatchAll` govern keys the type does not declare; neither applies to a declared key whose value its member cannot read (`{"age":"x"}` for an `int`, an object for a `String`). `defaultArmInt.jte` and the integer-keyed `beginObject`/`beginArray` throw `Key [age] of type [Foo] cannot be read from a JSON string`. Don't route these into the catch-all: the member would sit at its default beside a same-named catch-all entry, and the companion would serialize that back as a duplicate-key document. A JSON `null` is not a mismatch for a reference-typed member.

`FooJSON implements JSONObserver<Foo>`, so deserialization is observer-driven. Records, classes (via `@JSONConstructor` or bean accessors), and sealed `@JSONTypeInfo` hierarchies are all supported. Companions are rendered from JTE templates under `src/main/jte/*.jte`.

`toPrettyString` is the same JSON as `toJSON`, only formatted: it acquires the writer with `JSONWriter.acquire(omitNulls, true)`. Indentation is fixed at two spaces and is not configurable — the whole feature is a flag on the writer, so nested companions sharing the buffer inherit it and every path that writes structure (nested companions, `JSONPlan` collections, `@JSONCatchAll` spreads) formats without knowing about the mode.

### Runtime helpers and the `.internal` copy

The runtime — `JSONParser`, `JSONParserConfig`, `DuplicateKeyPolicy`, `JSONWriter`, `JSONObserver`, `JSONPlan`, `AnyObjectObserver`/`AnyArrayObserver`, `JSONPlanArrayObserver`/`JSONPlanMapObserver`, `JSONPolymorphicObserver`, `SkipObserver`/`SkipArrayObserver`, `Conversions`, `Numbers`, `JSONProcessingException` — lives as ordinary classes in `src/main/java/org/lattejava/json/`.

**Helpers are emitted into two packages, not one.** `HelperEmitter.INTERNAL_HELPERS` (the parser, writer, observers, and support types) go to `<module>.internal`; `HelperEmitter.PUBLIC_HELPERS` (`JSONParserConfig`, `DuplicateKeyPolicy` — the config vocabulary) go to `<module>.json`. The split exists so a consumer can name the config types in its own public API: it adds `exports <module>.json;` to its `module-info.java` and is done. Without the split, a consumer wrapping the parser would have to re-declare parallel copies of the config types, because a public API may not expose types from an unexported package. **`exports` in the consumer's `module-info.java` is the entire opt-in mechanism** — the processor always emits both packages; a consumer that exports neither simply has two non-public packages, exactly as before.

Cross-package references run one way only: an internal helper may name a public one (`HelperEmitter` adds `import <module>.json.*;` to every internal helper), never the reverse. A public helper reaching into `<module>.internal` would pull an unexported type into the consumer's exported surface. For the same reason, javadoc on `JSONParserConfig`/`DuplicateKeyPolicy` must not `{@link}` internal runtime types.

The build (`project.latte`) copies every helper source into `build/classes/main/org/lattejava/json/internal/` so they ship as resources; at the consumer's compile time `HelperEmitter` reads them, rewrites the package to `<module>.internal` or `<module>.json`, and emits one copy into the consuming module. `HelperEmitter.internalPackage(module)` / `publicPackage(module)` derive those two names and are also what `CompanionWriter` and `PolymorphicWriter` use for generated imports. **Edit the canonical class in `src/main/java/org/lattejava/json/` — the build re-copies it. Never edit a generated `.internal` copy.**

**Watch for same-name collisions in consumers.** A consumer that has its own class with a helper's simple name (e.g. `org.lattejava.jwt.JSONProcessingException` alongside the emitted `org.lattejava.jwt.internal.JSONProcessingException`) gets two unrelated types. Java resolves an unqualified name to the same-package one over a wildcard import, and because these are unchecked exceptions a wrong `catch` still compiles and silently never fires. Fully qualify at those sites.

**`JSONProcessingException` stays in `INTERNAL_HELPERS`.** Moving it to `PUBLIC_HELPERS` was considered and rejected: `exports` is per-package, so a consumer exporting `<module>.json` to name `JSONParserConfig` would publish the exception too. JWT already has `org.lattejava.jwt.JSONProcessingException extends JWTException`, so that would put two same-named exception types in one public API. Leaving it internal costs little: an application can catch `<module>.internal.JSONProcessingException` directly (an unexported package restricts other modules, not its own), and a library should wrap at its entry points regardless. If a consumer ever needs it public, give it its own exportable package rather than bundling it with the config types.

### Parser

`JSONParser` is a single-pass, observer-driven byte parser (the `String` overloads UTF-8-encode once and delegate). Keys are matched against the observer without allocation; escape-free strings are sliced in one exact-size allocation; integers accumulate during the digit scan. Diagnostic `$...` JSON paths in error messages are reconstructed lazily — nothing is tracked on the hot path; on failure the input is re-walked to the failure position.

#### Top-level-object constraint

`parse(...)` **rejects any top-level value that is not a JSON object** — top-level arrays, strings, numbers, booleans, and `null` all throw. This is intentional: the library targets OpenAPI DTOs and JWT payloads/headers (RFC 7519 §7.2 guarantees objects). Don't "fix" this by relaxing it; it's load-bearing for downstream callers.

#### Parse-time defense

Configured via `JSONParserConfig` (`JSONParserConfig.builder()...build()`, passed to `new JSONParser(config)`); `JSONParserConfig.DEFAULT` and the no-arg `JSONParser()` carry the defaults. There is no `JSONParser(int)` — every cap goes through the config.

- **`maxNestingDepth`** (default **64**) — object/array nesting depth, counted together, checked before recursing. The top-level object is level one, so a cap of `n` admits exactly `n` nested containers; `parse` starts at depth 1 for that reason.
- **`maxNumberLength`** (default **1000**) — digit-run length of a single JSON number (integer + fraction + exponent digits, sign excluded). The exponent's value is held to the same number: `1e999999999` is ten digits, but `BigDecimal.toBigIntegerExact()` or `toPlainString()` on it materializes a billion.
- **`maxObjectMembers`** (default **1000**) — members in a single JSON object. Every member counts, including a repeat of an earlier key and a key this observer does not recognize: the cap bounds parse work, not the size of the resulting object, and counting only distinct or only recognized keys would let `{"a":1,"a":1,…}` past any cap.
- **`maxArrayElements`** (default **10000**) — elements in a single JSON array.
- **`duplicateKeyPolicy`** (default **`KEEP_LAST`**) — `KEEP_FIRST` / `KEEP_LAST` / `REJECT` for a repeated JSON object member name; the earlier design's `allowDuplicateJSONKeys` boolean has been replaced by this three-way policy.

`JSONParserConfig.Builder.build()` rejects any cap `<= 0` — a 0/negative cap would silently disable the defense. New caps should follow that pattern. `JSONParserConfig` and `DuplicateKeyPolicy` are `HelperEmitter.PUBLIC_HELPERS`, so they land in the consumer's exportable `<module>.json`; any new class `JSONParser` references at runtime goes in `INTERNAL_HELPERS` instead (and in `project.latte`'s `file.copy` `includePatterns` if its name doesn't already match `JSON.*`/`Any.*`/`Conversion.*`/`DuplicateKeyPolicy.java`/`Numbers.*`/`Skip.*`).

`maxObjectMembers` and `duplicateKeyPolicy` are applied to **every** member of each object the parser walks, before the value is dispatched — a key the observer does not claim is still counted and still duplicate-checked. Content *nested inside* a skipped value is deliberately not counted: `skipValue` allocates nothing (no `String`, no `BigInteger`, no collection), so the resources `maxArrayElements`/`maxNumberLength`/`maxObjectMembers` bound are never consumed there, and `maxNestingDepth` — the one cap protecting the parser's own stack — *is* enforced in the skip path. Don't add per-depth counters to that scan.

**The skip path enforces the full grammar.** `skipValue` recurses through `skipObject`/`skipArray`/`skipString` and rejects everything the parsing path rejects: missing colons, trailing commas, unknown escapes, unpaired surrogates, raw control characters. It is used for unclaimed keys on a lenient type and for the discarded duplicate under `KEEP_FIRST`, so whether a document is valid JSON never depends on which members an observer claims or which occurrence a policy keeps. The looser bracket-counting scans (`skipValueAt`, `skipContainerAt`) are only for `scanForDiscriminator`'s look-ahead, whose input is walked again by the real pass. Because that look-ahead has no depth limit and can fail beyond content no pass has checked, the error path (`pathAt` → `walkValue`) stops at `maxNestingDepth` itself; without that guard it recurses over the unchecked content and overflows the stack. The cap is not enforced in the scan because it costs about 2% on polymorphic parses and the real pass enforces it anyway.

Duplicate tracking is skipped entirely under `KEEP_LAST` (the default), where re-parsing over the top is the resolution, so the default configuration stays allocation-free on the unknown-key path. Known fields are tracked in a 64-bit mask, with an overflow `Set` for ordinal 64 and up.

**A repeated `@JSONTypeInfo` discriminator key is rejected under every policy**, not just `REJECT`. `scanForDiscriminator` picks the subtype from the first occurrence before the body is walked, so `KEEP_LAST` cannot be honored without a second pass; accepting the document would leave the discriminator as the one key resolving to its *first* occurrence while every other key resolves to its last — exactly the cross-parser disagreement the policy exists to prevent. The check is a per-object-body boolean on the existing skip path, so it costs nothing and resets for each element of a polymorphic array.

**Three rules keep hostile input out of places a cap does not reach.** The decode scratch buffers (`SCRATCH`, `CHAR_SCRATCH`) are thread-local but only retained up to `SCRATCH_RETAIN_LIMIT` (1 MB), the same bound `JSONWriter` uses, so one oversized string is not held for the life of a thread. A string taken from the input (an invalid value, an unknown key, a path segment) goes into an exception message through `Conversions.display`, which cuts it at 100 characters and escapes control characters; new messages must do the same. A number bound to `float`/`double` goes through `Numbers.toFiniteFloat`/`toFiniteDouble`, which reject a magnitude that converts to infinity, because the writer cannot write it back.

Generated companions accept an optional `JSONParserConfig`: `FooJSON.fromJSON(bytes, config)` / `FooJSON.fromJSON(json, config)`, alongside the no-arg overloads that use `JSONParserConfig.DEFAULT`. They take a config rather than a `JSONParser` deliberately — a config is immutable and safe to hold in a static field, whereas a parser holds per-parse cursor state, and an API that accepted one would invite callers to share it across threads.

#### Raw object capture

`JSONObserver.raw(byte[] src, int start, int end)` is a no-op `default` that `parseObjectBody` calls once per object with the span from its `{` through its `}`. Only companions with a `@JSONRaw` member override it (decoding through `Conversions.rawString`), so non-users pay one empty call and no allocation. Every object body — top level, nested, array element, and polymorphic subtype — routes through `parseObjectBody`, so all four get it.

### Builder targets (`@JSONBuilder`)

A class whose static factory carries `@JSONBuilder` is neither a bean nor a constructor class: `ClassMemberDiscovery.discoverProperties` turns each public fluent single-argument builder method into a `BeanProperty` (written through that method, read through the class's same-named accessor), so validation and codegen reuse the bean path (`ClassValidator.validateProperties`, the bean `Component` constructor). Only `finish()` differs, and it is a branch in `observerBody.jte` keyed on `CompanionView.builderFactory()`.

Three rules are deliberate. **Every deserialized member method is called exactly once, with `null` for an absent key.** A `readOnly` method is not deserialized, so it is never called and its builder default stands, as a `readOnly` bean setter's does. Calling only for present keys would let a builder default survive, so a value written with nulls omitted would read back different from what was written. **A builder method with no reader on the class is a compile error** unless marked `writeOnly` or `ignore`; silently treating it as deserialize-only drops fields from output without a diagnostic. **Builder exceptions propagate unwrapped**, because the point of the target is that the class's own validation and exception types apply to parsed input. A method marked `@JSONField(ignore = true)` is skipped in discovery, so it is never validated; an annotated method that is not a public fluent single-argument method is a compile error, so a member is never dropped silently.

### Observers that own duplicate detection

Under `KEEP_FIRST`/`REJECT` the parser tracks known keys in a bitmask and unknown keys in a `HashSet`. An observer that already stores every unknown key overrides `tracksUnknownKeys()`/`hasUnknownKey(String)` and the parser asks it instead, saving the second set per object. `AnyObjectObserver`, `JSONPlanMapObserver`, and every generated companion with a `@JSONCatchAll` do this. `JSONPlanMapObserver` compares converted keys, which is also what makes two spellings of one `UUID` map key a duplicate; the parser's own `String` comparison cannot see that.

### Thread-safety

- **`JSONParser` is NOT thread-safe** — it holds per-parse cursor state. Create a new `JSONParser` per parse call (generated companions do exactly this).
- **`JSONWriter` is thread-confined via a thread-local recycled buffer** (`acquire` → `write` → `finishString`/`finishBytes` → `release`). Buffers larger than 1 MB are not retained. `finish*` releases; a write that throws before reaching it must call `release()` itself, as the generated `toJSON` methods do, or that thread's cached writer stays marked in use and every later `acquire` allocates.

### String-convertible members (`@JSONField(asString = true)`)

The supported-type list is closed. To bind a type outside it — a third-party type like `org.lattejava.version.Version`, which is neither `@JSON`-annotated nor annotatable across a module boundary — mark the member `@JSONField(asString = true)`. It is then carried as a JSON string, read through the type's **public single-`String` constructor** and written through its **`toString()`**.

This is **opt-in and never inferred**: a single-`String` constructor is frequently not a parse constructor (`new Thread(String)`, `new Exception(String)`), so auto-detection would silently misbind. `TypeView.isStringConvertible()` is a purely structural predicate used by the templates; `AbstractValidator.validateStringConvertible` is the only place the opt-in is enforced. Don't move the annotation check into `TypeView` — that turns the whole thing into the auto-detection it exists to avoid.

Validated at compile time: the type must not already be supported, must not be a collection (`asString` converts the member's own type, not its elements), and must declare whichever half the member's direction uses. The requirement is **per-direction**, because the generated code is: a `readOnly` member (or a getter-only bean property) emits no constructor call and needs only `toString()`; a `writeOnly` member emits no `toString()` call and needs only the constructor. `AbstractValidator.Direction` carries this, derived from `readOnly`/`writeOnly` for records and from accessor presence for beans. Constructor failures are wrapped by `Conversions.fromString` so they surface as `JSONProcessingException` like any other parse failure; a JSON `null` binds directly without invoking the constructor. `Conversions.fromString` also rejects a `null` **return** for a non-`null` input: a constructor cannot do that, but a static factory routinely signals "unrecognized" that way, and binding it through would turn an invalid wire value into an absent one — for a field like a JWT `alg` the document would parse clean with nothing left to reject.

The read half may instead be a **`public static T of(String)`** factory, for a type that cannot offer a constructor at all — an interface with an interning factory is the motivating case (`Algorithm.of("RS256")` returns a shared constant, and an interface can never satisfy `hasStringConstructor()`). The name `of` is fixed rather than configurable because two of the templates that emit this call (`planLeaf`, `planKeyReader`) receive only a type, never the member carrying the opt-in, so a per-member factory name has nowhere to travel. Fixing the name is not auto-detection: like the constructor half, it is only reached for a member that explicitly set `asString = true`.

Note that an **interface must re-declare `toString()`** to satisfy the write half — the inherited `Object.toString()` is correctly rejected, and `@Override String toString();` in the interface both passes the check and documents that implementations owe a wire-form rendering.

Known limitation: a **record's** compiler-generated `toString()` (`Foo[a=1, b=2]`) is indistinguishable from a hand-written one through the `Elements` API, so `hasDeclaredToString()` cannot reject it. The check does catch the inherited `Object.toString()`.

### Number-convertible members (`@JSONField(asNumber = true)`)

The numeric counterpart of `asString`, for a value type carried as a bare JSON integer: a final class of interned constants plus a factory for values it doesn't list, like a COSE algorithm identifier (`"alg": -7`). Opt-in and never inferred, validated per direction by `AbstractValidator.validateNumberConvertible`, the same way as `asString`.

- **Read half**: `public static T of(long)` or `of(int)`, else a public `T(long)` or `T(int)` constructor. The factory is preferred because an interning type returns its shared constants from it; `long` is preferred over `int`. An `int` reader narrows with `Math.toIntExact` inside `Conversions.fromNumber`, so an out-of-range value fails as `Value [x] is not a valid [T]`, like a factory exception or a `null` return.
- **Write half**: a public no-arg `longValue()` or `intValue()`, the names `java.lang.Number` uses, so a `Number` subclass qualifies as declared. Inherited methods count (`TypeView.numberAccessor` reads `getAllMembers`), so an interface can declare it.
- **Collections**: unlike `asString`, `asNumber` on a `List`, `Set`, or `Map` member converts the leaf elements (map values; keys stay string-form). The flag travels to the leaf through `plan.jte` → `planNode` → `planLeaf`, because those templates otherwise see only a type.
- **Templates branch on `Component.asNumber()`, not a structural test.** A type with `of(String)` and `toString()` is also structurally string-convertible, so the observer's string arm checks `!asNumber()`; without it such a member would accept `"ES256"`. `TypeView.isNumberConvertible()` exists only so `decl()` fully qualifies the type.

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

## Testing

How to write a test and when a feature counts as fully tested are in `.claude/rules/java-testing.md`. For this repository:

- Every `error(...)` a validator raises gets a rejection fixture under `src/test/resources/fixtures/`, named after what it declares, and a test that asserts the full diagnostic with its bracketed member or type name.
- Codegen tests compile real fixtures through `ProcessorHarness` and call the generated companion's `fromJSON` and `toJSON`. Don't mock the parser, the writer or an observer.
- In a codegen test the exception class comes from the fixture's class loader, so assert the cause's simple class name and its message.
- A feature is tested on each target it supports: record, bean, `@JSONConstructor` class, `@JSONBuilder` class and sealed subtype. Template `@if` branches in `src/main/jte` count as branches.
- Each `DuplicateKeyPolicy` is tested once per observer kind that detects duplicates, and each cap at its limit and one over through one generated companion.

## Code conventions

Authoritative rules live in `.claude/rules/` (auto-loaded for `**/*.java`):

- `java-code-conventions.md` — acronyms stay uppercase (`JSONProcessor`, not `JsonProcessor`), alphabetization defaults, in-class member order, prefer module imports
- `java-error-messages.md` — wrap runtime values in `[brackets]` in exception messages, log lines, and `toString()` output (not single or double quotes)
- `java-testing.md` — every test opens with a short `// Use case:` comment, JSON in tests is written as text blocks, and the checklist for when a feature counts as fully tested

Don't reintroduce title-cased acronyms or quoted error values — both are inconsistent with the existing code.
