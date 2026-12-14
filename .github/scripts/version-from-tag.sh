#!/usr/bin/env bash
# Derives versionName/versionCode from a release tag vX.Y.Z (contracts/versioning.md).
# Prints "versionName=…" and "versionCode=…" (GitHub output format); exits 1 with a message on error.
set -euo pipefail

tag="${1:-}"
re='^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]{0,2})\.(0|[1-9][0-9]{0,2})$'
if [[ ! "$tag" =~ $re ]]; then
  echo "invalid tag '$tag': expected vMAJOR.MINOR.PATCH (MINOR and PATCH 0–999, no leading zeros)" >&2
  exit 1
fi
major=${BASH_REMATCH[1]} minor=${BASH_REMATCH[2]} patch=${BASH_REMATCH[3]}
if ((major > 2099)); then
  echo "invalid tag '$tag': MAJOR must be at most 2099 (Play versionCode limit)" >&2
  exit 1
fi

if ! git merge-base --is-ancestor "$tag^{commit}" origin/main 2>/dev/null; then
  echo "tag is not on main: $tag" >&2
  exit 1
fi

previous=$(git tag -l 'v*' --sort=-v:refname | grep -Ev "^${tag//./\\.}\$" | grep -E "$re" | head -n 1 || true)
if [[ -n "$previous" ]]; then
  highest=$(printf '%s\n%s\n' "${previous#v}" "${tag#v}" | sort -V | tail -n 1)
  if [[ "$highest" != "${tag#v}" ]]; then
    echo "$tag is not higher than $previous" >&2
    exit 1
  fi
fi

echo "versionName=$major.$minor.$patch"
echo "versionCode=$((major * 1000000 + minor * 1000 + patch))"
