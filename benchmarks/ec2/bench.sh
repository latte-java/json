#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
#
# SPDX-License-Identifier: MIT
#
# Runs the benchmark suite on an EC2 instance made with OpenTofu (main.tf in this directory), copies the results back,
# and removes the instance.
#
# Usage: bench.sh <command> [-- run-benchmarks.sh options]
#
#   all      up, start, wait, fetch, down. Stops before down if any step fails, so the instance can be inspected.
#   up       Create the instance and wait for SSH.
#   start    Send the HEAD commit to the instance and start the benchmarks there.
#   wait     Follow the run until it ends. Safe to interrupt and run again.
#   status   Print where the run is and return.
#   fetch    Copy the results JSON and the run log into benchmarks/results/.
#   down     Destroy everything `up` created.
#   ssh      Open a shell on the instance.
#
# Options after the command go to run-benchmarks.sh on the instance, for example:
#
#   ./bench.sh all
#   ./bench.sh all -- --duration 2s
#   ./bench.sh start -- --libraries latte,jackson --scenarios jwt --quick
#
# Every run gets --cooldown, because the servers or libraries share one instance and run one after another.
# To try another pause: ./bench.sh all -- --cooldown-pause 10
#
# Needs: tofu, ssh, scp, ssh-keygen, git, jq, curl, and AWS credentials in the environment (AWS_PROFILE or
# AWS_ACCESS_KEY_ID and AWS_SECRET_ACCESS_KEY).
#
# How the code gets there: `start` packs the HEAD commit into a git bundle and copies it over SSH, so the commit does
# not have to be pushed and the instance holds no GitHub credentials. The run benchmarks that commit and records its
# hash in the results; uncommitted changes to tracked files stop `start`.
#
# The run is detached from the SSH session, so it keeps going if this machine sleeps or loses its connection.
#
# Cost guard: the instance shuts itself down and terminates 8 hours after boot (max_lifetime_hours in main.tf) even if
# `down` is never run. The rest of what `up` created is free, and stays until `down`.
#
# Settings:
#   BENCH_SSH_CIDR   Address range allowed to SSH in. Default: this machine's public address, looked up at `up`.
#                    If the address changes during a run, run `up` again to update the rule.
#   The region, instance type and lifetime limit are set at the top of main.tf.
#

set -euo pipefail

SOURCE="${BASH_SOURCE[0]}"
while [[ -h ${SOURCE} ]]; do
  SCRIPT_DIR="$(cd -P "$(dirname "${SOURCE}")" >/dev/null && pwd)"
  SOURCE="$(readlink "${SOURCE}")"
  [[ ${SOURCE} != /* ]] && SOURCE="${SCRIPT_DIR}/${SOURCE}"
done
SCRIPT_DIR="$(cd -P "$(dirname "${SOURCE}")" >/dev/null && pwd)"

ROOT="$(cd "${SCRIPT_DIR}/../.." && pwd)"
RESULTS_DIR="${ROOT}/benchmarks/results"
STATE="${SCRIPT_DIR}/.state"
KEY="${STATE}/id_ed25519"
KNOWN_HOSTS="${STATE}/known_hosts"
TFVARS="${SCRIPT_DIR}/bench.auto.tfvars.json"
REMOTE_USER="ubuntu"
HOST=""

SSH_OPTS=(
  -i "${KEY}"
  -o IdentitiesOnly=yes
  -o StrictHostKeyChecking=accept-new
  -o UserKnownHostsFile="${KNOWN_HOSTS}"
  -o ConnectTimeout=10
  -o ServerAliveInterval=30
  -o LogLevel=ERROR
)

# --- Helpers ---

die() {
  echo "ERROR: $*" >&2
  exit 1
}

usage() {
  sed -n '/^# Usage:/,/^#   \.\/bench\.sh start/p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'
  exit "${1:-0}"
}

check_commands() {
  local cmd
  for cmd in "$@"; do
    command -v "${cmd}" >/dev/null || die "[${cmd}] is not installed or not in PATH."
  done
}

tf() {
  tofu -chdir="${SCRIPT_DIR}" "$@"
}

remote() {
  ssh "${SSH_OPTS[@]}" "${REMOTE_USER}@${HOST}" "$@"
}

# The run benchmarks the HEAD commit, so tracked changes that are not committed would be left out without a word.
require_clean_tree() {
  check_commands git
  if [[ -n "$(git -C "${ROOT}" status --porcelain --untracked-files=no)" ]]; then
    die "Tracked files have uncommitted changes. The run benchmarks the HEAD commit, so commit or stash them first."
  fi
}

# Sets HOST to the instance's public address, or stops if there is no instance.
require_host() {
  check_commands tofu ssh scp
  [[ -f "${KEY}" ]] || die "No SSH key at [${KEY}]. Run [$0 up] first."
  HOST="$(tf output -raw public_ip 2>/dev/null || true)"
  [[ -n "${HOST}" ]] || die "No instance found in the OpenTofu state. Run [$0 up] first."
}

# Prints the run's exit code, [running], or [none] when no run was started or it died without an exit code.
run_state() {
  remote 'if [ -f ~/bench/exit-code ]; then cat ~/bench/exit-code;
          elif [ -f ~/bench/pid ] && kill -0 "$(cat ~/bench/pid)" 2>/dev/null; then echo running;
          else echo none; fi'
}

# Prints the last line of the run log that is not blank.
run_progress() {
  remote "tail -c 4000 ~/bench/run.log 2>/dev/null | tr '\r' '\n' | grep -v '^[[:space:]]*\$' | tail -1" || true
}

notice_left_running() {
  local hours
  hours="$(tf output -raw max_lifetime_hours 2>/dev/null || echo "?")"
  {
    echo ""
    echo "The instance was left running. It terminates itself [${hours}] hours after boot."
    echo "  Inspect it:   $0 ssh"
    echo "  Resume:       $0 wait && $0 fetch && $0 down"
    echo "  Remove it:    $0 down"
  } >&2
}

# --- Commands ---

cmd_up() {
  check_commands tofu ssh ssh-keygen jq curl

  mkdir -p "${STATE}"
  chmod 700 "${STATE}"
  if [[ ! -f "${KEY}" ]]; then
    ssh-keygen -q -t ed25519 -N "" -C "latte-json-benchmarks" -f "${KEY}"
  fi

  local cidr="${BENCH_SSH_CIDR:-}"
  if [[ -z "${cidr}" ]]; then
    local address
    address="$(curl -fsS --max-time 10 https://checkip.amazonaws.com | tr -d '[:space:]')"
    [[ "${address}" =~ ^[0-9]+\.[0-9]+\.[0-9]+\.[0-9]+$ ]] ||
      die "Could not look up this machine's public address. Set BENCH_SSH_CIDR."
    cidr="${address}/32"
  fi

  # An auto-loaded variables file, so that `down` gets the same values without being told.
  jq -n --arg cidr "${cidr}" --arg key "$(cat "${KEY}.pub")" '{ssh_cidr: $cidr, public_key: $key}' >"${TFVARS}"

  tf init -input=false
  tf apply -input=false -auto-approve

  # A new instance has a new host key, and may reuse an address seen before.
  rm -f "${KNOWN_HOSTS}"
  require_host

  echo "Waiting for SSH on [${HOST}]. A bare metal instance can take several minutes to boot."
  local attempt
  for attempt in $(seq 1 120); do
    if remote true 2>/dev/null; then
      echo "Instance [$(tf output -raw instance_id)] is ready at [${HOST}]."
      return 0
    fi
    sleep 10
  done
  die "SSH did not come up on [${HOST}] within 20 minutes."
}

cmd_start() {
  require_clean_tree
  require_host

  local state
  state="$(run_state)"
  [[ "${state}" != "running" ]] || die "A run is already in progress. Follow it with [$0 wait]."

  local commit label
  commit="$(git -C "${ROOT}" rev-parse HEAD)"
  label="ec2-$(tf output -raw instance_type | tr '.' '-')"

  echo "Sending commit [${commit}] to [${HOST}]."
  git -C "${ROOT}" bundle create --quiet "${STATE}/repo.bundle" HEAD
  remote 'mkdir -p ~/bench && rm -f ~/bench/exit-code ~/bench/pid'
  scp -q "${SSH_OPTS[@]}" "${STATE}/repo.bundle" "${SCRIPT_DIR}/remote-run.sh" "${REMOTE_USER}@${HOST}:bench/"

  # setsid and nohup detach the run from this SSH session. It must be one command with its own redirects: put behind
  # `cd ... &&`, the remote shell keeps a copy of itself waiting on it with the session's output still open, and ssh
  # does not return until the run ends. The label comes first so that a --label in "$@" wins.
  local args
  args="$(printf '%q ' "${commit}" --label "${label}" --cooldown "$@")"
  remote "nohup setsid bash ~/bench/remote-run.sh ${args} >~/bench/run.log 2>&1 </dev/null &"
  echo "Started. Follow it with [$0 wait]."
}

cmd_status() {
  require_host
  echo "Run state: [$(run_state)]"
  echo "Last line: $(run_progress)"
}

cmd_wait() {
  require_host

  local state="" line last="" failures=0
  while true; do
    if state="$(run_state)"; then
      failures=0
    else
      failures=$((failures + 1))
      if ((failures >= 10)); then
        die "Lost contact with [${HOST}]. It may have reached its lifetime limit and terminated."
      fi
      sleep 30
      continue
    fi

    [[ "${state}" == "running" ]] || break

    line="$(run_progress)"
    if [[ -n "${line}" && "${line}" != "${last}" ]]; then
      echo "[$(date +%H:%M:%S)] ${line}"
      last="${line}"
    fi
    sleep 30
  done

  [[ "${state}" != "none" ]] || die "No run found on [${HOST}]. Start one with [$0 start]."

  if [[ "${state}" != "0" ]]; then
    echo "--- Last lines of the run log ---" >&2
    remote "tail -c 20000 ~/bench/run.log | tr '\r' '\n' | tail -40" >&2 || true
    die "The run failed with exit code [${state}]."
  fi
  echo "The run finished."
}

cmd_fetch() {
  check_commands jq
  require_host

  local staging="${STATE}/export"
  rm -rf "${staging}"
  mkdir -p "${staging}" "${RESULTS_DIR}"

  scp -q "${SSH_OPTS[@]}" "${REMOTE_USER}@${HOST}:bench/export/*.json" "${staging}/" ||
    die "No results on [${HOST}]. Check the run with [$0 status]."
  scp -q "${SSH_OPTS[@]}" "${REMOTE_USER}@${HOST}:bench/run.log" "${staging}/run.log"

  local file name count=0
  for file in "${staging}"/*.json; do
    [[ -e "${file}" ]] || continue
    name="$(basename "${file}")"
    jq -e '(.results | length) > 0' "${file}" >/dev/null ||
      die "Results file [${name}] is not valid JSON or holds no results. Nothing was torn down."

    cp "${file}" "${RESULTS_DIR}/${name}"
    cp "${staging}/run.log" "${RESULTS_DIR}/${name%.json}.log"
    echo "Exported [${RESULTS_DIR}/${name}]"
    printf 'To publish this run from the repository root, run benchmarks/update-benchmarks.sh %q\n' "benchmarks/results/${name}"
    jq -r '.results | group_by(.library)[] | "  \(.[0].library): \(length) results"' "${file}"
    count=$((count + 1))
  done

  ((count > 0)) || die "No results file came back from [${HOST}]."
}

cmd_down() {
  check_commands tofu
  tf destroy -input=false -auto-approve
  rm -f "${KNOWN_HOSTS}"
}

cmd_ssh() {
  require_host
  exec ssh "${SSH_OPTS[@]}" "${REMOTE_USER}@${HOST}"
}

cmd_all() {
  # Checked before anything is created, so a dirty tree costs nothing.
  require_clean_tree
  cmd_up

  # From here an instance exists. If a step fails it stays up for inspection, and this says how to remove it.
  trap notice_left_running EXIT
  cmd_start "$@"
  cmd_wait
  cmd_fetch
  trap - EXIT

  cmd_down
}

# --- Main ---

[[ $# -ge 1 ]] || usage 1
COMMAND="$1"
shift
if [[ "${1:-}" == "--" ]]; then
  shift
fi

case "${COMMAND}" in
  all)       cmd_all "$@" ;;
  up)        cmd_up ;;
  start)     cmd_start "$@" ;;
  wait)      cmd_wait ;;
  status)    cmd_status ;;
  fetch)     cmd_fetch ;;
  down)      cmd_down ;;
  ssh)       cmd_ssh ;;
  -h|--help) usage ;;
  *)         echo "ERROR: Unknown command [${COMMAND}]" >&2; usage 1 ;;
esac
