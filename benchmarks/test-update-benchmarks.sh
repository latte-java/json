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
grep -Fx '| Scenario | Library | ops/sec | vs leader | vs Latte |' BENCHMARKS.md
grep -Fx '| a | jackson | 100 | 100 % | 125 % |' BENCHMARKS.md
grep -Fx '| a | latte | 80 | 80 % | 100 % |' BENCHMARKS.md
grep -Fx '| Scenario | Library | bytes/op | vs leader | vs Latte |' BENCHMARKS.md
grep -Fx '| a | latte | 40 | 100 % | 100 % |' BENCHMARKS.md
grep -Fx '| a | jackson | 60 | 150 % | 150 % |' BENCHMARKS.md
grep -Fx '| b | jackson | 50 | 100 % | — |' BENCHMARKS.md
grep -Fx '| b | jackson | 0 | — | — |' BENCHMARKS.md
