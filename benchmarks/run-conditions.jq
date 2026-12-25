# Copyright (c) 2026 The Latte Project
# SPDX-License-Identifier: MIT
#
# Renders how a benchmark run was made: the machine, the versions, the cooldown and the command. update-benchmarks.sh
# uses it for BENCHMARKS.md and the root README.md. The http, json and jwt repositories hold identical copies, so that
# their reports match. Change all three together.
#
# Arguments:
#   $format     "report" for the table in BENCHMARKS.md, "readme" for the short form in README.md
#   $heading    Markdown heading prefix of the report's run conditions, for example "##"
#   $noun       What the suite compares: "library" or "server"
#   $settings   The measurement settings, in Markdown
#   $fallback   The command to suggest when the run did not record its own

def recorded: if . == null or . == "" or . == "unknown" then "not recorded" else . end;

# The version number in a tool's version line, such as "wrk 4.2.0 [kqueue] Copyright ...".
def number: capture("(?<n>[0-9]+(\\.[0-9]+)+)").n // .;

def machine: .system | "\(.machineModel | recorded), \(.cpuModel), \(.cpuCores) cores, \(.ramGB) GB RAM";
def os: .system | "\(.osVersion // .os) (\(.arch))";
def versions: (.tools // {})
  | [(.libraryVersions // {} | to_entries[] | "\(.key) \(.value)"),
     (.jmhVersion // empty | "JMH \(number)"),
     (.wrkVersion // empty | "wrk \(number)"),
     (.h2loadVersion // empty | select(. != "") | "h2load \(number)")]
  | join(", ") | recorded;
def commit: if .git then "\(.git.commit)\(if .git.dirty then " (uncommitted changes)" else "" end)" else null end | recorded;

def cooldown:
  if .cooldown == null then "off"
  elif .cooldown.pauseS then "\(.cooldown.pauseS) s pause before each \($noun)"
  else "waited for \(.cooldown.limitC) °C or below before each \($noun)" end;
def cooldown_starts:
  [(.cooldown.servers // .cooldown.libraries // [])[]
    | "\(.server // .library) \(.startC // "?") °C\(if .waitedS >= 15 then " after \(.waitedS) s" else "" end)"]
  | if length == 0 then "" else " (started at: \(join(", ")))" end;

def command:
  (if .command then empty
   else "The original command was not recorded. This example uses the available run settings.", "" end),
  "```bash",
  "cd benchmarks",
  (.command // $fallback),
  "./update-benchmarks.sh",
  "```",
  (if .cooldown then empty
   else "", "This run had no cooldown, so run order may have affected the results. Add `--cooldown` when you rerun it." end);

if $format == "readme" then
  "_Benchmark performed \(.timestamp[0:10]) on \(machine)._",
  "_OS: \(os)._",
  "_Java: \(.system.javaVersion)._",
  "_Versions: \(versions)._",
  "_Cooldown: \(cooldown)._",
  "",
  command
else
  "\($heading) Run conditions",
  "",
  "| Setting | Value |",
  "|:--|:--|",
  "| Date | \(.timestamp) |",
  "| Machine | \(machine) |",
  "| OS | \(os) |",
  "| Java | \(.system.javaVersion) |",
  "| Versions | \(versions) |",
  "| Settings | \($settings) |",
  "| Cooldown | \(cooldown)\(cooldown_starts) |",
  "| Commit | \(commit) |",
  "",
  "\($heading)# Benchmark command",
  "",
  command
end
