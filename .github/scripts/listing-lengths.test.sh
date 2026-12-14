#!/usr/bin/env bash
# Checks the Play listing texts against Play's length limits (title 30, short 80, full 4000 characters).
set -u
dir="${1:-$(cd "$(dirname "$0")/../.." && pwd)/fastlane/metadata/android}"
fails=0
check() { # file max
  local len
  if [[ ! -f "$1" ]]; then echo "FAIL missing $1"; fails=$((fails + 1)); return; fi
  len=$(LC_ALL=C.UTF-8 wc -m < "$1")
  if (( len > $2 )); then echo "FAIL $1: $len > $2 characters"; fails=$((fails + 1)); else echo "ok   $1 ($len/$2)"; fi
}
for locale in "$dir"/*/; do
  check "${locale}title.txt" 30
  check "${locale}short_description.txt" 80
  check "${locale}full_description.txt" 4000
done
if [[ $fails -gt 0 ]]; then exit 1; fi
