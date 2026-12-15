---
name: formkiq-core-integration-tests
description: Run Core API, S3, and console integration tests and report total tests plus failure counts by test class.
---

# Core integration tests

Work from the standalone Core checkout. From Platform, use sibling `../formkiq-core`; never run Gradle in Platform's protected Core submodule.

Run only the requested tests, sequentially, using Java 25. Defaults: profile `dev`, region `us-east-2`, environment `integration`; honor user overrides and requested class/method selectors or exclusions. Run integration tests by default and local unit tests only when requested. Disable build scans with `--no-scan` and keep credentials out of output.

Invoking this skill with `run` authorizes its requested Gradle test commands. Execute them without an additional confirmation question. Prefer direct Gradle commands so existing command permissions apply; avoid unnecessary shell wrappers, environment prefixes, logging pipes, or redirections. Capture output through the command tool. Use existing permissions without unnecessary escalation. Host-enforced sandbox approvals still apply: follow the required approval mechanism if blocked, and never bypass it or add a separate conversational confirmation.

This is test execution and reporting only. Do not perform preflight validation, formatting, static analysis, independent review, implementation evidence workflows, or implementation checks. Do not run build/native packaging, deploy resources, or make source changes. Necessary test compilation and normal fixture setup/teardown remain part of the test task. Continue other selected suites after ordinary assertion failures; report setup failures without repairing the environment.

## Run

Run these suites sequentially unless the user selects a narrower scope. Use `--tests 'fully.qualified.Class.method'` or a class selector for focused requests. Honor explicitly requested exclusions without silently adding others.

```sh
./gradlew :apps:lambda-api:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks --no-scan
./gradlew :apps:lambda-s3:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks --no-scan
./gradlew :apps:console:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks --no-scan
```

The API suite's ChatGptRequestTest needs a securely supplied `testchatgptapikey`; console tests use Playwright/Chromium. Report missing dependencies or credentials as setup failures, without provisioning them or changing the deployment. Never expose keys or passwords.

## Report

Read fresh JUnit XML from the owning project's `build/test-results/<task>/TEST-*.xml`. Capture each command's exit status. Archive a phase's results before another invocation overwrites them.

Report only:

- Total tests run (excluding skipped tests), total failures/errors, and skipped count if nonzero.
- A table of failing test classes and the number of failures/errors in each class. Use fully qualified class names when needed to distinguish them.
- A brief setup/build error if tests could not run; do not reuse stale reports or claim zero-test execution passed.
- The full absolute filesystem path to each suite's HTML test report (`build/reports/tests/<task>/index.html`), as plain text in a code block. Do not use Markdown links, file URLs, HTTP links, or a local report server. For multiple phases, print the full path to each archived phase report. If no fresh report was generated, say so instead of outputting a stale report path.

Retain failures across requested suites and report exclusions. Do not diagnose failures, inspect service logs, fix code/configuration, or retry tests unless asked.
Reports are under each `apps/<module>/build/` directory for task `integrationTest`. Report each requested suite and the combined totals; keep failures from earlier suites even when later suites pass.

Resolve report paths from the actual owning project directory, including its module/subproject path. For integration tests, `<task>` is `integrationTest`; for unit tests it is `test`.
For Core, print each requested suite's full absolute report path under the standalone Core checkout: `apps/lambda-api/build/reports/tests/integrationTest/index.html`, `apps/lambda-s3/build/reports/tests/integrationTest/index.html`, and `apps/console/build/reports/tests/integrationTest/index.html`.
