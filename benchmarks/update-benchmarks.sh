#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

# Regenerates the report in benchmarks/BENCHMARKS.md and the summary in the root README.md from one results file
# (default: results/latest.json). Only the text between each file's markers is replaced.

set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"
REPORT="${SCRIPT_DIR}/BENCHMARKS.md"
README="${ROOT_DIR}/README.md"

RESULT_FILE="${1:-${SCRIPT_DIR}/results/latest.json}"
if [[ ! -f "${RESULT_FILE}" ]]; then
  echo "ERROR: ${RESULT_FILE} not found. Run ./run-benchmarks.sh first or pass a results file."
  exit 1
fi
echo "Using ${RESULT_FILE}"

# Shared jq definitions. Libraries and scenarios render in a fixed order (latte first, scenarios small to large);
# anything else in the results file is appended in sorted order.
JQ_DEFS='
  def commas: (round | tostring) as $s | ($s | length) as $n
    | [range(0; $n) | $s[.:. + 1] + (if . < $n - 1 and ($n - . - 1) % 3 == 0 then "," else "" end)] | join("");
  def pct: (. * 100 | commas) + " %";
  def mode_name: {serialize: "Serialize", deserialize: "Deserialize"}[.] // .;
  def ordered($preferred): . as $present | ($preferred | map(select(. as $p | $present | index($p))))
    + ($present - $preferred | sort);
  def libraries: [.results[].library] | unique | ordered(["latte", "jackson", "jackson3", "gson", "dsl-json", "avaje-jsonb"]);
  def scenarios: [.results[].scenario] | unique | ordered(["jwt", "api", "deep", "strings", "numbers", "large"]);
  def modes: [.results[].mode] | unique | ordered(["serialize", "deserialize"]);
  def metric($lib; $scenario; $mode; $key):
    first(.results[] | select(.library == $lib and .scenario == $scenario and .mode == $mode) | .metrics[$key]) // null;
  def geomean: if length == 0 then null else (map(log) | add / length | exp) end;
  # Geometric mean, across scenarios, of this library relative to latte.
  def relative($lib; $mode; $key): . as $r
    | [$r | scenarios[] as $s | [$r | metric($lib; $s; $mode; $key), metric("latte"; $s; $mode; $key)]
       | select(.[0] != null and .[1] != null and .[1] > 0) | .[0] / .[1]]
    | geomean;
  def row: "| " + join(" | ") + " |";
  def summary: . as $r
    | "| Library | " + ([modes[] | "\(mode_name) ops/sec"] + [modes[] | "\(mode_name) alloc"] | join(" | ")) + " |",
      "|:--------|" + ([modes[], modes[] | "--:"] | join("|")) + "|",
      (libraries[] as $l
        | ([$l] + [$r | modes[] as $m | $r | relative($l; $m; "ops_per_sec") | if . == null then "—" else pct end]
            + [$r | modes[] as $m | $r | relative($l; $m; "alloc_bytes_per_op") | if . == null then "—" else pct end]
            | row));
  def versions: .tools.libraryVersions | to_entries | map("\(.key) \(.value)") | join(", ");
  def run_line:
    "\(.timestamp[0:10]) · \(.system.machineModel) (\(.system.cpuModel)) · \(.system.javaVersion)"
    + " · \(versions)";
'

REPORT_BODY="$(mktemp)"
README_BODY="$(mktemp)"
trap 'rm -f "${REPORT_BODY}" "${README_BODY}"' EXIT

jq -r "${JQ_DEFS}"'
  def scenario_label: {
    jwt: "jwt (215 B claims)", api: "api (1.5 KB resource)", deep: "deep (0.8 KB, depth 14)",
    strings: "strings (10 KB escapes/unicode)", numbers: "numbers (13 KB)", large: "large (110 KB, 1,000 records)"
  }[.] // .;
  def mode_title: {serialize: "Serialize (object → byte[])", deserialize: "Deserialize (byte[] → object)"}[.] // .;
  def pct1: (. * 1000 | round) as $n | "\($n / 10 | floor | commas).\($n % 10) %";
  def comparison($base): if $base > 0 then . / $base | pct1 else "—" end;
  # One table per scenario, libraries ranked best first.
  def tables($mode; $key; $unit): . as $r
    | scenarios[] as $s
    | ($r | metric("latte"; $s; $mode; $key)) as $base
    | [$r.results[] | select(.scenario == $s and .mode == $mode and .metrics[$key] != null)
       | {library, value: .metrics[$key]}]
    | sort_by(if $key == "ops_per_sec" then -.value else .value end)
    | .[0].value as $leader
    | "#### \($s | scenario_label)",
      "",
      "| # | Library | \($unit) | vs leader | vs latte |",
      "|--:|:--------|--:|--:|--:|",
      (to_entries[] | .value.library as $l
        | [(.key + 1 | tostring), $l, (.value.value | commas), (.value.value | comparison($leader)), (.value.value | comparison($base))]
        | row),
      "";
  . as $r
  | "## Summary",
    "",
    "Each library relative to latte (latte = 100 %), as the geometric mean across all scenarios. For ops/sec higher is better; for allocation lower is better.",
    "",
    summary,
    "",
    "Each scenario has its own table, ranked best first. **vs leader** compares with the highest throughput or lowest allocation. **vs latte** compares with latte.",
    "Each percentage is the row value divided by the reference value. For example, 125 % allocation means 25 % more bytes per operation.",
    "",
    (modes[] as $m
      | "## \($m | mode_title)",
        "",
        "### Throughput (ops/sec, higher is better)",
        "",
        ($r | tables($m; "ops_per_sec"; "ops/sec")),
        "### Allocation (bytes/op, lower is better)",
        "",
        ($r | tables($m; "alloc_bytes_per_op"; "bytes/op"))),
    "## Run conditions",
    "",
    "| Setting | Value |",
    "|:--|:--|",
    "| Date | \(.timestamp) |",
    "| Machine | \(.system.machineModel), \(.system.cpuModel), \(.system.cpuCores) cores, \(.system.ramGB) GB RAM |",
    "| OS | \(.system.osVersion) (\(.system.arch)) |",
    "| Java | \(.system.javaVersion) |",
    "| Versions | \(versions), JMH \(.tools.jmhVersion) |",
    "| Cooldown | \(if .cooldown == null then "off" else "each library started at or below \(.cooldown.limitC) °C: "
      + ([.cooldown.libraries[] | "\(.library) \(.startC // "?") °C" + (if .waitedS >= 15 then " after \(.waitedS) s" else "" end)]
         | join(", ")) end) |",
    "| JMH args | `\(.tools.jmhArgs // "-prof gc")` (on top of the @Fork/@Warmup/@Measurement defaults in the benchmark classes) |",
    "| Commit | \(.git.commit // "unknown")\(if .git.dirty == true then " (uncommitted changes)" else "" end) |",
    "",
    "### Benchmark command",
    "",
    (if .command then empty else "The original command was not recorded. This example uses the available run settings.", "" end),
    "```bash",
    "cd benchmarks",
    (.command // "./run-benchmarks.sh\(if .cooldown == null then "" else " --cooldown" end)"),
    "./update-benchmarks.sh",
    "```"
' "${RESULT_FILE}" > "${REPORT_BODY}"

jq -r "${JQ_DEFS}"'
  summary,
  "",
  "_\(run_line)._"
' "${RESULT_FILE}" > "${README_BODY}"

# Replaces the lines between the start and end markers in a file, keeping the markers.
replace_between() {
  local file="$1" start="$2" end="$3" body="$4"
  if ! grep -qF "${start}" "${file}" || ! grep -qF "${end}" "${file}"; then
    echo "ERROR: ${file} has no ${start} / ${end} markers."
    exit 1
  fi
  awk -v start="${start}" -v end="${end}" -v body="${body}" '
    index($0, start) { print; print ""; while ((getline line < body) > 0) print line; close(body); print ""; skip = 1; next }
    index($0, end)   { skip = 0 }
    !skip            { print }
  ' "${file}" > "${file}.tmp"
  mv "${file}.tmp" "${file}"
  echo "Updated ${file}"
}

replace_between "${REPORT}" "<!-- BENCHMARKS:START -->" "<!-- BENCHMARKS:END -->" "${REPORT_BODY}"
replace_between "${README}" "<!-- README:PERFORMANCE:START -->" "<!-- README:PERFORMANCE:END -->" "${README_BODY}"

# Keep the original run, including every trial, so the published tables can be regenerated.
mkdir -p "${SCRIPT_DIR}/results"
if [[ ! "${RESULT_FILE}" -ef "${SCRIPT_DIR}/results/latest.json" ]]; then
  cp "${RESULT_FILE}" "${SCRIPT_DIR}/results/latest.json"
fi
echo "Stage the report and its source from the repository root"
echo "git add README.md benchmarks/BENCHMARKS.md benchmarks/results/latest.json"
