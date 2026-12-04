#!/bin/bash
set -euo pipefail
export LC_ALL=C
TOOL=${WORKFLOW_EVIDENCE_SCRIPT:-$(cd "$(dirname "$0")" && pwd)/workflow-evidence.sh}
BASH_BIN=${BASH_BIN:-/bin/bash}
TEST_ROOT=$(mktemp -d "${TMPDIR:-/private/tmp}/formkiq-evidence-tests.XXXXXX")
CASE= REPO= EV= REPORT= REQUIREMENTS= TOKEN=
we() { "$BASH_BIN" "$TOOL" "$@"; }
die_test() { printf 'FAIL: %s\n' "$*" >&2; return 1; }
expect_failure() {
  if "$@" > "$CASE/expected-failure.log" 2>&1; then
    die_test "command unexpectedly succeeded: $*"; return 1
  fi
}
setup() {
  CASE=$TEST_ROOT/$1
  mkdir -p "$CASE/repo"
  REPO=$CASE/repo; EV=$CASE/evidence; REPORT=$CASE/report.txt; REQUIREMENTS=$CASE/requirements.md
  git -C "$REPO" init -q
  git -C "$REPO" config user.name 'Evidence fixture'
  git -C "$REPO" config user.email 'evidence@example.invalid'
  printf 'before\n' > "$REPO/source.txt"
  printf 'build/\nignored-input\n' > "$REPO/.gitignore"
  git -C "$REPO" add .
  git -C "$REPO" commit -qm baseline
  printf 'report\n' > "$REPORT"
  printf 'Verify fixture behavior.\n' > "$REQUIREMENTS"
  we init "$EV" --task fixture --repo core "$REPO" HEAD --require smoke >/dev/null
}
run_pass() {
  we run "$EV" smoke --phase check --cwd "$REPO" --report "$REPORT" -- /bin/bash -c 'printf "fixture passed\n"' > "$CASE/run.log" 2>&1
}
approve() {
  TOKEN=$(we review-start "$EV" final --requirements "$REQUIREMENTS") || return
  we review-finish "$EV" "$TOKEN" approved --report "$REPORT" >/dev/null
}
ready() { we verify "$EV" > "$CASE/ready.log" 2>&1; }
last_after() {
  local run
  for run in "$EV/runs/"*; do
    [ -f "$run/after" ] || continue
    IFS= read -r -d '' AFTER < "$run/after"
  done
}
test_no_report() {
  setup no-report
  we run "$EV" smoke --phase check --cwd "$REPO" -- /bin/bash -c 'exit 0' > "$CASE/run.log" 2>&1 || return
  approve || return
  ready
}
test_review_token() {
  setup review-token
  run_pass || return
  approve || return
  ready
}
test_missing_snapshot() {
  setup missing-snapshot
  run_pass || return
  approve || return
  last_after
  mv "$AFTER/repos/core/change.patch" "$CASE/removed.patch"
  expect_failure we verify "$EV"
}
test_removed_required() {
  setup removed-required
  run_pass || return
  approve || return
  local required=$EV/required/smoke
  [ ! -f "$EV/config/required/smoke" ] || required=$EV/config/required/smoke
  mv "$required" "$CASE/removed-requirement"
  expect_failure we verify "$EV"
}
test_failed_then_passed() {
  setup failed-then-passed
  expect_failure we run "$EV" smoke --phase check --cwd "$REPO" --report "$REPORT" -- /bin/bash -c 'exit 7' || return
  run_pass || return
  approve || return
  ready
}
test_review_supersession() {
  setup review-supersession
  run_pass || return
  local old
  old=$(we review-start "$EV" first --requirements "$REQUIREMENTS") || return
  we review-finish "$EV" "$old" changes-requested --report "$REPORT" >/dev/null || return
  expect_failure we review-start "$EV" replacement --requirements "$REQUIREMENTS" || return
  printf 'Prior concern was rebutted with evidence; review again.\n' > "$CASE/reason.md"
  TOKEN=$(we review-start "$EV" replacement --requirements "$REQUIREMENTS" --supersedes "$old" --reason "$CASE/reason.md") || return
  we review-finish "$EV" "$TOKEN" approved --report "$REPORT" >/dev/null || return
  ready
}
test_dirty_and_staging() {
  setup dirty-and-staging
  printf 'after\n' > "$REPO/source.txt"
  printf 'new\n' > "$REPO/new file.txt"
  run_pass || return
  approve || return
  ready || return
  expect_failure we verify "$EV" --index || return
  git -C "$REPO" add .
  we verify "$EV" --index > "$CASE/index-ready.log" 2>&1 || return
  git -C "$REPO" commit -qm feature
  ready
}
test_staged_conflict() {
  setup staged-conflict
  printf 'staged\n' > "$REPO/source.txt"
  git -C "$REPO" add source.txt
  printf 'different tested bytes\n' > "$REPO/source.txt"
  run_pass || return
  approve || return
  expect_failure we verify "$EV"
}
test_source_mutation() {
  setup source-mutation
  expect_failure we run "$EV" smoke --phase check --cwd "$REPO" --report "$REPORT" -- /bin/bash -c 'printf "mutation\n" >> source.txt' || return
  expect_failure we verify "$EV"
}
test_stale_review() {
  setup stale-review
  run_pass || return
  TOKEN=$(we review-start "$EV" final --requirements "$REQUIREMENTS") || return
  printf 'new content\n' > "$REPO/source.txt"
  expect_failure we review-finish "$EV" "$TOKEN" approved --report "$REPORT" || return
  expect_failure we verify "$EV"
}
test_exit_status() {
  setup exit-status
  local code=0
  we run "$EV" smoke --phase check --cwd "$REPO" --report "$REPORT" -- /bin/bash -c 'printf "failure output\n"; exit 23' > "$CASE/run.log" 2>&1 || code=$?
  [ "$code" -eq 23 ] || die_test "expected exit 23 through tee, got $code"
}
test_historical_red() {
  setup historical-red
  expect_failure we run "$EV" regression --phase red --cwd "$REPO" --report "$REPORT" -- /bin/bash -c 'exit 1' || return
  printf 'fixed\n' > "$REPO/source.txt"
  run_pass || return
  approve || return
  ready
}
test_untracked_and_special_names() {
  setup untracked-special
  printf 'new\n' > "$REPO/space name.txt"
  printf 'newline\n' > "$REPO/"$'line\nname.txt'
  ln -s source.txt "$REPO/source link"
  run_pass || return
  approve || return
  ready || return
  printf 'changed\n' >> "$REPO/space name.txt"
  expect_failure we verify "$EV"
}
test_mode_and_symlink() {
  setup mode-symlink
  ln -s source.txt "$REPO/source link"
  run_pass || return
  approve || return
  ready || return
  chmod u+x "$REPO/source.txt"
  expect_failure we verify "$EV" || return
  chmod u-x "$REPO/source.txt"
  ready || return
  ln -sf missing-target "$REPO/source link"
  expect_failure we verify "$EV"
}
test_sdk_change() {
  setup sdk-change
  git clone -q --no-hardlinks "$REPO" "$CASE/sdk"
  EV=$CASE/multi-evidence
  we init "$EV" --task fixture --repo core "$REPO" HEAD --repo sdk "$CASE/sdk" HEAD --require smoke >/dev/null || return
  run_pass || return
  approve || return
  ready || return
  printf 'regenerated client\n' >> "$CASE/sdk/source.txt"
  expect_failure we verify "$EV"
}
test_missing_ignored_input() {
  setup missing-ignored
  printf 'registered ignored source\n' > "$REPO/ignored-input"
  EV=$CASE/input-evidence
  we init "$EV" --task fixture --repo core "$REPO" HEAD --require smoke --input core ignored-input >/dev/null || return
  we capture "$EV" initial > "$CASE/capture.log" || return
  mv "$REPO/ignored-input" "$CASE/removed-source"
  expect_failure we capture "$EV" missing
}
test_moved_evidence() {
  setup moved-evidence
  mv "$EV" "$REPO/evidence"
  expect_failure we capture "$REPO/evidence" moved || return
  grep -F 'outside registered repositories' "$CASE/expected-failure.log" >/dev/null || die_test 'moved evidence was not rejected before capture'
}
test_submodule_change() {
  setup submodule-change
  git clone -q --no-hardlinks "$REPO" "$CASE/subsource"
  git -C "$REPO" -c protocol.file.allow=always submodule add -q "$CASE/subsource" vendor/core
  git -C "$REPO" commit -qm 'add fixture submodule'
  run_pass || return
  approve || return
  ready || return
  printf 'submodule edit\n' >> "$REPO/vendor/core/source.txt"
  expect_failure we verify "$EV"
}
test_pending_review_supersession() {
  setup pending-review
  run_pass || return
  approve || return
  local old=$TOKEN
  printf 'A new independent review is being requested.\n' > "$CASE/reason.md"
  TOKEN=$(we review-start "$EV" renewed --requirements "$REQUIREMENTS" --supersedes "$old" --reason "$CASE/reason.md") || return
  expect_failure we verify "$EV" || return
  we review-finish "$EV" "$TOKEN" approved --report "$REPORT" >/dev/null || return
  ready
}
test_staged_deletion_with_working_file() {
  setup staged-delete-kept
  git -C "$REPO" rm --cached -q source.txt
  run_pass || return
  approve || return
  expect_failure we verify "$EV"
}
test_index_mode_mismatch() {
  setup index-mode
  git -C "$REPO" update-index --chmod=+x source.txt
  git -C "$REPO" config core.filemode false
  run_pass || return
  approve || return
  expect_failure we verify "$EV"
}
test_newline_directory() {
  setup newline-directory
  mkdir "$REPO/"$'directory\n'
  printf 'source\n' > "$REPO/"$'directory\n/file.txt'
  run_pass || return
  approve || return
  ready
}
record_historical_red() {
  expect_failure we run "$EV" history --phase red --cwd "$REPO" -- /bin/bash -c 'exit 1' || return
  local run
  for run in "$EV/runs/history."*; do
    IFS= read -r -d '' HISTORY_BEFORE < "$run/before"
    IFS= read -r -d '' HISTORY_AFTER < "$run/after"
  done
  printf 'fixed\n' > "$REPO/source.txt"
  run_pass
}
test_historical_before_integrity() {
  setup historical-before
  record_historical_red || return
  approve || return
  ready || return
  mv "$HISTORY_BEFORE/repos/core/change.patch" "$CASE/removed-before.patch"
  expect_failure we verify "$EV"
}
test_review_start_historical_integrity() {
  setup review-start-history
  record_historical_red || return
  mv "$HISTORY_AFTER/repos/core/change.patch" "$CASE/removed-after.patch"
  expect_failure we review-start "$EV" final --requirements "$REQUIREMENTS"
}
test_review_finish_historical_integrity() {
  setup review-finish-history
  record_historical_red || return
  TOKEN=$(we review-start "$EV" final --requirements "$REQUIREMENTS") || return
  mv "$HISTORY_AFTER/repos/core/change.patch" "$CASE/removed-after.patch"
  expect_failure we review-finish "$EV" "$TOKEN" approved --report "$REPORT"
}

names="no_report review_token missing_snapshot removed_required failed_then_passed review_supersession dirty_and_staging staged_conflict source_mutation stale_review exit_status historical_red untracked_and_special_names mode_and_symlink sdk_change missing_ignored_input moved_evidence submodule_change pending_review_supersession staged_deletion_with_working_file index_mode_mismatch newline_directory historical_before_integrity review_start_historical_integrity review_finish_historical_integrity"
if [ $# -gt 0 ]; then names="$*"; fi
failed=0
for name in $names; do
  if ("test_$name"); then printf 'PASS %s\n' "$name"; else printf 'FAIL %s\n' "$name"; failed=$((failed + 1)); fi
done
printf 'Fixtures retained at %s\n' "$TEST_ROOT"
[ "$failed" -eq 0 ]
