#!/usr/bin/env bash
# Writes Play "What's new" text for a release tag to <out-dir>/whatsnew-en-US (max 500 characters).
set -euo pipefail

tag="$1" out_dir="$2"
max=500
mkdir -p "$out_dir"
file="$out_dir/whatsnew-en-US"

previous=$(git describe --tags --abbrev=0 --match 'v*' "$tag^" 2>/dev/null || true)
if [[ -z "$previous" ]]; then
  printf 'First test release' > "$file"
  exit 0
fi

notes=$(git log --no-merges --reverse --format='• %s' "$previous..$tag")
[[ -n "$notes" ]] || notes="• Maintenance release"
if (( ${#notes} > max )); then
  notes="${notes:0:max-1}…"
fi
printf '%s' "$notes" > "$file"
