#!/usr/bin/env bash
# Tests for release-notes.sh. Run: .github/scripts/release-notes.test.sh
set -u
SCRIPT="$(cd "$(dirname "$0")" && pwd)/release-notes.sh"
fails=0
check() { # name condition-result message
  if [[ $2 -eq 0 ]]; then echo "ok   $1"; else echo "FAIL $1: $3"; fails=$((fails + 1)); fi
}
c() { git -C "$d" -c user.name=t -c user.email=t@t commit -q --allow-empty -m "$1"; }

d=$(mktemp -d); git -C "$d" init -q -b main; c "initial"; git -C "$d" tag v0.9.0
out=$(mktemp -d); (cd "$d" && "$SCRIPT" v0.9.0 "$out"); f="$out/whatsnew-en-US"
check "first release" "$(grep -qx "First test release" "$f"; echo $?)" "$(cat "$f" 2>/dev/null)"

c "Add About screen"
git -C "$d" switch -q -c feature; c "Feature work"; git -C "$d" switch -q main
git -C "$d" -c user.name=t -c user.email=t@t merge -q --no-ff -m "Merge pull request #3 from feature" feature
c "Fix share list"
git -C "$d" tag v0.9.1
(cd "$d" && "$SCRIPT" v0.9.1 "$out")
check "lists subjects" "$(grep -qx "• Add About screen" "$f" && grep -qx "• Fix share list" "$f" && grep -qx "• Feature work" "$f"; echo $?)" "$(cat "$f")"
check "no merge commits" "$(! grep -q "Merge pull request" "$f"; echo $?)" "$(cat "$f")"
check "no old commits" "$(! grep -q "initial" "$f"; echo $?)" "$(cat "$f")"

for i in $(seq 1 40); do c "Change number $i with a reasonably long subject line"; done
git -C "$d" tag v0.9.2
(cd "$d" && "$SCRIPT" v0.9.2 "$out")
len=$(wc -m < "$f")
check "max 500 chars" "$([[ $len -le 500 ]]; echo $?)" "length $len"
check "truncated with …" "$(tail -c 4 "$f" | grep -q "…"; echo $?)" "$(tail -c 40 "$f")"

if [[ $fails -gt 0 ]]; then echo "$fails failed"; exit 1; fi
echo "all passed"
