#!/usr/bin/env bash
# Tests for version-from-tag.sh (contracts/versioning.md). Run: .github/scripts/version-from-tag.test.sh
set -u
SCRIPT="$(cd "$(dirname "$0")" && pwd)/version-from-tag.sh"
fails=0

repo() {
  local dir; dir=$(mktemp -d)
  git -C "$dir" init -q -b main
  git -C "$dir" -c user.name=t -c user.email=t@t commit -q --allow-empty -m one
  git -C "$dir" -c user.name=t -c user.email=t@t commit -q --allow-empty -m two
  git -C "$dir" update-ref refs/remotes/origin/main main
  echo "$dir"
}

expect_ok() { # name dir tag expectedName expectedCode
  local out; out=$(cd "$2" && "$SCRIPT" "$3" 2>&1)
  if [[ $? -eq 0 && "$out" == *"versionName=$4"* && "$out" == *"versionCode=$5"* ]]; then
    echo "ok   $1"
  else
    echo "FAIL $1: $out"; fails=$((fails + 1))
  fi
}

expect_err() { # name dir tag expectedMessage
  local out; out=$(cd "$2" && "$SCRIPT" "$3" 2>&1)
  if [[ $? -ne 0 && "$out" == *"$4"* ]]; then
    echo "ok   $1"
  else
    echo "FAIL $1: $out"; fails=$((fails + 1))
  fi
}

d=$(repo); git -C "$d" tag v0.9.0
expect_ok "first tag" "$d" v0.9.0 0.9.0 9000
expect_ok "re-run same tag" "$d" v0.9.0 0.9.0 9000

d=$(repo); git -C "$d" tag v0.9.0 main~1; git -C "$d" tag v0.9.1
expect_ok "patch" "$d" v0.9.1 0.9.1 9001

d=$(repo); git -C "$d" tag v0.9.1 main~1; git -C "$d" tag v1.0.0
expect_ok "major" "$d" v1.0.0 1.0.0 1000000

d=$(repo); git -C "$d" tag v1.0.0 main~1; git -C "$d" tag v1.2.30
expect_ok "minor+patch" "$d" v1.2.30 1.2.30 1002030

d=$(repo); git -C "$d" tag v0.9.0 main~1; git -C "$d" tag v0.8.0
expect_err "lower version" "$d" v0.8.0 "v0.8.0 is not higher than v0.9.0"

d=$(repo)
for t in 0.9.0 v0.9 v0.9.0-rc1 v01.0.0 v1.1000.0 v2100.0.0; do
  git -C "$d" tag "$t"
  expect_err "invalid $t" "$d" "$t" "invalid tag"
done

d=$(repo)
git -C "$d" switch -q -c side main~1
git -C "$d" -c user.name=t -c user.email=t@t commit -q --allow-empty -m side
git -C "$d" tag v1.0.0
expect_err "not on main" "$d" v1.0.0 "tag is not on main"

if [[ $fails -gt 0 ]]; then echo "$fails failed"; exit 1; fi
echo "all passed"
