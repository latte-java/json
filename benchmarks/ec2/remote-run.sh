#!/usr/bin/env bash

#
# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#
# Runs on the EC2 instance, started by bench.sh. Unpacks the commit bench.sh sent as a git bundle, installs Latte and
# JDK 25, runs run-benchmarks.sh (which builds the library and the benchmarks), and leaves the results in
# ~/bench/export. Exits non-zero if run-benchmarks.sh left a library out.
#
# Usage: remote-run.sh <commit> [run-benchmarks.sh options]
#
# Files in ~/bench that bench.sh reads:
#   pid         this script's process id, while it runs
#   exit-code   this script's exit code, written when it ends
#   export/     the results JSON
#

set -euo pipefail

if [[ $# -lt 1 ]]; then
  echo "Usage: $0 <commit> [run-benchmarks.sh options]" >&2
  exit 1
fi

COMMIT="$1"
shift

WORK="${HOME}/bench"
REPO="${WORK}/json"
EXPORT="${WORK}/export"

echo $$ >"${WORK}/pid"
trap 'echo $? >"${WORK}/exit-code"; rm -f "${WORK}/pid"' EXIT

step() {
  echo ""
  echo "=== [$(date -u +%H:%M:%S)] $* ==="
}

# --- Tools from first boot ---

step "Waiting for the first-boot package install"
# The exit code says how cloud-init as a whole went. What matters here is whether the tools are present.
cloud-init status --wait >/dev/null 2>&1 || true
for cmd in curl git jq; do
  command -v "${cmd}" >/dev/null || {
    echo "ERROR: [${cmd}] is not installed. See /var/log/cloud-init-output.log." >&2
    exit 1
  }
done

# --- Source ---

step "Unpacking commit [${COMMIT}]"
rm -rf "${REPO}" "${EXPORT}"
mkdir -p "${EXPORT}"
git init --quiet "${REPO}"
git -C "${REPO}" fetch --quiet "${WORK}/repo.bundle" HEAD
git -C "${REPO}" checkout --quiet --detach FETCH_HEAD

ACTUAL="$(git -C "${REPO}" rev-parse HEAD)"
if [[ "${ACTUAL}" != "${COMMIT}" ]]; then
  echo "ERROR: The bundle holds commit [${ACTUAL}], expected [${COMMIT}]." >&2
  exit 1
fi

# --- JDK and Latte ---
# The same steps as .github/workflows/test.yml.

step "Installing javaenv, Latte and JDK 25"
export PATH="${HOME}/.local/bin:${PATH}"
curl -fsSL https://lattejava.org/javaenv/install | bash
curl -fsSL https://lattejava.org/cli/install | bash

# One JDK for everything: Latte runs on it, both project.latte files compile with it, and JMH forks it.
javaenv install 25
JAVA_HOME="$(JAVAENV_VERSION=25 javaenv home)"
export JAVA_HOME
export PATH="${JAVA_HOME}/bin:${PATH}"
java -version

# The CI workflow writes this placeholder file before it builds. Nothing is published from here.
mkdir -p "${HOME}/.config/latte"
if [[ ! -f "${HOME}/.config/latte/config.properties" ]]; then
  cat >"${HOME}/.config/latte/config.properties" <<'CONFIG'
latteRepositoryS3AccessKeyID=unused
latteRepositoryS3SecretAccessKey=unused
latteRepositoryS3URL=https://unused.r2.cloudflarestorage.com
CONFIG
fi

# --- Benchmarks ---
# run-benchmarks.sh publishes the library locally (latte int) and builds the benchmarks before it runs them.

step "Running the benchmarks: run-benchmarks.sh $*"
cd "${REPO}/benchmarks"
./run-benchmarks.sh "$@" 2>&1 | tee "${WORK}/suite.log"

# --- Export ---

step "Collecting the results"
FOUND=0
for file in results/*.json; do
  # latest.json is a copy of the run's own file.
  if [[ -e "${file}" && "$(basename "${file}")" != "latest.json" ]]; then
    cp "${file}" "${EXPORT}/"
    echo "  ${file}"
    FOUND=1
  fi
done

if [[ "${FOUND}" -eq 0 ]]; then
  echo "ERROR: run-benchmarks.sh wrote no results file." >&2
  exit 1
fi

# run-benchmarks.sh carries on without a library that fails verification, and still exits 0. The results above are
# exported either way, but a run with gaps must not pass as a complete one.
if grep -E "WARNING: .* failed verification" "${WORK}/suite.log"; then
  echo "ERROR: run-benchmarks.sh left out the libraries above, so the results are incomplete." >&2
  exit 1
fi

step "Done"
