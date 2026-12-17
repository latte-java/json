# Benchmarks

JMH benchmark suite comparing lattejava-json's generated `@JSON` companions against Jackson databind and
Gson on identical workloads, in both directions.

The latest results are in [`BENCHMARKS.md`](BENCHMARKS.md).

## Prerequisites

- **Java 25+** on the PATH (the library targets Java 25 bytecode)
- **Latte** build tool (`latte` on PATH)
- **jq** for JSON processing (`brew install jq` on macOS)

## Quick Start

```bash
# Full suite: publishes the current tree (latte int), verifies, runs all 36 benchmarks (~15-25 min)
./run-benchmarks.sh

# Full suite, then regenerate BENCHMARKS.md and the root README summary from it
./run-benchmarks.sh --update

# The same, letting the CPU cool down before each library (macOS on Apple Silicon only).
# Use it for results you publish; it adds the cooldown time.
./run-benchmarks.sh --cooldown --update

# Smoke test: one scenario, 1 fork, reuse the last build
./run-benchmarks.sh --quick --scenarios jwt --no-build

# Compare two runs; exits 1 if anything got 5 % worse
./compare-results.sh results/<before>.json results/<after>.json
```

## Libraries Under Test

| Library | Configuration |
|---------|---------------|
| `latte` | The generated `*JSON` companions (`org.lattejava:json` is a **processor-path-only** dependency — the runtime helpers are generated into this module, so there is no runtime jar) |
| `jackson` | `jackson-databind` + `jackson-datatype-jsr310`, `WRITE_DATES_AS_TIMESTAMPS` disabled (ISO-8601 `Instant`), `setSerializationInclusion(NON_NULL)` |
| `gson` | Default `Gson` plus an ISO-8601 `Instant` `TypeAdapter` (Gson has no built-in `java.time` support) |

All three bind the same model records in `src/main/java/.../model/`. The exact configurations live in
`Libraries.java` and are shared by the benchmarks and the correctness pre-flight.

## Scenarios

| Scenario | Shape | ~Size | What it stresses |
|----------|-------|-------|------------------|
| `jwt` | Flat claims object: strings, longs, a string list | 215 B | The library's origin use case; per-call overhead |
| `api` | Typical API resource: nested objects, lists, enum, UUID, Instant | 1.5 KB | Mixed-type dispatch, nesting |
| `large` | Object holding a list of 1,000 small records | 110 KB | Sustained throughput, list handling |
| `strings` | Escape-heavy + multibyte/unicode strings | 10 KB | Escaping and UTF-8 paths |
| `numbers` | Long, double, and BigDecimal heavy | 13 KB | Number parsing/formatting |
| `deep` | Recursive record nested to depth 14 | 0.8 KB | Recursion/dispatch near the depth cap |

Each scenario runs in both directions (`serialize`: object → `byte[]`, `deserialize`: fixture `byte[]` →
object) for each library: 36 benchmarks total. Fixtures are checked in under
`src/main/resources/payloads/` and regenerated with `GenerateFixtures` when `Payloads` changes.

## Fairness

- **`byte[]` is the boundary.** Real inputs and outputs are bytes (network, disk, JWT segments). Gson's
  API is String-based, so its benchmarks include the UTF-8 conversion — that is its genuine cost at this
  boundary, not a handicap.
- **Gson's default HTML escaping is kept** (`<`, `>`, `&`, `=`, `'` become `<` etc.). That is the
  out-of-the-box behavior production users get; it inflates Gson's output size on the `strings` scenario.
- **Null omission matches everywhere**: latte `omitNulls` default, Jackson `NON_NULL`, Gson default.
- **Correctness is verified, not assumed.** `run-benchmarks.sh` runs `Verify` first: every library must
  deserialize each fixture to the expected object, round-trip its own output, and round-trip every other
  library's output (record equality — key order and number formatting are free to differ). A failing
  library is excluded from the run, loudly.

## Usage

```
./run-benchmarks.sh [OPTIONS]

Options:
  --libraries <list>   Comma-separated library list (default: all)
  --scenarios <list>   Comma-separated scenario list (default: all)
  --modes <list>       Comma-separated mode list (default: serialize,deserialize)
  --label <name>       Label for the results file
  --output <dir>       Output directory (default: benchmarks/results/)
  --duration <time>    Warmup and measurement iteration time (e.g. 2s; default: 1s)
  --quick              1 fork, 3 warmup + 3 measurement iterations (smoke runs)
  --no-build           Skip 'latte int' and the benchmarks build (reuse build/dist/lib)
  --cooldown           Before each library, wait until the CPU is back within 2°C of its temperature
                       before the build, so run order gives no library an edge.
                       macOS on Apple Silicon only; anywhere else it fails before the build.
  --update             Run update-benchmarks.sh on the results when the run completes
  --profile <name>     Add a JMH profiler (repeatable): stack, safepoints, async-profiler, ...
                       gc always runs, since allocation is part of every result.
  --include <regex>    JMH include regex, replacing the one built from the lists above
                       (e.g. 'ALatteBenchmark.jwt_deserialize$')
  -h, --help           Show this help
```

## Profiling

`--profile` adds JMH profilers on top of `gc`, and `--include` narrows the run to the benchmarks you care
about. Profiler output prints to the console; the results file keeps only throughput and allocation.

```bash
# Where does latte spend its time deserializing the jwt scenario?
./run-benchmarks.sh --quick --no-build --profile stack --include 'ALatteBenchmark.jwt_deserialize$'
```

Run `java -cp 'build/dist/lib/*' org.openjdk.jmh.Main -lprof` for the profilers your JVM supports.

## Results

Each run writes `results/YYYY-MM-DDTHH-MM-SSZ[-label].json` and copies it to `results/latest.json`. Only
`latest.json` is committed, so the published report can be regenerated from it.

```json
{
  "version": 1,
  "timestamp": "...",
  "system": { "os": "...", "machineModel": "...", "cpuModel": "...", "javaVersion": "..." },
  "tools": { "jmhVersion": "1.37", "jmhArgs": "-prof gc", "libraryVersions": { "latte": "...", "jackson": "...", "gson": "..." } },
  "git": { "commit": "5f642b2", "dirty": false },
  "cooldown": { "limitC": 41.5, "libraries": [ { "library": "latte", "startC": 41.2, "waitedS": 0 } ] },
  "results": [
    { "library": "latte", "scenario": "jwt", "mode": "deserialize",
      "metrics": { "ops_per_sec": 0, "ops_per_sec_error": 0, "alloc_bytes_per_op": 0 } }
  ]
}
```

Publish results: `update-benchmarks.sh` rewrites the generated part of [`BENCHMARKS.md`](BENCHMARKS.md)
(a summary, then throughput and allocation tables per direction) and the summary table in the root
`README.md`. It only touches the text between the `BENCHMARKS:START`/`END` and `README:PERFORMANCE:START`/`END`
markers.

```bash
./update-benchmarks.sh [results-file]   # default: results/latest.json
```

## Workflow for a performance change

1. On `main`, run a baseline: `./run-benchmarks.sh --label before`.
2. Make the change.
3. Run again: `./run-benchmarks.sh --label after`.
4. Compare: `./compare-results.sh results/<...>-before.json results/<...>-after.json`. Rows that moved by 5 %
   or more are flagged (`--threshold` changes that) and the script exits 1 if any got worse.
5. When the change ships, publish with `./update-benchmarks.sh results/<...>-after.json` and commit
   `results/latest.json` (copy the labelled file over it if a later run replaced it), `BENCHMARKS.md` and
   `README.md`.

On fanless laptops heat builds up over a long run and later benchmarks run slower. Narrow both runs to the
same `--scenarios`, or alternate short runs of each side, before trusting a few-percent difference.

## Cooldown

Each library runs in its own JMH invocation, one after another (latte, jackson, gson), and a laptop slows
down as it heats, so without a pause the run order favors the libraries that go first. With `--cooldown`,
before each library the script waits until the hottest CPU die sensor is back within 2°C of its reading
before the build, for up to 30 minutes, so every library starts from the same temperature.

It reads the sensors with `thermal/cpu-temp.swift`, compiled on first use with `swiftc` from the Xcode Command
Line Tools; no root is needed. The temperature each library started at is in the results file and in the
run conditions of `BENCHMARKS.md`. On Linux, or on a Mac where the sensors can't be read, `--cooldown` fails
before the build and says why. `--include` runs a single JMH invocation, so it gets one cooldown at the start.

## Methodology

- **JMH 1.37**, throughput mode (ops/s), 2 forks, 5 × 1 s warmup + 5 × 1 s measurement per benchmark.
  `--quick` drops to 1 fork, 3 + 3 for smoke runs; `--duration` changes the 1 s iteration time.
- **`-prof gc`** supplies `gc.alloc.rate.norm` (bytes/op) — the allocation headline.
- Every benchmark runs in its own forked JVM, so libraries never share JIT profiles.
- Run on an idle machine. Laptop numbers wobble a few percent (thermal, background load); trust ratios
  between libraries and between runs over absolute values.

## Files in this directory

- `run-benchmarks.sh` runs the suite: build, correctness check, JMH per library, then a results file.
- `update-benchmarks.sh` regenerates `BENCHMARKS.md` and the root README summary from a results file.
- `compare-results.sh` diffs two results files.
- `BENCHMARKS.md` is the published report.
- `src/main/java/.../` holds the model records, one JMH class per library, `Libraries`, `Verify` and
  `GenerateFixtures`.
- `src/main/resources/payloads/` holds the checked-in fixtures.
- `thermal/cpu-temp.swift` reads the CPU die temperature for `--cooldown`.
- `results/` holds results files; only `latest.json` is committed.
