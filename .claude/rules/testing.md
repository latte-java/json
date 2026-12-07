---
paths:
  - "src/test/**/*.java"
---

# Testing

## Comments in tests

### Use case comment

Every test method starts with a `// Use case: <use case>` comment as the first line of its body. Keep it short: what the test exercises and the outcome it expects. One sentence is the target; two is the limit.

- Describe behavior. Do not paraphrase the method name.
- State the expected outcome: the parsed value, the JSON written, the compile error, or the exception.
- Do not repeat input or expected values from the test (keys, strings, numbers, limits). They change with the test and the comment goes stale. Say "a repeated key is rejected under the reject policy", not "a second `a` key throws Duplicate JSON key [a]".
- Wrap at 120 columns. Continuation lines are ordinary `//` comment lines with no extra indent.
- A `@DataProvider` method needs no use case comment. The comment on the test it feeds covers every row.

### Step comments

When a test has several logical parts, put a single-line `//` comment above each part saying what it does: compile the fixture, parse the document, write it back, verify the round trip. Detail that does not fit the use case goes here, next to the code it describes.

- One line per comment. If it needs more, the step is doing too much.
- Only add them where they help. A short test with one parse and one assertion needs none.
- The same rule about values applies: describe the step, not the literals in it.

### Example

```java
// Wrong: paraphrases the method name.
@Test
public void anAbsentKeyClearsTheBuilderDefault() throws Exception {
  // Use case: An absent key clears the builder default.
  ...
}

// Wrong: too long, and it repeats the test's values.
@Test
public void anAbsentKeyClearsTheBuilderDefault() throws Exception {
  // Use case: Parsing {"id":"a"} into Token, whose builder defaults kind to "bearer", calls kind(null) so that
  // kind() returns null, and writing it back produces {"id":"a"} again.
  ...
}

// Right
@Test
public void anAbsentKeyClearsTheBuilderDefault() throws Exception {
  // Use case: A member the document omits is null on the parsed value, even when the builder defaults it.
  try (var loader = (URLClassLoader) builders.loader()) {
    Class<?> t = loader.loadClass("demo.Token");
    assertNull(t.getMethod("kind").invoke(parse(loader, """
        {
          "id": "a"
        }""")));
  }
}
```

### Why

The method name says which case a test covers. The use case says what correct behavior looks like, so a reader can judge a failing test without reverse-engineering its assertions. Step comments make a long test readable in parts. Keeping values out of both means the comments survive changes to the test data.

## JSON in tests

Write JSON documents as text blocks. Do not build them from escaped-quote strings (`"{\"a\":1}"`) or string concatenation.

- A document generated in a loop (a wide object, deep nesting) may be built in code, since a text block cannot express it.
- Substituting a placeholder in a text block is fine. Assembling the document with `+` is not.
- A data-provider row holding a JSON object or array fragment uses a text block. A bare string-value fragment, or one that needs a raw control character, may be an ordinary string literal.

## When something is fully tested

A feature is not done until its tests cover every decision it makes, at compile time and at runtime. Before calling an annotation, parser behavior or generated API fully tested, walk its implementation and check each of these.

### Compile-time validation

Every `error(...)` a validator can raise gets a rejection fixture under `src/test/resources/fixtures/` and a test that asserts the diagnostic text.

- One failing case per rule and per condition. When a rule has several conditions (public, static, parameter count, return type), each needs its own failing case, or the untested conditions can be deleted without a failure. Member-level rules may share a fixture when each test matches on the bracketed member name; type-level rules that stop validation need a fixture each.
- Name the fixture after what it actually declares. A fixture called `private` must use `private`.
- Assert the message, including the bracketed member or type name. A test that only checks that compilation failed passes for the wrong reason too often.
- Give each accepted shape a codegen test too, so the rule is shown to accept valid input as well as reject invalid input.

### Runtime validation

Find every runtime check in the parser, writer, conversions and config builders, and give each one a test that shows it accepts valid input and rejects invalid input with the expected error.

- Caps and ranges: test exactly at the limit and one over. For a config value, test zero and negative.
- Grammar: test each class of malformed input the code distinguishes, on the parsing path and on the skip path.
- Required values: test null or missing.
- Assert the error itself: the exception type and the message. `expectThrows` alone is not enough when two branches throw the same type. In a codegen test the exception class comes from the fixture's class loader, so assert the cause's simple class name and its message.

### Generated code and business logic

Find every branch the code takes: template branches (`@if` in `src/main/jte`), member kinds, policies, defaults, fallbacks and precedence between attributes. Each one should have a test that drives a real fixture down that branch and asserts the result. If a branch can't be reached from a test, treat that as a design question: the branch may be dead.

- A feature that applies to several targets (record, bean, `@JSONConstructor` class, `@JSONBuilder` class, sealed subtype) is tested on each target it supports.
- Test each `DuplicateKeyPolicy` once per observer kind that takes part in duplicate detection (plain companion, catch-all companion, polymorphic subtype, `AnyObjectObserver`, `JSONPlanMapObserver`), and each cap at its limit and one over through one generated companion.
- Both directions count. Test `fromJSON`, `toJSON`, and the round trip.

### Real code over mocks

Test the real code. Compile real fixture sources through `ProcessorHarness`, load the generated companion, and call its `fromJSON` and `toJSON`. Runtime classes (`JSONParser`, `JSONWriter`, the observers) are tested directly.

- Do not mock the parser, the writer or an observer.
- Assert inputs and outputs: the document parsed and the value produced, or the value written and the exact JSON text.
- Assert side effects when the code has them: which builder methods or setters were called and with what, what a catch-all or raw member received, and whether the thread's `JSONWriter` was returned to its cache after a failed write.
