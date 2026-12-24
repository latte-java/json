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
cp update-benchmarks.sh BENCHMARKS.md "$work/benchmarks/"
cp ../README.md "$work/"
cd "$work/benchmarks"
mkdir results
echo "{}" > results/latest.json
cat > run.json <<'JSON'
{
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
grep -F '| latte | 100 %' ../README.md
cmp run.json results/latest.json
./update-benchmarks.sh
cmp run.json results/latest.json

# Old results must distinguish a suggested command from a recorded invocation.
grep -Fx '| Setting | Value |' BENCHMARKS.md
grep -Fx 'The original command was not recorded. This example uses the available run settings.' BENCHMARKS.md
if grep -E '^\| .*\*\*(latte|Latte http|latte-jwt)\*\*' BENCHMARKS.md ../README.md; then exit 1; fi

# Preserve the exact command, including a shell-escaped argument.
command='./run-benchmarks.sh --label test\ run'
jq --arg cmd "$command" '.command = $cmd' run.json > recorded.json
mv recorded.json run.json
./update-benchmarks.sh run.json
grep -Fx "$command" BENCHMARKS.md
if grep -F 'original command was not recorded' BENCHMARKS.md; then exit 1; fi
