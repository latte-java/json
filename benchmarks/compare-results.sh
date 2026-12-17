#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

set -euo pipefail

usage() {
  cat <<'EOF'
Usage: compare-results.sh <baseline.json> <candidate.json> [--threshold N]

Prints a Markdown table of the candidate against the baseline per (library, scenario, mode): ops/sec and
allocation, each with its change in percent. Rows whose ops/sec or allocation moved by at least N percent are
flagged: ▲ better, ▼ worse.

  --threshold N   Flag changes of at least N percent (default: 5)

Exits 1 when any flagged row is worse, so the script can gate a change.
EOF
}

THRESHOLD=5
BASELINE=""
CANDIDATE=""
while [[ $# -gt 0 ]]; do
  case "$1" in
    --threshold) THRESHOLD="$2"; shift 2 ;;
    -h|--help)   usage; exit 0 ;;
    *)
      if   [[ -z "${BASELINE}" ]];  then BASELINE="$1"; shift
      elif [[ -z "${CANDIDATE}" ]]; then CANDIDATE="$1"; shift
      else echo "Unexpected argument: $1" >&2; usage; exit 2; fi ;;
  esac
done

[[ -f "${BASELINE}" ]]  || { echo "Missing baseline: ${BASELINE}" >&2; usage; exit 2; }
[[ -f "${CANDIDATE}" ]] || { echo "Missing candidate: ${CANDIDATE}" >&2; usage; exit 2; }

describe() {
  jq -r '"\(.timestamp) · commit \(.git.commit // "unknown")\(if .git.dirty == true then " (uncommitted changes)" else "" end) · latte \(.tools.libraryVersions.latte)"' "$1"
}
echo "Baseline:  ${BASELINE} ($(describe "${BASELINE}"))"
echo "Candidate: ${CANDIDATE} ($(describe "${CANDIDATE}"))"
echo ""

# Prints the table, then a last line of "REGRESSED" or "OK".
OUTPUT="$(jq -n -r --slurpfile a "${BASELINE}" --slurpfile b "${CANDIDATE}" --argjson t "${THRESHOLD}" '
  def commas: (round | tostring) as $s | ($s | length) as $n
    | [range(0; $n) | $s[.:. + 1] + (if . < $n - 1 and ($n - . - 1) % 3 == 0 then "," else "" end)] | join("");
  def delta($old; $new): if $old == null or $new == null or $old == 0 then null else ($new - $old) / $old * 100 end;
  def fmt: if . == null then "—" else (if . > 0 then "+" else "" end) + (. * 10 | round / 10 | tostring) + " %" end;
  # ops/sec: up is better. Allocation: down is better.
  def flag($ops; $alloc):
    [(if $ops != null and $ops <= -$t then "▼" elif $ops != null and $ops >= $t then "▲" else empty end),
     (if $alloc != null and $alloc >= $t then "▼" elif $alloc != null and $alloc <= -$t then "▲" else empty end)]
    | if index("▼") then "▼" elif index("▲") then "▲" else "" end;
  ($a[0].results | map({key: "\(.library)/\(.scenario)/\(.mode)", value: .metrics}) | from_entries) as $base
  | [$b[0].results[] | . as $r | $base["\(.library)/\(.scenario)/\(.mode)"] as $old | select($old != null)
     | delta($old.ops_per_sec; $r.metrics.ops_per_sec) as $dops
     | delta($old.alloc_bytes_per_op; $r.metrics.alloc_bytes_per_op) as $dalloc
     | {row: "| \(.library) | \(.scenario) | \(.mode) | \($old.ops_per_sec | commas) | \(.metrics.ops_per_sec | commas) | \($dops | fmt) | \($old.alloc_bytes_per_op // 0 | commas) | \(.metrics.alloc_bytes_per_op // 0 | commas) | \($dalloc | fmt) | \(flag($dops; $dalloc)) |",
        worse: (flag($dops; $dalloc) == "▼")}] as $rows
  | "| Library | Scenario | Mode | Ops/sec A | Ops/sec B | Δ ops | Alloc B/op A | Alloc B/op B | Δ alloc | Flag |",
    "|:--|:--|:--|--:|--:|--:|--:|--:|--:|:-:|",
    ($rows[] | .row),
    (if any($rows[]; .worse) then "REGRESSED" else "OK" end)
')"

echo "${OUTPUT}" | sed '$d'
echo ""
echo "A is the baseline, B the candidate. Flagged at ±${THRESHOLD} %. JMH error bars on a laptop are often a few percent."
[[ "$(echo "${OUTPUT}" | tail -1)" == "OK" ]]
