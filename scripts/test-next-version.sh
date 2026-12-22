#!/usr/bin/env bash
# Checks next-version.sh against a temporary VERSION file.
set -euo pipefail

work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
mkdir "$work/scripts"
cp "$(dirname "$0")/next-version.sh" "$work/scripts/"

check() { # VERSION, tags, expected ("" means it must fail)
  echo "$1" > "$work/VERSION"
  local got
  got=$(printf '%b' "$2" | bash "$work/scripts/next-version.sh" 2>/dev/null | paste -sd' ') || got=""
  [[ $got == "$3" ]] || { echo "FAILED: VERSION=$1 tags='$2' gave '$got', expected '$3'"; exit 1; }
}

check 0.1.0 '' 'name=0.1.0 code=1000'
check 0.1.0 'v0.1.0\n' 'name=0.1.1 code=1001'
check 0.1.0 'v0.1.9\nv0.1.10\nv0.1.2\n' 'name=0.1.11 code=1011'
check 0.2.0 'v0.1.10\n' 'name=0.2.0 code=2000'
check 1.0.0 'v0.9.9\nnightly\n' 'name=1.0.0 code=1000000'
check 0.1.0 'v0.2.0\n' ''
check oops '' ''
echo "All version checks passed"
