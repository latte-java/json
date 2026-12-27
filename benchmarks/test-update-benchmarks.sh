#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

# Use case: Publishing a partial run compares each metric with its own leader and Latte.
set -euo pipefail
cd "$(dirname "$0")"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
mkdir "$work/benchmarks"
cp update-benchmarks.sh run-conditions.jq BENCHMARKS.md "$work/benchmarks/"
cp ../README.md "$work/"
cd "$work/benchmarks"
cat > run.json <<'JSON'
{
  "timestamp":"2026-12-23T00:00:00Z",
  "system":{"os":"Linux","arch":"aarch64","osVersion":"Ubuntu","machineModel":"c6g.metal","cpuModel":"Neoverse-N1","cpuCores":64,"ramGB":125,"javaVersion":"openjdk 25"},
  "tools": {"libraryVersions": {}},
  "results": [
    {"scenario":"a","mode":"serialize","library":"latte","metrics":{"ops_per_sec":80,"alloc_bytes_per_op":40}},
    {"scenario":"a","mode":"serialize","library":"jackson","metrics":{"ops_per_sec":100,"alloc_bytes_per_op":60}},
    {"scenario":"b","mode":"serialize","library":"jackson","metrics":{"ops_per_sec":50,"alloc_bytes_per_op":0}}
  ]
}
JSON
./update-benchmarks.sh run.json
grep -Fx '#### a' BENCHMARKS.md
grep -Fx '| # | Library | ops/sec | vs leader | vs latte |' BENCHMARKS.md
grep -Fx '| 1 | jackson | 100 | 100.0 % | 125.0 % |' BENCHMARKS.md
grep -Fx '| 2 | latte | 80 | 80.0 % | 100.0 % |' BENCHMARKS.md
grep -Fx '| # | Library | bytes/op | vs leader | vs latte |' BENCHMARKS.md
grep -Fx '| 1 | latte | 40 | 100.0 % | 100.0 % |' BENCHMARKS.md
grep -Fx '| 2 | jackson | 60 | 150.0 % | 150.0 % |' BENCHMARKS.md
grep -Fx '| 1 | jackson | 50 | 100.0 % | — |' BENCHMARKS.md
grep -Fx '| 1 | jackson | 0 | — | — |' BENCHMARKS.md
grep -Fx '| 1 | latte | 80 | 40 | 100.0 % | 100.0 % |' ../README.md
grep -Fx '| 2 | jackson | 71 | 60 | 88.4 % | 88.4 % |' ../README.md

# A results file is required, and publishing leaves no copy of it behind.
if ./update-benchmarks.sh; then exit 1; fi
if [[ -e results ]]; then exit 1; fi

# Old results must distinguish a suggested command from a recorded invocation.
grep -Fx '| Setting | Value |' BENCHMARKS.md
grep -Fx 'The original command was not recorded. This example uses the available run settings.' BENCHMARKS.md
if grep -E '^\| .*\*\*(latte|Latte http|latte-jwt)\*\*' BENCHMARKS.md ../README.md; then exit 1; fi

# The machine, versions and cooldown read the same in the report and the root README.
for report in BENCHMARKS.md ../README.md; do
  grep -F 'c6g.metal, Neoverse-N1, 64 cores, 125 GB RAM' "$report"
  grep -F 'This run had no cooldown' "$report"
done
grep -Fx '| Cooldown | off |' BENCHMARKS.md
grep -Fx '_Cooldown: off._' ../README.md
jq '.cooldown = {pauseS: 60}' run.json > paused.json
./update-benchmarks.sh paused.json
grep -Fx '| Cooldown | 60 s pause before each library |' BENCHMARKS.md
jq '.cooldown = {limitC: 57.6, libraries: [{library: "first", startC: 57.2, waitedS: 33}]}' run.json > cooled.json
./update-benchmarks.sh cooled.json
grep -Fx '| Cooldown | waited for 57.6 °C or below before each library (started at: first 57.2 °C after 33 s) |' BENCHMARKS.md
if grep -F 'This run had no cooldown' BENCHMARKS.md ../README.md; then exit 1; fi

# Preserve the exact command, including a shell-escaped argument.
command='./run-benchmarks.sh --label test\ run'
jq --arg cmd "$command" '.command = $cmd' run.json > recorded.json
mv recorded.json run.json
./update-benchmarks.sh run.json
grep -Fx "$command" BENCHMARKS.md
grep -Fx "$command" ../README.md
if grep -F 'original command was not recorded' BENCHMARKS.md; then exit 1; fi
