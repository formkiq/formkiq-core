#!/bin/bash
# Local revision-bound evidence. Requires Bash 3.2+, Git, and shasum.
set -euo pipefail
export LC_ALL=C GIT_OPTIONAL_LOCKS=0
umask 077

fail() { printf 'workflow-evidence: %s\n' "$*" >&2; exit 2; }
note() { printf '%s\n' "$*" >&2; }
valid_id() { [[ "$1" =~ ^[A-Za-z0-9][A-Za-z0-9_-]*$ ]] || fail "invalid identifier: $1"; }
hash_file() { shasum -a 256 < "$1" | awk '{print $1}'; }
write_value() { printf '%s\0' "$2" > "$1"; }
read_value() { VALUE=; IFS= read -r -d '' VALUE < "$1" || fail "invalid record: $1"; }
canonical_dir() {
  [ -d "$1" ] || fail "directory not found: $1"
  VALUE=$(cd -P -- "$1" && printf '%s/.' "$PWD") || fail "cannot resolve: $1"
  VALUE=${VALUE%/.}
}
git_root() {
  canonical_dir "$1"; local requested=$VALUE found
  found=$(git -C "$requested" rev-parse --show-toplevel && printf '/.') || fail "not a Git worktree: $1"
  found=${found%/.}; found=${found%$'\n'}
  canonical_dir "$found"
  [ "$VALUE" = "$requested" ] || fail "register the repository root, not a subdirectory: $1"
  git -C "$VALUE" rev-parse --verify HEAD >/dev/null || fail "repository needs an initial commit: $1"
}
usage() {
  cat <<'USAGE'
Usage:
  workflow-evidence.sh init DIR --task ID --repo NAME PATH BASE [--repo ...]
      --require CHECK [--require ...] [--input NAME RELATIVE_FILE]
  workflow-evidence.sh capture DIR LABEL
  workflow-evidence.sh run DIR CHECK --phase check|green|red --cwd DIR
      [--report FILE ...] -- COMMAND [ARG ...]
  workflow-evidence.sh review-start DIR LABEL --requirements FILE
      [--supersedes TOKEN --reason FILE]
  workflow-evidence.sh review-finish DIR TOKEN approved|changes-requested --report FILE
  workflow-evidence.sh verify DIR [--index]

DIR must be outside all registered repositories. TOKEN is printed by review-start.
run executes argument arrays, never shell text. Use an explicit shell if needed.
RED records are historical raw failures, not automatic behavioral-failure proof.
verify checks working-tree readiness; --index additionally checks proposed commit content.
USAGE
}

EVIDENCE= LOCKED=0
unlock() { if [ "$LOCKED" = 1 ]; then rmdir "$EVIDENCE/lock" 2>/dev/null || :; fi; }
trap unlock EXIT
load_task() {
  canonical_dir "$1"; EVIDENCE=$VALUE
  [ "$(cat "$EVIDENCE/version" 2>/dev/null)" = 1 ] || fail "unsupported or missing task record"
  mkdir "$EVIDENCE/lock" 2>/dev/null || fail "task is busy (or has a stale lock): $EVIDENCE"
  LOCKED=1
  verify_record "$EVIDENCE/config"
  local required config root count=0
  for config in "$EVIDENCE/config/repos/"*; do
    read_value "$config/path"; root=$VALUE
    case "$EVIDENCE/" in "$root/"*) fail "evidence must remain outside registered repositories";; esac
  done
  for required in "$EVIDENCE/config/required/"*; do [ ! -f "$required" ] || count=$((count + 1)); done
  [ "$count" -gt 0 ] || fail "task has no declared required checks"
}
assert_relative() {
  case "$1" in ''|/*|..|../*|*/../*|*/..|.git|.git/*) fail "input must be a repository-relative source file: $1";; esac
}

# Hash safe ASCII aliases in bounded batches: one Perl process per batch rather
# than per source file, without parsing arbitrary original filenames as text.
hash_aliases() {
  local directory=$1 output=$2 file name
  local batch=()
  : > "$output"
  for file in "$directory/"*; do
    [ -f "$file" ] || [ -L "$file" ] || continue
    name=${file##*/}; batch+=("$name")
    if [ ${#batch[@]} -eq 64 ]; then
      (cd -- "$directory" && shasum -a 256 -- "${batch[@]}") >> "$output"
      batch=()
    fi
  done
  if [ ${#batch[@]} -gt 0 ]; then (cd -- "$directory" && shasum -a 256 -- "${batch[@]}") >> "$output"; fi
}

# A sorted, NUL-delimited content inventory is independent of HEAD/index changes.
# Per-path entry filenames are hashes, avoiding nonportable sort -z and unsafe paths.
scan_repo() {
  local root=$1 out=$2 base=$3 inputs=$4 relative full key kind mode digest row oid
  local subhead subid file entry currentbase nested number=0 quoted value parent
  mkdir -p "$out/entries" "$out/untracked" "$out/hash-inputs" "$out/path-records"
  git -C "$root" ls-files --unmerged -z > "$out/unmerged.nul" || fail "cannot inspect index: $root"
  [ ! -s "$out/unmerged.nul" ] || fail "unresolved index conflicts: $root"
  git -C "$root" rev-parse --verify HEAD > "$out/head" || fail "cannot read HEAD: $root"
  git -C "$root" ls-files --stage -z > "$out/index.nul" || fail "cannot read index: $root"
  git -C "$root" diff --binary --no-ext-diff --no-textconv --cached "$base" -- > "$out/staged.patch" || fail "cannot read staged diff: $root"
  git -C "$root" diff --binary --no-ext-diff --no-textconv -- > "$out/unstaged.patch" || fail "cannot read unstaged diff: $root"
  git -C "$root" diff --binary --no-ext-diff --no-textconv "$base" -- > "$out/change.patch" || fail "cannot read comparison diff: $root"
  git -C "$root" ls-files --cached --others --exclude-standard -z > "$out/paths.nul" || fail "cannot enumerate source: $root"
  git -C "$root" ls-tree -r --name-only -z HEAD >> "$out/paths.nul" || fail "cannot enumerate committed source: $root"
  if [ -f "$inputs" ]; then
    while IFS= read -r -d '' relative; do
      [ -f "$root/$relative" ] || [ -L "$root/$relative" ] || fail "explicit source input missing: $relative"
    done < "$inputs"
    cat "$inputs" >> "$out/paths.nul"
  fi
  : > "$out/path-order"
  while IFS= read -r -d '' relative; do
    assert_relative "$relative"
    number=$((number + 1)); printf -v key '%08d' "$number"
    printf '%s\0' "$relative" > "$out/path-records/$key"
    # %q renders special filename bytes without literal tabs/newlines. It is
    # only a sorting key; raw paths are read from their NUL-delimited record.
    printf '%q\t%s\n' "$relative" "$key" >> "$out/path-order"
  done < "$out/paths.nul"
  sort -t $'\t' -k1,1 -u "$out/path-order" > "$out/path-order.sorted"
  : > "$out/entry-order.nul"
  while IFS=$'\t' read -r quoted key; do
    read_value "$out/path-records/$key"; relative=$VALUE
    full=$root/$relative
    if [ -L "$full" ]; then
      kind=symlink; mode=120000
      readlink "$full" > "$out/hash-inputs/$key" || fail "cannot read symlink: $full"
      digest=
    elif [ -f "$full" ]; then
      [ -r "$full" ] || fail "unreadable source: $full"
      kind=file; mode=100644; [ ! -x "$full" ] || mode=100755
      ln -s "$full" "$out/hash-inputs/$key" || fail "cannot prepare source hash: $full"
      digest=
    elif [ -d "$full" ]; then
      # Gitlinks must be initialized; an untracked nested repository must be registered separately.
      row=
      while IFS= read -r -d '' entry; do row=$entry; break; done < <(git -C "$root" ls-files --stage -z -- ":(literal)$relative")
      if [ -z "$row" ]; then
        while IFS= read -r -d '' entry; do row=$entry; break; done < <(git -C "$root" ls-tree -z HEAD -- "$relative")
      fi
      mode=${row%% *}
      [ "$mode" = 160000 ] || fail "unsupported source directory; register nested repositories explicitly: $full"
      git_root "$full"; nested=$VALUE
      subhead=$(git -C "$nested" rev-parse --verify HEAD) || fail "submodule is not initialized: $full"
      oid=${row#* }; oid=${oid%% *}
      scan_repo "$nested" "$out/submodules/$key" "$subhead" /dev/null
      subid=$REPO_CONTENT_ID
      kind=gitlink
      digest=$(printf '%s\0%s\0%s\0' "$oid" "$subhead" "$subid" | shasum -a 256 | awk '{print $1}')
    elif [ ! -e "$full" ]; then
      # Absence is represented by removal from the actual content set, so committing
      # a deletion does not itself change its already-tested working-tree identity.
      continue
    else
      fail "unsupported source file type: $full"
    fi
    printf '%s\0%s\0%s\0' "$relative" "$kind" "$mode" > "$out/entries/$key"
    if [ "$kind" = gitlink ]; then printf '%s\0' "$digest" >> "$out/entries/$key"; fi
    printf '%s\0' "$key" >> "$out/entry-order.nul"
  done < "$out/path-order.sorted"
  hash_aliases "$out/hash-inputs" "$out/source-hashes"
  while read -r digest key; do
    [[ "$digest" =~ ^[0-9a-f]{64}$ ]] && [[ "$key" =~ ^[0-9a-f]+$ ]] || fail "invalid source hashing result"
    [ -f "$out/entries/$key" ] || fail "source hashing result has no inventory entry"
    printf '%s\0' "$digest" >> "$out/entries/$key"
  done < "$out/source-hashes"
  # These are our own transient aliases, never the source targets they point to.
  find "$out/hash-inputs" \( -type f -o -type l \) -delete
  rmdir "$out/hash-inputs"
  git -C "$root" ls-files --others --exclude-standard -z > "$out/untracked.nul" || fail "cannot enumerate new source: $root"
  while IFS= read -r -d '' relative; do
    full=$root/$relative
    [ -f "$full" ] || [ -L "$full" ] || fail "unsupported new source: $full"
    parent=${relative%/*}; [ "$parent" != "$relative" ] || parent=.
    mkdir -p "$out/untracked/$parent"
    cp -P "$full" "$out/untracked/$relative" || fail "cannot save new source: $full"
  done < "$out/untracked.nul"
  : > "$out/content.nul"
  while IFS= read -r -d '' key; do
    while IFS= read -r -d '' value; do printf '%s\0' "$value"; done < "$out/entries/$key"
  done < "$out/entry-order.nul" >> "$out/content.nul"
  find "$out/entries" -type f -delete
  rmdir "$out/entries"
  find "$out/path-records" -type f -delete
  rmdir "$out/path-records"
  REPO_CONTENT_ID=$(hash_file "$out/content.nul")
  printf '%s\n' "$REPO_CONTENT_ID" > "$out/content.sha256"
  hash_file "$out/index.nul" > "$out/index.sha256"
}

capture() {
  local label=$1 config name root base id
  valid_id "$label"
  SNAPSHOT=$(mktemp -d "$EVIDENCE/snapshots/$label.XXXXXX") || fail "cannot create snapshot"
  : > "$SNAPSHOT/task-content.nul"
  for config in "$EVIDENCE/config/repos/"*; do
    [ -d "$config" ] || continue
    name=${config##*/}
    read_value "$config/path"; root=$VALUE
    read_value "$config/base"; base=$VALUE
    git_root "$root"; [ "$VALUE" = "$root" ] || fail "repository moved: $name"
    scan_repo "$root" "$SNAPSHOT/repos/$name" "$base" "$config/inputs.nul"
    printf '%s\0%s\0%s\0' "$name" "$root" "$REPO_CONTENT_ID" >> "$SNAPSHOT/task-content.nul"
  done
  hash_file "$SNAPSHOT/task-content.nul" > "$SNAPSHOT/content.sha256"
  printf '%s\n' "$label" > "$SNAPSHOT/label"
  date -u '+%Y-%m-%dT%H:%M:%SZ' > "$SNAPSHOT/captured-at"
  printf 'complete\n' > "$SNAPSHOT/complete"
  seal_record "$SNAPSHOT"
}

snapshot_id() {
  [ -f "$1/complete" ] || fail "incomplete snapshot: $1"
  verify_record "$1"
  [ "$(hash_file "$1/task-content.nul")" = "$(cat "$1/content.sha256")" ] || fail "snapshot content inventory mismatch"
  VALUE=$(cat "$1/content.sha256")
  [[ "$VALUE" =~ ^[0-9a-f]{64}$ ]] || fail "invalid snapshot fingerprint"
}

init_task() {
  [ $# -ge 1 ] || fail "init needs an evidence directory"
  local dest=$1 task= config name root base item index=0 required=0
  shift
  local names=() paths=() bases=() input_names=() input_paths=() requirements=()
  while [ $# -gt 0 ]; do
    case "$1" in
      --task) [ $# -ge 2 ] || fail "--task needs a value"; task=$2; shift 2;;
      --repo) [ $# -ge 4 ] || fail "--repo needs NAME PATH BASE"; valid_id "$2"; names+=("$2"); paths+=("$3"); bases+=("$4"); shift 4;;
      --input) [ $# -ge 3 ] || fail "--input needs NAME RELATIVE_FILE"; input_names+=("$2"); input_paths+=("$3"); shift 3;;
      --require) [ $# -ge 2 ] || fail "--require needs CHECK"; valid_id "$2"; requirements+=("$2"); shift 2;;
      *) fail "unknown init option: $1";;
    esac
  done
  [ -n "$task" ] && [ ${#names[@]} -gt 0 ] && [ ${#requirements[@]} -gt 0 ] || fail "init needs --task, --repo, and --require"
  [ ! -e "$dest" ] || fail "evidence directory already exists: $dest"
  while [[ "$dest" = */ ]] && [ "$dest" != / ]; do dest=${dest%/}; done
  name=${dest##*/}; item=${dest%/*}; [ "$item" != "$dest" ] || item=.
  mkdir -p "$item"
  canonical_dir "$item"; dest=$VALUE/$name
  for ((index=0; index<${#names[@]}; index++)); do
    git_root "${paths[$index]}"; paths[$index]=$VALUE
    case "$dest/" in "${paths[$index]}/"*) fail "evidence must be outside registered repositories";; esac
    base=$(git -C "${paths[$index]}" rev-parse --verify "${bases[$index]}^{commit}") || fail "invalid comparison base"
    bases[$index]=$base
  done
  mkdir "$dest"; EVIDENCE=$dest
  mkdir -p "$EVIDENCE/config/repos" "$EVIDENCE/config/required" "$EVIDENCE/snapshots" "$EVIDENCE/runs" "$EVIDENCE/reviews"
  printf '1\n' > "$EVIDENCE/version"; write_value "$EVIDENCE/config/task" "$task"
  for ((index=0; index<${#names[@]}; index++)); do
    name=${names[$index]}; config=$EVIDENCE/config/repos/$name
    [ ! -e "$config" ] || fail "duplicate repository: $name"
    mkdir "$config"; write_value "$config/path" "${paths[$index]}"; write_value "$config/base" "${bases[$index]}"; : > "$config/inputs.nul"
  done
  for ((index=0; index<${#input_names[@]}; index++)); do
    name=${input_names[$index]}; valid_id "$name"; config=$EVIDENCE/config/repos/$name
    [ -d "$config" ] || fail "unknown input repository: $name"
    item=${input_paths[$index]}; assert_relative "$item"
    read_value "$config/path"; root=$VALUE
    [ -f "$root/$item" ] || [ -L "$root/$item" ] || fail "explicit source input missing: $item"
    printf '%s\0' "$item" >> "$config/inputs.nul"
  done
  for item in "${requirements[@]}"; do printf 'required\n' > "$EVIDENCE/config/required/$item"; done
  seal_record "$EVIDENCE/config"
  printf '%s\n' "$EVIDENCE"
}

copy_reports() {
  local target=$1 report index=0
  shift
  mkdir "$target/reports"; : > "$target/reports.nul"
  for report in "$@"; do
    [ -f "$report" ] && [ -r "$report" ] || fail "missing report: $report"
    index=$((index + 1))
    cp -- "$report" "$target/reports/$index"
    printf '%s\0%s\0%s\0' "$report" "$index" "$(hash_file "$target/reports/$index")" >> "$target/reports.nul"
  done
}

record_run() {
  [ $# -ge 1 ] || fail "run needs a check ID"
  local check=$1 phase= cwd= run before after code tee_code=0 item
  local reports=() statuses=()
  valid_id "$check"; shift
  while [ $# -gt 0 ]; do
    case "$1" in
      --phase) [ $# -ge 2 ] || fail "missing phase"; phase=$2; shift 2;;
      --cwd) [ $# -ge 2 ] || fail "missing working directory"; cwd=$2; shift 2;;
      --report) [ $# -ge 2 ] || fail "missing report path"; reports+=("$2"); shift 2;;
      --) shift; break;;
      *) fail "unknown run option: $1";;
    esac
  done
  case "$phase" in check|green|red) :;; *) fail "phase must be check, green, or red";; esac
  [ -n "$cwd" ] && [ $# -gt 0 ] || fail "run needs --cwd and a command after --"
  canonical_dir "$cwd"; cwd=$VALUE
  next_sequence
  run=$(mktemp -d "$EVIDENCE/runs/$check.XXXXXX")
  printf '%s\n' "$NEXT_SEQUENCE" > "$run/sequence"
  write_value "$run/check" "$check"; write_value "$run/phase" "$phase"; write_value "$run/cwd" "$cwd"
  printf '%s\0' "$@" > "$run/argv.nul"
  date -u '+%Y-%m-%dT%H:%M:%SZ' > "$run/started-at"
  capture before; before=$SNAPSHOT; write_value "$run/before" "$before"
  set +e
  (cd -- "$cwd" && "$@") 2>&1 | tee "$run/output.log"
  statuses=("${PIPESTATUS[@]}")
  set -e
  code=${statuses[0]}; tee_code=${statuses[1]}
  printf '%s\n' "$code" > "$run/exit-code"; printf '%s\n' "$tee_code" > "$run/tee-exit-code"
  capture after; after=$SNAPSHOT; write_value "$run/after" "$after"
  date -u '+%Y-%m-%dT%H:%M:%SZ' > "$run/finished-at"
  if [ ${#reports[@]} -gt 0 ]; then copy_reports "$run" "${reports[@]}"; else copy_reports "$run"; fi
  if ! cmp -s "$before/task-content.nul" "$after/task-content.nul"; then
    printf 'source-changed\n' > "$run/outcome"
  elif [ "$tee_code" -ne 0 ]; then printf 'output-failed\n' > "$run/outcome"
  elif [ "$code" -ne 0 ]; then printf 'failed\n' > "$run/outcome"
  else printf 'passed\n' > "$run/outcome"; fi
  # The seal detects later accidental edits; this local record is not an attestation.
  seal_record "$run"
  printf '%s\n' "$run" >&2
  [ "$(cat "$run/outcome")" != source-changed ] || return 3
  [ "$tee_code" -eq 0 ] || return 3
  return "$code"
}

record_manifest() {
  local dir=$1 output=$2 scratch file relative key kind digest entry
  scratch=$(mktemp -d "$EVIDENCE/manifest.XXXXXX")
  find "$dir" \( -type f -o -type l \) -print0 > "$scratch/paths"
  while IFS= read -r -d '' file; do
    [ "$file" != "$dir/seal-input" ] && [ "$file" != "$dir/seal.sha256" ] || continue
    relative=${file#$dir/}; kind=file
    if [ -L "$file" ]; then kind=symlink; digest=$(readlink "$file" | shasum -a 256 | awk '{print $1}'); else digest=$(hash_file "$file"); fi
    key=$(printf '%s' "$relative" | shasum -a 256 | awk '{print $1}')
    printf '%s\0%s\0%s\0' "$relative" "$kind" "$digest" > "$scratch/$key"
  done < "$scratch/paths"
  : > "$output"
  for entry in "$scratch/"*; do [ "${entry##*/}" = paths ] || cat "$entry" >> "$output"; done
  rm -f "$scratch/"*
  rmdir "$scratch"
}
seal_record() {
  record_manifest "$1" "$1/seal-input"
  hash_file "$1/seal-input" > "$1/seal.sha256"
}
verify_record() {
  local dir=$1 expected current
  [ -f "$dir/seal.sha256" ] && [ -f "$dir/seal-input" ] || fail "incomplete evidence: $dir"
  expected=$(cat "$dir/seal.sha256")
  [ "$(hash_file "$dir/seal-input")" = "$expected" ] || fail "modified evidence manifest: $dir"
  current=$(mktemp "$EVIDENCE/verify.XXXXXX")
  record_manifest "$dir" "$current"
  cmp -s "$current" "$dir/seal-input" || fail "missing, added, or modified evidence: $dir"
  rm -f "$current"
}

verify_run_evidence() {
  local run=$1 field snapshot
  verify_record "$run"
  for field in before after; do
    read_value "$run/$field"; snapshot=$VALUE
    snapshot_id "$snapshot"
  done
}

verify_retained_runs() {
  local run
  for run in "$EVIDENCE/runs/"*; do
    [ ! -d "$run" ] || verify_run_evidence "$run"
  done
}

verify_review_run_refs() {
  local review=$1 run digest
  while IFS= read -r -d '' run && IFS= read -r -d '' digest; do
    verify_run_evidence "$run"
    [ "$(cat "$run/seal.sha256")" = "$digest" ] || fail "run evidence changed since review handoff"
  done < "$review/run-records.nul"
}

next_sequence() {
  local record number maximum=0
  for record in "$EVIDENCE/runs/"* "$EVIDENCE/reviews/"*; do
    [ -d "$record" ] || continue
    verify_record "$record"
    number=$(cat "$record/sequence") || fail "missing record sequence"
    [[ "$number" =~ ^[1-9][0-9]*$ ]] || fail "invalid record sequence"
    [ "$number" -le "$maximum" ] || maximum=$number
  done
  NEXT_SEQUENCE=$((maximum + 1))
}

latest_review() {
  local current=$1 review sequence maximum=0
  LATEST_REVIEW=
  for review in "$EVIDENCE/reviews/"*; do
    [ -d "$review" ] || continue
    verify_record "$review"
    [ "$(cat "$review/content.sha256")" = "$current" ] || continue
    read_value "$review/snapshot"; snapshot_id "$VALUE"
    verify_review_run_refs "$review"
    sequence=$(cat "$review/sequence")
    [[ "$sequence" =~ ^[1-9][0-9]*$ ]] || fail "invalid review sequence"
    if [ "$sequence" -gt "$maximum" ]; then maximum=$sequence; LATEST_REVIEW=$review; fi
  done
}

review_start() {
  [ $# -ge 3 ] || fail "review-start needs LABEL --requirements FILE"
  local label=$1 requirements= supersedes= reason= token snapshot config name root current
  shift; valid_id "$label"
  while [ $# -gt 0 ]; do
    [ $# -ge 2 ] || fail "missing review-start option value"
    case "$1" in
      --requirements) requirements=$2;;
      --supersedes) supersedes=$2;;
      --reason) reason=$2;;
      *) fail "unknown review-start option: $1";;
    esac
    shift 2
  done
  [ -f "$requirements" ] || fail "requirements file missing"
  verify_retained_runs
  capture review; snapshot=$SNAPSHOT
  snapshot_id "$snapshot"; current=$VALUE
  latest_review "$current"
  if [ -n "$LATEST_REVIEW" ]; then
    [ "$supersedes" = "${LATEST_REVIEW##*/}" ] && [ -s "$reason" ] || fail "same-content review replacement needs --supersedes latest-token --reason FILE"
  else
    [ -z "$supersedes" ] && [ -z "$reason" ] || fail "no same-content review to supersede"
  fi
  next_sequence
  token=$(mktemp -d "$EVIDENCE/reviews/$label.XXXXXX")
  printf '%s\n' "$NEXT_SEQUENCE" > "$token/sequence"
  write_value "$token/snapshot" "$snapshot"; snapshot_id "$snapshot"; printf '%s\n' "$VALUE" > "$token/content.sha256"
  if [ -n "$supersedes" ]; then printf '%s\n' "$supersedes" > "$token/supersedes"; cp "$reason" "$token/supersession-reason.md"; fi
  cp -- "$requirements" "$token/requirements.md"
  {
    printf '# Review handoff\n\nSnapshot: `%s`\n\n' "$VALUE"
    printf 'Read requirements.md and the source records in: `%s`\n\n' "$snapshot"
    printf 'Include new files saved under each repository snapshot, not only tracked patches.\n\n'
    printf 'Recorded command results (inspect outcomes, phases, and reports): `%s/runs/`\n' "$EVIDENCE"
  } > "$token/handoff.md"
  # Freeze the list of command records supplied to this reviewer.
  : > "$token/run-records.nul"
  for config in "$EVIDENCE/runs/"*; do
    [ -d "$config" ] || continue
    verify_record "$config"
    printf '%s\0%s\0' "$config" "$(cat "$config/seal.sha256")" >> "$token/run-records.nul"
  done
  seal_record "$token"
  printf '%s\n' "${token##*/}"
}

review_finish() {
  [ $# -eq 4 ] && [ "$3" = --report ] || fail "review-finish needs TOKEN VERDICT --report FILE"
  local token=$1 verdict=$2 report=$4 dir=$EVIDENCE/reviews/$1 snapshot expected
  [[ "$token" =~ ^[A-Za-z0-9][A-Za-z0-9_-]*\.[A-Za-z0-9]+$ ]] || fail "invalid review token"
  case "$verdict" in approved|changes-requested) :;; *) fail "invalid review verdict";; esac
  [ -d "$dir" ] || fail "unknown review token"
  [ ! -e "$dir/verdict" ] || fail "review token already completed"
  [ -s "$report" ] || fail "review report is missing or empty"
  verify_record "$dir"
  verify_review_run_refs "$dir"
  read_value "$dir/snapshot"; snapshot=$VALUE; snapshot_id "$snapshot"; expected=$VALUE
  capture review-finish; snapshot_id "$SNAPSHOT"
  [ "$VALUE" = "$expected" ] || fail "source changed after review-start; request a new review"
  cp -- "$report" "$dir/review.md"
  printf '%s\n' "$verdict" > "$dir/verdict"
  date -u '+%Y-%m-%dT%H:%M:%SZ' > "$dir/finished-at"
  seal_record "$dir"
  printf '%s\n' "$token"
}

index_matches_path() {
  local root=$1 path=$2 row= entry mode oid actual_mode actual_oid target
  git -C "$root" ls-files --stage -z -- ":(literal)$path" > "$EVIDENCE/index-entry.nul" || return 1
  while IFS= read -r -d '' entry; do row=$entry; break; done < "$EVIDENCE/index-entry.nul"
  if [ -z "$row" ]; then [ ! -e "$root/$path" ] && [ ! -L "$root/$path" ]; return; fi
  mode=${row%% *}; oid=${row#* }; oid=${oid%% *}
  case "$mode" in
    100644|100755)
      [ -f "$root/$path" ] && [ ! -L "$root/$path" ] || return 1
      actual_mode=100644; [ ! -x "$root/$path" ] || actual_mode=100755
      [ "$mode" = "$actual_mode" ] || return 1
      actual_oid=$(git -C "$root" hash-object --no-filters -- "$root/$path") || return 1;;
    120000)
      [ -L "$root/$path" ] || return 1
      target=$(readlink "$root/$path" && printf '.') || return 1
      target=${target%.}; target=${target%$'\n'}
      actual_oid=$(printf '%s' "$target" | git -C "$root" hash-object --stdin) || return 1;;
    160000)
      actual_oid=$(git -C "$root/$path" rev-parse --verify HEAD) || return 1
      git -C "$root/$path" diff --quiet --ignore-submodules=none HEAD -- || return 1
      git -C "$root/$path" ls-files --others --exclude-standard -z > "$EVIDENCE/index-nested.nul" || return 1
      [ ! -s "$EVIDENCE/index-nested.nul" ] || return 1;;
    *) return 1;;
  esac
  [ "$actual_oid" = "$oid" ]
}

check_index() {
  local strict=$1 config root current path code
  for config in "$EVIDENCE/config/repos/"*; do
    read_value "$config/path"; root=$VALUE
    # Normal local readiness permits unstaged work. A partially staged path is
    # different: the proposed staged edit must not be mistaken for tested bytes.
    git -C "$root" diff --cached --name-only -z --no-renames HEAD -- > "$EVIDENCE/index-check.nul"
    while IFS= read -r -d '' path; do
      if ! index_matches_path "$root" "$path"; then
        fail "staged content differs from verified working content: $root/$path"
      fi
    done < "$EVIDENCE/index-check.nul"
    if [ "$strict" = 1 ]; then
      git -C "$root" diff --quiet --no-ext-diff --no-textconv -- || fail "unstaged content cannot be carried to a proposed commit: $root"
      git -C "$root" ls-files --others --exclude-standard -z > "$EVIDENCE/index-check.nul"
      [ ! -s "$EVIDENCE/index-check.nul" ] || fail "untracked source is absent from proposed commit: $root"
      git -C "$root" ls-files --cached -z > "$EVIDENCE/index-check.nul"
      while IFS= read -r -d '' path; do
        index_matches_path "$root" "$path" || fail "index does not contain the verified bytes or mode: $root/$path"
      done < "$EVIDENCE/index-check.nul"
    fi
  done
}

verify_ready() {
  local strict=0 current required run check phase before found review snapshot approved=0 name record digest latest sequence maximum
  [ $# -le 1 ] || fail "unknown verify arguments"
  if [ $# -eq 1 ]; then [ "$1" = --index ] || fail "unknown verify argument"; strict=1; fi
  verify_retained_runs
  capture verify; snapshot_id "$SNAPSHOT"; current=$VALUE
  check_index "$strict"
  for required in "$EVIDENCE/config/required/"*; do
    [ -f "$required" ] || continue
    name=${required##*/}; latest=; maximum=0
    for run in "$EVIDENCE/runs/$name."*; do
      [ -d "$run" ] || continue
      read_value "$run/phase"; phase=$VALUE
      [ "$phase" != red ] || continue
      read_value "$run/after"; snapshot=$VALUE
      [ "$(cat "$snapshot/content.sha256")" = "$current" ] || continue
      sequence=$(cat "$run/sequence")
      [[ "$sequence" =~ ^[1-9][0-9]*$ ]] || fail "invalid check sequence"
      if [ "$sequence" -gt "$maximum" ]; then maximum=$sequence; latest=$run; fi
    done
    [ -n "$latest" ] || fail "missing current passing required check: $name"
    [ "$(cat "$latest/outcome")" = passed ] && [ "$(cat "$latest/exit-code")" = 0 ] || fail "latest current required check did not pass: $name"
  done
  latest_review "$current"; review=$LATEST_REVIEW
  [ -n "$review" ] || fail "missing current approved review"
  [ -f "$review/verdict" ] || fail "current review has not completed"
  [ "$(cat "$review/verdict")" = approved ] || fail "current review requests changes"
  [ -s "$review/review.md" ] || fail "missing review report"
  write_value "$EVIDENCE/ready-snapshot" "$SNAPSHOT"
  {
    printf '# Workflow evidence summary\n\n'
    read_value "$EVIDENCE/config/task"; printf 'Task: %s\n\n' "$VALUE"
    printf 'Verified and reviewed content: `%s`\n\n' "$current"
    printf 'All declared required checks have current passing evidence; a current review is approved.\n'
    printf 'Historical red runs are raw evidence; their behavioral meaning must be checked separately.\n'
    printf 'Mode: '; if [ "$strict" = 1 ]; then printf 'proposed-index content checked\n'; else printf 'working-tree readiness\n'; fi
    printf '\nRetain this summary in the authorized handoff before discarding temporary evidence.\n'
  } > "$EVIDENCE/summary.md"
  printf 'READY %s\n' "$current"
}

[ $# -gt 0 ] || { usage; exit 2; }
command_name=$1; shift
case "$command_name" in
  help|--help|-h) usage;;
  init) init_task "$@";;
  capture|run|review-start|review-finish|verify)
    [ $# -ge 1 ] || fail "$command_name needs an evidence directory"
    load_task "$1"; shift
    case "$command_name" in
      capture) [ $# -eq 1 ] || fail "capture needs LABEL"; capture "$1"; printf '%s\n' "$SNAPSHOT";;
      run) record_run "$@";;
      review-start) review_start "$@";;
      review-finish) review_finish "$@";;
      verify) verify_ready "$@";;
    esac;;
  *) usage >&2; fail "unknown command: $command_name";;
esac
