#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#

set -euo pipefail

SOURCE="${BASH_SOURCE[0]}"
while [[ -h ${SOURCE} ]]; do
  SCRIPT_DIR="$(cd -P "$(dirname "${SOURCE}")" >/dev/null && pwd)"
  SOURCE="$(readlink "${SOURCE}")"
  [[ ${SOURCE} != /* ]] && SOURCE="${SCRIPT_DIR}/${SOURCE}"
done
SCRIPT_DIR="$(cd -P "$(dirname "${SOURCE}")" >/dev/null && pwd)"
ROOT_DIR="$(cd "${SCRIPT_DIR}/.." && pwd)"

ALL_LIBRARIES="latte jackson jackson3 gson dsl-json avaje-jsonb"
ALL_SCENARIOS="api deep jwt large numbers strings"
ALL_MODES="serialize deserialize"
LIBRARIES="${ALL_LIBRARIES}"
SCENARIOS="${ALL_SCENARIOS}"
MODES="${ALL_MODES}"
LABEL=""
OUTPUT_DIR="${SCRIPT_DIR}/results"
DURATION=""
QUICK=0
NO_BUILD=0
DO_UPDATE=0
PROFILES=()
INCLUDE=""
COOLDOWN=0
COOLDOWN_PAUSE_S=60
TRIALS=1

usage() {
  echo "Usage: $0 [OPTIONS]"
  echo ""
  echo "Options:"
  echo "  --libraries <list>   Comma-separated library list (default: all)"
  echo "                       Available: ${ALL_LIBRARIES// /, }"
  echo "  --scenarios <list>   Comma-separated scenario list (default: all)"
  echo "                       Available: ${ALL_SCENARIOS// /, }"
  echo "  --modes <list>       Comma-separated mode list (default: serialize,deserialize)"
  echo "  --label <name>       Label for the results file"
  echo "  --output <dir>       Output directory (default: benchmarks/results/)"
  echo "  --duration <time>    Warmup and measurement iteration time (e.g. 2s; default: 1s)"
  echo "  --quick              1 fork, 3 warmup + 3 measurement iterations (smoke runs)"
  echo "  --no-build           Skip 'latte int' and the benchmarks build (reuse build/dist/lib)"
  echo "  --cooldown           Before each library, wait until the CPU is back within 2°C of its temperature"
  echo "                       before the build, so run order gives no library an edge."
  echo "                       On Linux it pauses 60s before each one instead."
  echo "                       Strongly recommended for any run you compare or publish."
  echo "  --cooldown-pause <s> Seconds --cooldown pauses on Linux (default: 60)"
  echo "  --trials <n>         Run the whole suite n times, one library after another each time, and report"
  echo "                       the trial with the median ops/sec for each benchmark (default: 1)"
  echo "  --update             Run update-benchmarks.sh on the results when the run completes"
  echo "  --profile <name>     Add a JMH profiler (repeatable): stack, safepoints, async-profiler, ..."
  echo "                       gc always runs, since allocation is part of every result."
  echo "  --include <regex>    JMH include regex, replacing the one built from the lists above"
  echo "                       (e.g. 'ALatteBenchmark.jwt_deserialize$')"
  echo "  -h, --help           Show this help"
  exit 0
}

# The options this run was started with, recorded in the results so the report can show how to reproduce it.
RUN_COMMAND="./run-benchmarks.sh"
for arg in "$@"; do
  # Quote only what the shell would change. %q alone also escapes the commas in a list.
  [[ "${arg}" =~ ^[A-Za-z0-9_,./:=-]+$ ]] || printf -v arg '%q' "${arg}"
  RUN_COMMAND+=" ${arg}"
done
while [[ $# -gt 0 ]]; do
  case "$1" in
    --libraries) LIBRARIES="${2//,/ }"; shift 2 ;;
    --scenarios) SCENARIOS="${2//,/ }"; shift 2 ;;
    --modes)     MODES="${2//,/ }"; shift 2 ;;
    --label)     LABEL="$2"; shift 2 ;;
    --output)    OUTPUT_DIR="$2"; shift 2 ;;
    --duration)  DURATION="$2"; shift 2 ;;
    --quick)     QUICK=1; shift ;;
    --no-build)  NO_BUILD=1; shift ;;
    --cooldown)  COOLDOWN=1; shift ;;
    --cooldown-pause) COOLDOWN_PAUSE_S="$2"; shift 2 ;;
    --trials)    TRIALS="$2"; shift 2 ;;
    --update)    DO_UPDATE=1; shift ;;
    --profile)   PROFILES+=("$2"); shift 2 ;;
    --include)   INCLUDE="$2"; shift 2 ;;
    -h|--help)   usage ;;
    *)           echo "Unknown option: $1"; usage ;;
  esac
done

if [[ ! "${COOLDOWN_PAUSE_S}" =~ ^[0-9]+$ ]]; then
  echo "ERROR: --cooldown-pause takes a whole number of seconds, not [${COOLDOWN_PAUSE_S}]." >&2
  exit 1
fi
if [[ ! "${TRIALS}" =~ ^[1-9][0-9]*$ ]]; then
  echo "ERROR: --trials takes a whole number of at least 1, not [${TRIALS}]." >&2
  exit 1
fi
if [[ "${COOLDOWN}" -eq 0 && "${QUICK}" -eq 0 ]]; then
  echo "WARNING: Running without --cooldown. Each library starts on a CPU the ones before it heated, so run order" >&2
  echo "can change the ranking. Use --cooldown for any run you compare or publish." >&2
fi

check_command() {
  if ! command -v "$1" &>/dev/null; then
    echo "ERROR: '$1' is not installed or not in PATH."
    exit 1
  fi
}

check_command latte
check_command java
check_command jq

# Prints the hottest CPU die temperature in °C, or nothing when it can't be read. macOS on Apple Silicon only: it runs
# thermal/cpu-temp.swift, compiled into thermal/build/ when the source is newer than the binary.
cpu_temp() {
  local src="${SCRIPT_DIR}/thermal/cpu-temp.swift" tool="${SCRIPT_DIR}/thermal/build/cpu-temp"
  if [[ ! "${tool}" -nt "${src}" ]]; then
    mkdir -p "$(dirname "${tool}")"
    swiftc -O -o "${tool}" "${src}" >/dev/null 2>&1 || return 0
  fi
  "${tool}" 2>/dev/null || true
}

# On macOS, waits until the CPU is back at or below COOLDOWN_LIMIT_C, for at most COOLDOWN_MAX_S, and records the
# temperature the library starts at in COOLDOWN_JSON. Elsewhere, pauses for COOLDOWN_PAUSE_S.
cooldown() {
  local lib="$1" start="${SECONDS}" temp
  if [[ "$(uname -s)" != "Darwin" ]]; then
    echo "    cooldown: pausing ${COOLDOWN_PAUSE_S}s"
    sleep "${COOLDOWN_PAUSE_S}"
    return
  fi
  temp="$(cpu_temp)"
  while awk -v t="${temp}" -v limit="${COOLDOWN_LIMIT_C}" 'BEGIN { exit !(t > limit) }'; do
    if (( SECONDS - start >= COOLDOWN_MAX_S )); then
      echo "    cooldown: still ${temp}°C after $(( SECONDS - start ))s, starting anyway" >&2
      break
    fi
    sleep 15
    temp="$(cpu_temp)"
  done
  echo "    cooldown: ${temp}°C after $(( SECONDS - start ))s"
  COOLDOWN_JSON="$(jq -c --arg l "${lib}" --arg t "${temp}" --argjson w "$(( SECONDS - start ))" \
    '. + [{library: $l, startC: ($t | if . == "" then null else tonumber end), waitedS: $w}]' <<< "${COOLDOWN_JSON}")"
}

benchmark_class() {
  case "$1" in
    latte)       echo "ALatteBenchmark" ;;
    jackson)     echo "JacksonBenchmark" ;;
    jackson3)    echo "Jackson3Benchmark" ;;
    gson)        echo "GsonBenchmark" ;;
    dsl-json)    echo "DslJsonBenchmark" ;;
    avaje-jsonb) echo "AvajeJsonbBenchmark" ;;
    *)       echo ""; return 1 ;;
  esac
}

SUITE_START="${SECONDS}"
echo "=== latte-java json Benchmark Suite (started $(date '+%H:%M:%S')) ==="
echo ""

OS="$(uname -s)"
ARCH="$(uname -m)"
CPU_CORES="$(getconf _NPROCESSORS_ONLN 2>/dev/null || sysctl -n hw.ncpu 2>/dev/null || echo unknown)"
if [[ "${OS}" == "Darwin" ]]; then
  CPU_MODEL="$(sysctl -n machdep.cpu.brand_string 2>/dev/null || echo unknown)"
  RAM_GB="$(( $(sysctl -n hw.memsize 2>/dev/null || echo 0) / 1073741824 ))"
  MACHINE_MODEL="$(system_profiler SPHardwareDataType 2>/dev/null | grep 'Model Name' | sed 's/.*: *//' || echo unknown)"
  OS_VERSION="$(sw_vers -productName 2>/dev/null || echo macOS) $(sw_vers -productVersion 2>/dev/null || echo unknown)"
else
  CPU_MODEL="$(lscpu 2>/dev/null | grep 'Model name' | sed 's/.*: *//' || echo unknown)"
  RAM_GB="$(( $(grep MemTotal /proc/meminfo 2>/dev/null | awk '{print $2}' || echo 0) / 1048576 ))"
  MACHINE_MODEL="$(cat /sys/devices/virtual/dmi/id/product_name 2>/dev/null || echo unknown)"
  if [[ -f /etc/os-release ]]; then
    OS_VERSION="$(. /etc/os-release && echo "${PRETTY_NAME}")"
  else
    OS_VERSION="Linux $(uname -r)"
  fi
fi
JAVA_VERSION="$(java -version 2>&1 | head -1 || echo unknown)"
GIT_COMMIT="$(git -C "${ROOT_DIR}" rev-parse --short HEAD 2>/dev/null || echo unknown)"
GIT_DIRTY=false
if [[ -n "$(git -C "${ROOT_DIR}" status --porcelain --untracked-files=no 2>/dev/null)" ]]; then
  GIT_DIRTY=true
fi

LATTE_VERSION="$(sed -n 's/.*name: "json", version: "\([^"]*\)".*/\1/p' "${ROOT_DIR}/project.latte")"
JACKSON_VERSION="$(sed -n 's/.*com.fasterxml.jackson.core:jackson-databind:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte")"
JACKSON3_VERSION="$(sed -n 's/.*tools.jackson.core:jackson-databind:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte")"
GSON_VERSION="$(sed -n 's/.*gson:gson:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte")"
# dsl-json and avaje-jsonb appear in both the processor and compile groups; take the first match.
DSL_JSON_VERSION="$(sed -n 's/.*com.dslplatform:dsl-json:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte" | head -1)"
AVAJE_JSONB_VERSION="$(sed -n 's/.*io.avaje:avaje-jsonb:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte" | head -1)"
JMH_VERSION="$(sed -n 's/.*jmh-core:\([0-9][0-9.]*\)".*/\1/p' "${SCRIPT_DIR}/project.latte")"

echo "Machine:  ${MACHINE_MODEL}"
echo "OS:       ${OS_VERSION}"
echo "System:   ${OS} ${ARCH}, ${CPU_CORES} cores, ${RAM_GB}GB RAM"
echo "CPU:      ${CPU_MODEL}"
echo "Java:     ${JAVA_VERSION}"
echo "Versions: latte ${LATTE_VERSION}, jackson ${JACKSON_VERSION}, jackson3 ${JACKSON3_VERSION}, gson ${GSON_VERSION}, dsl-json ${DSL_JSON_VERSION}, avaje-jsonb ${AVAJE_JSONB_VERSION}, jmh ${JMH_VERSION}"
echo "Commit:   ${GIT_COMMIT}$([[ "${GIT_DIRTY}" == true ]] && echo " (uncommitted changes)")"
echo ""

# Libraries run one after another, and a fanless laptop slows down as it heats, so without a pause each library would
# start on a machine the ones before it had heated. With --cooldown, before each library the run waits until the
# hottest CPU die sensor is back within COOLDOWN_TOLERANCE_C of its reading here, before the build.
COOLDOWN_TOLERANCE_C=2
COOLDOWN_MAX_S=1800
COOLDOWN_LIMIT_C=""
COOLDOWN_JSON="[]"
if [[ "${COOLDOWN}" -eq 1 && "$(uname -s)" == "Darwin" ]]; then
  # The first call can compile the reader, so let that heat pass before the reference reading.
  cpu_temp >/dev/null
  sleep 15
  START_TEMP="$(cpu_temp)"
  if [[ -z "${START_TEMP}" ]]; then
    echo "ERROR: --cooldown couldn't read the CPU temperature. It needs macOS on Apple Silicon, and swiftc from the"
    echo "Xcode Command Line Tools to build thermal/cpu-temp.swift. Run without --cooldown."
    exit 1
  fi
  COOLDOWN_LIMIT_C="$(awk -v t="${START_TEMP}" -v d="${COOLDOWN_TOLERANCE_C}" 'BEGIN { printf "%.1f", t + d }')"
  echo "--- Cooldown: CPU at ${START_TEMP}°C, so each library starts at or below ${COOLDOWN_LIMIT_C}°C ---"
  echo ""
fi

if [[ "${NO_BUILD}" -eq 0 ]]; then
  echo "--- Publishing the current library tree (latte int at repo root) ---"
  (cd "${ROOT_DIR}" && latte int)
  echo ""

  echo "--- Building the benchmarks project ---"
  (cd "${SCRIPT_DIR}" && latte clean app)
  echo ""
elif [[ ! -d "${SCRIPT_DIR}/build/dist/lib" ]]; then
  echo "ERROR: --no-build needs an earlier build in build/dist/lib. Run once without it."
  exit 1
fi

CLASSPATH="${SCRIPT_DIR}/build/dist/lib/*"

echo "--- Verifying correctness (round-trip cross-matrix) ---"
LIBS_CSV="${LIBRARIES// /,}"
VERIFY_OUT="$(java -cp "${CLASSPATH}" org.lattejava.json.benchmarks.Verify "${LIBS_CSV}" 2>&1)" || true
echo "${VERIFY_OUT}"
PASSING="$(echo "${VERIFY_OUT}" | awk '/^PASS / {print $2}' | tr '\n' ' ')"
for lib in ${LIBRARIES}; do
  if ! echo " ${PASSING} " | grep -q " ${lib} "; then
    echo "WARNING: ${lib} failed verification; excluding it from this run."
  fi
done
LIBRARIES="$(echo "${PASSING}" | xargs || true)"
if [[ -z "${LIBRARIES}" ]]; then
  echo "ERROR: No library passed verification."
  exit 1
fi
echo ""

SCENARIO_ALT="$(echo "${SCENARIOS}" | tr ' ' '|')"
MODE_ALT="$(echo "${MODES}" | tr ' ' '|')"

mkdir -p "${OUTPUT_DIR}"
TIMESTAMP="$(date -u +%Y-%m-%dT%H:%M:%SZ)"
DATE_LABEL="$(date -u +%Y-%m-%dT%H-%M-%SZ)"
if [[ -n "${LABEL}" ]]; then
  RESULT_FILE="${OUTPUT_DIR}/${DATE_LABEL}-${LABEL}.json"
else
  RESULT_FILE="${OUTPUT_DIR}/${DATE_LABEL}.json"
fi
RAW_DIR="$(mktemp -d)"
trap 'rm -rf "${RAW_DIR}"' EXIT

# gc is always on: gc.alloc.rate.norm is the allocation column of every result.
JMH_ARGS=(-prof gc)
if [[ "${QUICK}" -eq 1 ]]; then
  JMH_ARGS+=(-f 1 -wi 3 -i 3)
fi
if [[ -n "${DURATION}" ]]; then
  JMH_ARGS+=(-w "${DURATION}" -r "${DURATION}")
fi
# The length guard keeps macOS bash 3.2 happy under set -u when no profilers are given.
if [[ ${#PROFILES[@]} -gt 0 ]]; then
  for profiler in "${PROFILES[@]}"; do
    [[ "${profiler}" == "gc" ]] || JMH_ARGS+=(-prof "${profiler}")
  done
fi

# Runs JMH for one include regex into a raw results file, after the cooldown when --cooldown is on.
run_jmh() {
  local name="$1" regex="$2" trial="$3"
  local trial_label=""
  if [[ "${TRIALS}" -gt 1 ]]; then
    trial_label=" [trial ${trial}/${TRIALS}]"
  fi
  echo "--- Running JMH (${name})${trial_label}: ${regex} ---"
  if [[ "${COOLDOWN}" -eq 1 ]]; then
    cooldown "${name}"
  fi
  java -cp "${CLASSPATH}" org.openjdk.jmh.Main "${regex}" "${JMH_ARGS[@]}" -rf json -rff "${RAW_DIR}/${name}-${trial}.json"
  echo ""
}

# One JMH run per library, so --cooldown has a gap to cool down in. --include replaces them with a single run.
# With --trials the whole set runs again, so each trial of a library sits at a different point of the run.
for trial in $(seq 1 "${TRIALS}"); do
  if [[ -n "${INCLUDE}" ]]; then
    run_jmh include "${INCLUDE}" "${trial}"
  else
    for lib in ${LIBRARIES}; do
      run_jmh "${lib}" "^org\.lattejava\.json\.benchmarks\.$(benchmark_class "${lib}")\.(${SCENARIO_ALT})_(${MODE_ALT})$" "${trial}"
    done
  fi
done

# A run with --trials has several results for each benchmark. Report the trial with the median ops/sec, so that a
# row's throughput and allocation come from one trial; with an even number of trials that is the lower of the middle
# two. Every trial's ops/sec is kept beside it.
RESULTS_JSON="$(jq '[.[] | (.benchmark | capture("\\.(?<class>ALatte|Jackson3|Jackson|Gson|DslJson|AvajeJsonb)Benchmark\\.(?<scenario>[a-z]+)_(?<mode>serialize|deserialize)$")) as $m | {
  library: ({ALatte: "latte", DslJson: "dsl-json", AvajeJsonb: "avaje-jsonb"}[$m.class] // ($m.class | ascii_downcase)),
  scenario: $m.scenario,
  mode: $m.mode,
  metrics: {
    ops_per_sec: .primaryMetric.score,
    ops_per_sec_error: .primaryMetric.scoreError,
    alloc_bytes_per_op: ((.secondaryMetrics["gc.alloc.rate.norm"] // .secondaryMetrics["·gc.alloc.rate.norm"]).score // null)
  }
}] | [group_by([.library, .scenario, .mode])[] | sort_by(.metrics.ops_per_sec)
  | .[(length - 1) / 2 | floor] + (if length > 1 then {trials_ops_per_sec: map(.metrics.ops_per_sec)} else {} end)]' <(jq -s 'add' "${RAW_DIR}"/*.json))"

jq -n \
  --argjson version 1 \
  --arg timestamp "${TIMESTAMP}" \
  --arg command "${RUN_COMMAND}" \
  --arg os "${OS}" \
  --arg arch "${ARCH}" \
  --arg osVersion "${OS_VERSION}" \
  --arg machineModel "${MACHINE_MODEL}" \
  --arg cpuModel "${CPU_MODEL}" \
  --argjson cpuCores "${CPU_CORES}" \
  --argjson ramGB "${RAM_GB}" \
  --arg javaVersion "${JAVA_VERSION}" \
  --arg jmhVersion "${JMH_VERSION}" \
  --arg latteVersion "${LATTE_VERSION}" \
  --arg jacksonVersion "${JACKSON_VERSION}" \
  --arg jackson3Version "${JACKSON3_VERSION}" \
  --arg gsonVersion "${GSON_VERSION}" \
  --arg dslJsonVersion "${DSL_JSON_VERSION}" \
  --arg avajeJsonbVersion "${AVAJE_JSONB_VERSION}" \
  --arg jmhArgs "${JMH_ARGS[*]}" \
  --argjson trials "${TRIALS}" \
  --arg gitCommit "${GIT_COMMIT}" \
  --argjson gitDirty "${GIT_DIRTY}" \
  --argjson cooldown "${COOLDOWN}" \
  --argjson cooldownPause "${COOLDOWN_PAUSE_S}" \
  --arg cooldownLimit "${COOLDOWN_LIMIT_C}" \
  --argjson cooldownLibraries "${COOLDOWN_JSON}" \
  --argjson results "${RESULTS_JSON}" \
  '{
    version: $version,
    timestamp: $timestamp,
    command: $command,
    system: {
      os: $os, arch: $arch, osVersion: $osVersion, machineModel: $machineModel,
      cpuModel: $cpuModel, cpuCores: $cpuCores, ramGB: $ramGB, javaVersion: $javaVersion
    },
    tools: {
      jmhVersion: $jmhVersion,
      jmhArgs: $jmhArgs,
      trials: $trials,
      libraryVersions: {
        latte: $latteVersion, jackson: $jacksonVersion, jackson3: $jackson3Version, gson: $gsonVersion,
        "dsl-json": $dslJsonVersion, "avaje-jsonb": $avajeJsonbVersion
      }
    },
    git: { commit: $gitCommit, dirty: $gitDirty },
    cooldown: (if $cooldown == 0 then null
               elif $cooldownLimit == "" then { pauseS: $cooldownPause }
               else { limitC: ($cooldownLimit | tonumber), libraries: $cooldownLibraries } end),
    results: $results
  }' > "${RESULT_FILE}"

echo "=== Results written to ${RESULT_FILE} ==="
echo ""

echo "=== Summary ==="
echo ""
printf "%-9s %-10s %-13s %16s %18s\n" "Library" "Scenario" "Mode" "Ops/sec" "Alloc B/op"
printf "%-9s %-10s %-13s %16s %18s\n" "---------" "----------" "-------------" "----------------" "------------------"
echo "${RESULTS_JSON}" | jq -r '.[] | [.library, .scenario, .mode, (.metrics.ops_per_sec | tostring), ((.metrics.alloc_bytes_per_op // 0) | tostring)] | @tsv' | \
  while IFS=$'\t' read -r lib scn mode ops alloc; do
    printf "%-9s %-10s %-13s %16.0f %18.1f\n" "${lib}" "${scn}" "${mode}" "${ops}" "${alloc}"
  done

if [[ "${DO_UPDATE}" -eq 1 ]]; then
  echo ""
  "${SCRIPT_DIR}/update-benchmarks.sh" "${RESULT_FILE}"
fi

SUITE_ELAPSED=$(( SECONDS - SUITE_START ))
echo ""
echo "=== Done ($(( SUITE_ELAPSED / 60 ))m $(( SUITE_ELAPSED % 60 ))s) ==="
