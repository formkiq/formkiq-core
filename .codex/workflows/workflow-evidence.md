# Revision-bound task evidence

Use `scripts/workflow-evidence.sh` for implementation tasks to bind command results and final review to the actual source used. It supports the laptop's Bash 3.2, Git, and `shasum`; it does not require Python, a database, or native builds.

The captain owns one temporary evidence directory outside every participating repository. Register Core, Platform, and the Java SDK when they participate. Do not place evidence inside a registered checkout or the protected Core submodule. Publish the directory location in the task conversation and retain it while active or paused. At completion, put `summary.md` and the relevant check/review details in the final handoff or already-authorized PR/ticket update, then discard scratch evidence when no longer needed. The reusable script and this procedure remain in Git; routine execution logs do not.

## Initialize and declare required checks

Choose the correct comparison base in the implementation plan. The example uses the starting `HEAD`; use the agreed merge base instead if the task already contains commits. Supply a new, nonexistent evidence directory, a task identifier, all participating repositories, and the required final check IDs. The task configuration is sealed; changing scope or the required set needs a new task record with an explicit explanation, not an edited old record.

```bash
bash scripts/workflow-evidence.sh init /private/tmp/formkiq-core-issue-123-evidence \
  --task issue-123 \
  --repo core "$PWD" HEAD \
  --repo sdk "$PWD/../formkiq-client-sdk-java" HEAD \
  --require regression --require quality
```

Register an ignored source input explicitly with `--input REPOSITORY RELATIVE_FILE`. The script includes tracked working files, non-ignored new files, their executable modes and symlink targets, deletions, Gitlink identities, and initialized submodule content. Uninitialized Gitlinks, conflicts, unsupported file types, and unreadable required inputs stop capture. An untracked nested repository must be registered separately. Ignored build outputs are excluded; do not register build/report directories as source. Actual resolved dependency provenance remains the separate F03 concern.

## Capture and run commands

```bash
bash scripts/workflow-evidence.sh capture /private/tmp/formkiq-core-issue-123-evidence before-work
bash scripts/workflow-evidence.sh run /private/tmp/formkiq-core-issue-123-evidence quality \
  --phase check --cwd "$PWD" -- ./gradlew :apps:lambda-api:check
```

Use the actual affected task paths and explicitly include any required formatting, Checkstyle, SpotBugs, and integration tasks not covered by `check`. The example does not authorize skipping applicable checks. Avoid routine `build`, `clean`, native-image packaging, and deployments.

Commands after `--` are argument arrays, not evaluated shell strings. If a shell is needed, invoke it explicitly. Arguments and output are retained; do not pass credentials or other secrets in commands or intentionally log them. `run` returns the command's real exit status even through `tee`. Evidence/output failures or net source changes during verification return nonzero and cannot count as a stable passing check. Before/after comparison does not detect an edit that was made and reverted between scans; do not run source writers beside verification.

Use `--report /absolute/path/to/report.xml` repeatedly to save existing test or analysis reports. A requested missing report blocks completion of the record. A zero exit status records successful execution; F01 does not establish test counts, expected behavior, or whether a required suite ran. The separate test-execution requirements still apply.

For bug fixes and new handlers, record the initial failing execution using `--phase red`, then the post-implementation passing execution using `--phase green` with the same check ID and test. A RED command normally returns nonzero; inspect its report and output before deciding the defect or missing behavior was reproduced. A broken environment or compilation failure is not bug proof. For a new API, complete specification validation and matching SDK regeneration before creating the failing test. Preserve the already prepared contract/client while recording the pre-handler RED state.

RED records are historical and do not need to match final source. Declared final check IDs require a passing `check` or `green` record for current source. For the same ID and content, the latest completed attempt is authoritative; earlier failures remain visible. The script never retries automatically. Explain why a failed attempt was rerun and apply the repository's failure/flake rules rather than retrying until green.

## Review the exact change

After required checks, provide a requirements file and obtain a review token:

```bash
bash scripts/workflow-evidence.sh review-start /private/tmp/formkiq-core-issue-123-evidence final \
  --requirements /private/tmp/issue-123-requirements.md
```

The returned token identifies an immutable handoff containing the exact snapshot, saved comparison/staged/unstaged patches, copied new files, requirements, and the list of available command records. Give that token and its `handoff.md` to the reviewer. The reviewer reads the actual diff, new files, requirements, and check evidence and writes a nonempty review report naming the reviewed content and any finding dispositions.

```bash
bash scripts/workflow-evidence.sh review-finish /private/tmp/formkiq-core-issue-123-evidence final.TOKEN \
  approved --report /private/tmp/issue-123-review.md
```

Use the exact returned token in place of `final.TOKEN`. The alternative verdict is `changes-requested`. A token cannot be completed twice, and the source must still match its original handoff. No caller can silently relabel an old token with the latest source. This records the supplied verdict; it does not authenticate who reviewed the code or make a self-review independent.

If the same source needs another review, explicitly replace the latest token with `review-start ... --supersedes TOKEN --reason /absolute/path/to/explanation.md`. Retain the previous report and explain the rebuttal, cancellation, or renewed review. The new review must resolve applicable earlier blockers in its report; the script does not adjudicate finding legitimacy. For current content, the latest started review is authoritative: a newer pending review or `changes-requested` verdict prevents readiness, even if an older review approved it. Changed source naturally requires a new handoff.

## Final readiness and index content

```bash
bash scripts/workflow-evidence.sh verify /private/tmp/formkiq-core-issue-123-evidence
```

`verify` recomputes current content and requires current passing results for every declared final check, an approved current review, intact configuration, and intact saved evidence. Saved snapshots, reports, patches, and copied new files are integrity-checked. Missing or modified evidence prevents a pass. The script produces `summary.md` only after successful verification; an old summary is historical and must not be treated as a fresh readiness result.

Content identity excludes `HEAD` and ordinary staging metadata so staging or committing identical source does not invalidate a result. `HEAD`, fixed comparison base, index identity, and staged/unstaged patches remain in the audit record. Local readiness permits ordinary unstaged and new files; it rejects partially staged paths whose proposed staged edit differs from the verified working bytes, including a staged deletion whose file still exists. Index comparison checks actual bytes and executable modes even when Git's `core.filemode` hides a mode difference. It never stages, restores, or commits files itself.

Before carrying readiness to a proposed commit, use `verify ... --index`. This additionally requires the index to include the verified tracked and new source; absent/new or unstaged source must not be presented as a verified commit. After a commit containing the same content, normal verification can retain check and review evidence. An unrelated base change or other relevant content change requires renewed verification and review.

This is a local evidence gate, not an approval bypass, merge barrier, or tamper-proof attestation. HIGH-plan approval, version stops, failing-test/scaffolding gates, static-analysis requirements, and Platform submodule protection still apply. No command grants commit, push, PR publication, merge, or deployment authority. CI enforcement belongs to separate work.

## Capture cost

On this laptop, one development-checkout capture was observed at approximately 9.6 seconds and 1.7 MiB for Core (about 2,000 tracked files), and 16.5 seconds and 3.0 MiB for Platform including its initialized Core submodule. These are single local sanity measurements, not portable performance guarantees. Source capture performs no Gradle or native-image work. Each recorded command captures before and after, and review/final verification also capture source; group applicable scoped Gradle tasks in one invocation when practical. Evidence grows with the number of snapshots and saved reports until the ticket's scratch directory is discarded. Register only participating repositories, while retaining all source required for the task's provenance.

## Verify the helper

Run `bash scripts/test-workflow-evidence.sh`. Tests use disposable Git fixtures and keep their temporary evidence for diagnosis. No Gradle, native-image build, AWS service, or production source is needed for these shell-tool tests.
