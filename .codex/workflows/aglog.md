# Development decisions and evidence

Use native `aglog` for new tasks; retain existing historical evidence as-is.
AGENTS.md remains authoritative for planning, API/SDK gates and verification order.
Core-only tasks work independently of Platform and need no protected-Core script.
When Platform participates, follow [its guide](../../../formkiq-platform/.codex/workflows/aglog.md),
including its protected submodule/version gates and live final baseline guard.

## Direct CLI command reference

For user-authorized commit/push of unchanged approved content, reuse its existing
approval/evidence and publish directly under AGENTS.md's Publishing Approved Content
rule. Do not create a new task, rerun checks/review, or require another index gate
solely for publication. The fresh verification/index recipes below apply to new
or changed content requiring verification, not an already approved unchanged diff.

Invoke the `aglog` executable directly. Set `AGLOG_HOME`, `AGLOG_TASK`, and
`AGLOG_SESSION`, or pass `--home`, `--task`, and `--session` explicitly. A configured
`"$AGLOG_BIN"` below is also a direct executable invocation. Do not create per-task
wrapper or driver scripts just to set ledger context, run checks, or read results.
Keep each check's actual argv in the policy and pass it directly after `run --`.

| Purpose | Command |
| --- | --- |
| View task state and recorded checks | `aglog show --json` |
| View ordered history | `aglog timeline --json` |
| Inspect a decision, run, or review record | `aglog show ID --json` |
| Record a material decision | `aglog decision record --input /outside/repos/decision.json --json` |
| Record completed work | `aglog action record --decision ID --description "What changed"` |
| Execute and retain a check | `aglog run --check NAME --decision ID --cwd REPO --report REPORT -- COMMAND ARGUMENTS` |
| Close a decision with evidence | `aglog decision outcome --decision ID --result confirmed --explanation "Result" --evidence RUN_ID` |
| Freeze a review handoff | `aglog review start --json` |
| Record the reviewer's verdict | `aglog review finish --token TOKEN --verdict approved --report REVIEW_FILE` |
| Generate a progress or handoff report | `aglog report --output /outside/repos/report.md` |

Use the setup and ordered verification sections below for prerequisites. Review
commands require the appropriate distinct reviewer session. Core-only final
verification uses the recipe below; Platform-inclusive work must use Platform's
live protected-Core guard immediately before `verify` or `verify --index`.

## Start a task

Use an existing `aglog 0.1.0` executable on PATH or set `AGLOG_BIN`. Record its
version, checksum and known provenance in requirements; a version/checksum alone
does not establish its source build. Do not install or rebuild tools implicitly.

```bash
set -euo pipefail
export AGLOG_BIN="${AGLOG_BIN:-aglog}"
export AGLOG_HOME="$HOME/.local/share/aglog"
export AGLOG_TASK=core-issue-123
"$AGLOG_BIN" --version
```

Keep persistent task history outside all participating repositories. Publish the
home/task, preserve existing dirty work and choose fixed comparison bases. Copy
[the policy example](aglog-policy.example.json) outside the repositories and replace
every placeholder before initialization. Use actual colon project paths, such as
`:adapters:aws:s3:test`, source-set tasks and exact argv/test selectors. Declare all
required checks in order; include applicable integration and static-analysis tasks.
For guidance-only work use scoped checks instead of Java tasks. The CLI's default
empty-check policy is insufficient. Keep initial scope/bases/policy fixed; use a
new task if they change. Do not weaken an active task with `task policy revise`.

```bash
"$AGLOG_BIN" task init --id "$AGLOG_TASK" \
  --repo "core=$PWD" --base core=HEAD \
  --requirements-file /outside/repos/requirements.md \
  --policy-file /outside/repos/policy.json
AGLOG_SESSION=$("$AGLOG_BIN" session start --agent captain \
  --role implementation --harness codex --json | jq -er '.result.id')
export AGLOG_SESSION
```

`HEAD` resolves to a fixed commit. Register the SDK/Platform with their own
`--repo NAME=ABSOLUTE_PATH --base NAME=COMMIT` when they participate. Explicit ignored
source inputs use `--include NAME=relative/path`; do not register build outputs.
Specialists share the home/task/policy and start sessions with `--parent CAPTAIN_ID`.

## Record decisions and verify

Select the verification path in AGENTS.md before declaring checks. For guidance-only
changes, declare syntax/structure, whitespace, and applicable guard checks; use a
focused guidance review for substantive instructions and no Java verification.
For a qualified
Formatting and Cosmetic Checkstyle Exception, declare only the scoped style checks,
whitespace checks, and applicable protected-Core guard. Record eligibility and the
reason tests/SpotBugs are omitted; do not copy full-suite checks from a normal-code
policy. Preserve earlier passing behavioral evidence for cosmetic follow-ups,
without treating stale results as current. A changed fixed policy requires a new
task, preserving history. For a formatting-only task, set `require_review:false`
and `require_different_reviewer:false`; the captain records eligibility and runs
the reduced checks, without `review start`/`review finish` or a reviewer agent.
Do not fabricate a review receipt. Other cosmetic Checkstyle fixes permit review
after the reduced current-content checks pass; mixed reviews ignore formatting-only
hunks and examine the substantive changes.
The normal RED/GREEN and full-suite sequence below applies outside that exception.
Record sensitivity flags using field/file locations, ratings, and redacted context;
never put raw secrets or personal data in rationale or review-report artifacts.

Record material choices before acting with `decision record --input FILE --json`:
title, choice, concise rationale, expected outcome, evidence IDs and rejected
alternatives (or `no_alternative_reason`). Include assumptions/validation plans.
Use returned opaque IDs. `observe` records supporting evidence; `snapshot capture`
binds fresh source. `action record --decision ID --description TEXT` captures work.
Retrospective decisions must disclose their recording mode/reason and capture gaps.

For bugs/new handlers set the focused check's `require_red` and run the same exact
command for behavioral RED before runtime implementation and GREEN afterward:

```bash
red_status=0
"$AGLOG_BIN" run --check focused --phase red --failure-kind behavioral \
  --decision "$decision_id" --cwd "$PWD" --report /absolute/test-report.xml \
  -- ./gradlew :MODULE:test --tests 'package.TestClass.testMethod' || red_status=$?
```

Inspect `red_status`, capture state and report: compilation, setup, skips and unrelated
failures do not establish RED. For new APIs, contract validation/matching SDK
generation precede test creation and RED. Record those prerequisites; if contract
actions precede RED, set `red_before_actions:false` in the initial policy and have
captain/reviewer inspect prerequisite -> RED -> runtime order. Existing API bugs
still require reproduction before contract/client changes. Keep exact version gates.

After implementation run focused GREEN, then entire containing classes, formatting
and static analysis, then full affected suites using declared `run --check NAME`
commands. Every run needs `--decision ID` or `--routine TEXT`. Run `spotlessApply`
as source-writing preparation; if bytes change, repeat focused/class stages before
stable quality/suite checks. `--report FILE` retains required test/analysis reports.
No source writers may run beside checks; all registered source binds each result.

`run` preserves child status when capture completes; capture failure is 125 and
invalid input is 2. Inspect capture state/reports, not exit zero alone. A later
decision citing an unexpected failed run is required before rerunning it. Investigate
incomplete runs and confirm the child stopped before abandonment. Reusing `--key`
replays old results, not fresh execution/readiness; do not reuse verification keys.
See upstream for recovery/idempotency details rather than retrying until green.

Close decisions with evidence-backed `decision outcome`; disposition assumptions.
Use `decision supersede` for replaced approaches, preserving original rationale.
Complete all material records and passing current-source checks before review.

## Review and finish

```bash
review_token=$("$AGLOG_BIN" review start --json | jq -er '.result.id')
"$AGLOG_BIN" show "$review_token" --json
"$AGLOG_BIN" report --output /outside/repos/handoff.md
```

Give the reviewer the token, frozen boundary/content, requirements/policy and
retained source/diffs/new-file/check artifacts. The reviewer starts a distinct
session and writes a nonempty report naming the token/content and finding
dispositions. Retrieve retained bytes with `show --artifact DIGEST --output FILE`.

```bash
test -s /outside/repos/review.md && \
  "$AGLOG_BIN" --session "$reviewer_session" review finish \
    --token "$review_token" --verdict approved --report /outside/repos/review.md
# CORE-ONLY: Platform-inclusive tasks use Platform's guarded recipe instead.
"$AGLOG_BIN" verify --json
# CORE-ONLY: after staging, before presenting a proposed commit:
"$AGLOG_BIN" verify --index --json
"$AGLOG_BIN" report --output /outside/repos/final-report.md
```

For Platform-inclusive tasks, run its original live baseline guard immediately
before each final verification, chained fail-fast outside ledger runs. Plain
verification establishes working readiness; only `--index` validates full staged
content, including partial staging/new files. Same-content staging/commits retain
identity. Source/material evidence changes require renewed affected checks/review;
use `review start --supersedes TOKEN --reason TEXT` for replacement review.
The latest pending/negative review blocks readiness; findings may develop during
open review, but dispositions after completion require a fresh review.

Hand off the fresh result/report, policy, check/review IDs and remaining blockers.
Retain task history after completion. Identities/approvals are declarations; hashes
do not authenticate authors or grant authority. Preserve explicit HIGH approval in
conversation. Keep secrets out of argv/rationale/source/reports; output redaction
does not cover them. Use complete exports for backups; share/summary omit evidence.
Advanced commands: [reviewed upstream README](https://github.com/formkiq/agent-ledger/blob/790b01bd6a7eea8341de2aa8f79e6d1aca5f38e1/README.md).
