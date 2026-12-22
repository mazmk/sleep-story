#!/usr/bin/env bash
# Prints the version of the next release: the one in VERSION if it is new, otherwise the next free
# patch number after the highest release in the same major.minor line. A number is never reused.
# Reads the existing tags from standard input, one per line.
set -euo pipefail

base=$(tr -d '[:space:]' < "$(dirname "$0")/../VERSION")
[[ $base =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || { echo "VERSION must be MAJOR.MINOR.PATCH, not '$base'" >&2; exit 1; }
major=${BASH_REMATCH[1]} minor=${BASH_REMATCH[2]} patch=${BASH_REMATCH[3]}

while read -r tag; do
  [[ $tag =~ ^v([0-9]+)\.([0-9]+)\.([0-9]+)$ ]] || continue
  if (( BASH_REMATCH[1] > major || (BASH_REMATCH[1] == major && BASH_REMATCH[2] > minor) )); then
    echo "VERSION is $base but $tag is already released" >&2
    exit 1
  fi
  if (( BASH_REMATCH[1] == major && BASH_REMATCH[2] == minor && BASH_REMATCH[3] >= patch )); then
    patch=$(( BASH_REMATCH[3] + 1 ))
  fi
done
(( minor < 1000 && patch < 1000 )) || { echo "Minor and patch must stay below 1000" >&2; exit 1; }

echo "name=$major.$minor.$patch"
# Android needs an integer that always grows.
echo "code=$(( major * 1000000 + minor * 1000 + patch ))"
