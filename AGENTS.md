# Repository Guidelines

## Project Structure & Module Organization
- Multi-module Gradle build (see `settings.gradle`): AWS adapters in `adapters/aws/`, application entry points and the console in `apps/`, business modules in `domain/`, shared code in `libs/`, test infrastructure in `testing/`, and distribution/specification projects in `packaging/`. The shared Lambda request handler remains in `fkq-lambda-core/`.
- Use the actual Gradle project paths, such as `:adapters:aws:s3`, rather than the former flat module names.
- Source lives under each module’s `src/main/java` and `src/main/resources`; tests under `src/test/java` with fixtures in `src/test/resources`.
- Infrastructure templates and assets: `src/main/resources/cloudformation/`, `docs/`, `images/`, `docker/` and `docker-compose*.yml` for local stacks.

## Implementation Planning and Difficulty Approval Gate

- Before any implementation task, the `captain` must investigate the request, assess its difficulty as **LOW**, **MEDIUM**, or **HIGH**, and present an implementation plan in the task conversation. When a normal Codex session owns the work without a spawned captain, the owning agent must perform the same planning and approval process.
- The plan must include the intended behavior, affected repositories/modules/artifacts, the difficulty level and rationale, ordered implementation and specialist assignments, relevant API/SDK/version/failing-test gates, validation commands, and material compatibility or migration risks. Keep routine plans short but concrete; do not create a repository plan file unless requested.
- **LOW:** a localized change following established patterns, with clear behavior and existing test support. **MEDIUM:** a bounded change spanning several components with understood dependencies and an established implementation and verification approach. **HIGH:** a major architectural change, substantial data or compatibility migration, significant changes to authentication/authorization or tenant isolation, complex concurrency or distributed failure behavior, or substantial unresolved design or testing uncertainty. Use the highest applicable level; routine API/SDK coordination alone does not automatically make a change HIGH. Investigate uncertainty using read-only actions; if material uncertainty remains, assess it as HIGH and explain why.
- **If difficulty is HIGH, STOP and escalate to the user for explicit approval of the presented plan before starting implementation.** Explain why it is HIGH, identify key decisions and risks, and ask the user to approve that specific plan. The original ticket or request to implement the feature is not approval of a plan that has not yet been presented. Silence, elapsed time, a tool permission, or a specialist's agreement is not plan approval.
- While HIGH approval is pending, only read-only investigation, planning, and clarification may continue. Do not edit code, tests, API definitions, Gradle settings, or other implementation files; do not run generators, apply formatters, start implementation through another agent, or execute build tasks that change project files. A specialist may investigate in read-only mode but must not begin implementation until the captain communicates the approved scope.
- After explicit approval, record the approved plan and scope in the task conversation and follow the remaining gates in order. Approval does not bypass version mismatches, missing failing tests, substantial new test scaffolding, static-analysis requirements, or Platform's protected-Core rules.
- LOW and MEDIUM work may proceed after presenting the plan without an additional approval request. Reassess when investigation or implementation materially changes scope, risk, or difficulty. If work becomes HIGH, stop further implementation, report what has already changed, and obtain approval of the revised plan. For an already HIGH task, obtain renewed approval before implementing material departures from its approved scope or design.
- The final handoff must include the difficulty, plan status, and any HIGH-plan approval or replanning decisions. The reviewer checks the plan and approval evidence; a final diff alone does not prove that approval preceded implementation.

## Required Development Workflow

Follow these stages for every implementation task. Investigation-only and review-only assignments remain limited to their requested scope and do not authorize implementation or generation.

1. **Establish scope.** Read this file and applicable nested `AGENTS.md` files. Inspect the working tree and preserve unrelated changes. Identify the requested behavior, affected repositories, modules, and public contracts. Resolve paths from the active checkout rather than assuming a developer's home directory.
2. **Investigate.** Trace the relevant request or event flow, existing implementations, and tests. Inspect current Gradle project paths and build configuration before choosing the change. State material assumptions; resolve ambiguity that would change behavior or the scope of work before implementing the dependent change.
3. **Plan and assess difficulty.** Follow the Implementation Planning and Difficulty Approval Gate above. The captain presents the plan and difficulty before implementation; HIGH work stops for explicit user approval before file edits, test creation, generation, or implementation delegation.
4. **Require a failing test.** For every bug fix and new request handler, satisfy the pre-implementation requirements of the Failing Test Gate below before runtime implementation. For a new API, complete contract preparation, validation, the version gate, and Java SDK regeneration before creating the failing handler test. For a bug in an existing API, reproduce the bug before changing its contract or SDK. A missing failing test or substantial new test scaffolding is a STOP condition.
5. **Complete contract changes.** Complete any API Changes stages not already performed before changing runtime implementation. For an existing API bug, these stages follow the failing regression test; for a new API handler, they precede creation of the failing test. The API workflow's STOP conditions halt the task, including downstream implementation; report the blocker rather than bypassing the gate.
6. **Implement.** Make a focused change using existing architecture and conventions. Preserve behavior outside the requested change. Update affected tests, documentation, and infrastructure sources as required; generate derived artifacts using repository tasks. Consider site isolation, authorization, input validation, persistence consistency, resource ownership, and failure handling where affected.
7. **Verify.** Follow the build and testing requirements below. Run focused tests, then affected module suites and required formatting, Checkstyle, and SpotBugs tasks. These checks must pass for affected code; formatting alone is insufficient. Prefer module-scoped `check` tasks and use `./gradlew check` for broader verification; avoid `./gradlew build` and expensive GraalVM tasks unless artifact verification is specifically required. Report failed or unavailable checks with their commands and blocking conditions; never describe an unexecuted check as passing.
8. **Review and resolve.** Review the complete task diff across affected repositories for correctness, security, compatibility, unintended edits, and missing coverage. Use `reviewer` for an independent review when delegation is available and appropriate; otherwise perform the review directly and report that limitation. Resolve concrete findings within scope and rerun checks affected by fixes. Report unresolved findings explicitly.
9. **Hand off.** Report what changed and why, relevant file references, checks and results, and remaining risks or blockers. Include pre-implementation failing test and post-implementation passing results for bug fixes and new request handlers, and SDK versions and generation results for API changes. Do not declare the task complete while a required stage is blocked or a required check remains unverified.

## Agent Responsibilities

- `captain` creates the implementation plan, assesses difficulty, obtains approval before HIGH implementation, and owns the complete development task, including general implementation, request handlers, domain logic, adapters, integration, and the final handoff.
- `api` owns OpenAPI contract changes, generated specifications, the SDK version gate, and Java SDK regeneration. It follows the API Changes workflow below and hands the validated contract and SDK results back for runtime implementation.
- `reviewer` reviews the assigned diff and reports evidence-backed findings without editing repository files. It uses the existing strict review guidance in `.codex/code-review-strict.md`.
- These agent definitions are in `.codex/agents/`. Required procedures live in this file so they apply to ordinary Codex sessions as well as custom agents; do not duplicate the API procedure in agent definitions.
- Custom agent files do not execute a pipeline automatically. The agent owning the task chooses specialists when useful, supplies the scope, affected repositories, review baseline, and expected handoff, and checks their results. Follow the Failing Test Gate for ordering: new API contract and SDK work precedes creation of a failing handler test, while an existing API bug is reproduced before its contract or SDK is changed. Runtime implementation follows the failing test; final review, resolution, and verification follow implementation.
- When delegating work, assign clear file ownership and avoid concurrent edits to the same files. Do not begin implementation against a pending API contract or continue past a specialist's STOP condition. If delegation is unavailable, perform the same required workflow directly and report that specialists were not used.

## Revision-Bound Verification and Review Evidence

- For implementation tasks, the captain must read `.codex/workflows/workflow-evidence.md` and use `scripts/workflow-evidence.sh` to keep temporary per-ticket evidence outside all participating repositories. Declare the participating repositories, fixed comparison bases, and required final check IDs before recording results; preserve existing dirty work.
- When the Failing Test Gate applies, capture the pre-implementation failing test as historical RED evidence. Bind final passing checks and the reviewer handoff/verdict to the exact working content, including new files and generated API/SDK changes. This evidence does not replace the failing-test gate or prove failure semantics automatically.
- Run the helper's `verify` before final readiness and `verify --index` before carrying evidence to a proposed commit. Missing, failed, corrupted, or stale required evidence blocks readiness. Include the generated summary in the final handoff. Identical-content staging/commits may retain evidence; actual source or generated-client changes require affected checks and review to be renewed.

## Failing Test Gate for Bug Fixes and New Request Handlers

1. For a **new API**, first complete the API Changes workflow below: edit source definitions, generate and validate specifications, pass the SDK version gate, and regenerate the Java SDK from the local JWT specification. Only after successful regeneration may the failing test for the new request handler be created. This contract and SDK preparation does not authorize runtime handler implementation.
2. Before attempting any **bug fix** or implementing any **new request handler**, add a focused test expressing the expected behavior. For a bug, reproduce the reported defect against the existing implementation. For a new handler, demonstrate that the requested behavior is missing. Prefer an existing test class, fixtures, API request builders, and local test infrastructure. For a new API, use the regenerated client when creating the test. Test-only setup changes may support the test; do not implement or change runtime production behavior to enable it. For an existing API bug, do not change contract definitions or regenerate the SDK before reproducing the bug.
3. Run the new test before changing runtime implementation and confirm it fails because of the reported bug or missing handler behavior. A compilation error, unavailable dependency or service, unrelated failure, skipped test, or test that already passes does not satisfy this gate. Record the test name, exact command, and relevant failure output. For a new API, record that SDK regeneration succeeded before test creation.
4. If a meaningful failing test cannot be created and run, STOP and report why and what is needed. If it requires substantial NEW scaffolding, such as a new test harness, framework, service infrastructure, or extensive fixture machinery, STOP and describe that scaffolding before building it or attempting implementation. If uncertain whether the scaffolding is substantial, report that uncertainty and stop rather than silently expanding the task.
5. Only after the test has demonstrably failed for the intended reason may runtime implementation begin. For an existing API bug that requires contract changes, reproduce the bug first, then complete the API Changes workflow before runtime implementation. Do not begin or delegate runtime implementation while the failing-test gate is pending or blocked. Do not create a new API's handler test while its contract or SDK generation is pending or blocked.
6. After implementation, rerun the same test and confirm it passes without weakening its assertion or changing the expected behavior to accommodate a defect. Then run the affected suites and required checks. Include the before-and-after results and relevant generation sequence in the handoff so the reviewer can verify the order. A test added only after implementation does not satisfy this process.

## API Changes (Required Order)

1. Treat the OpenAPI definitions as the source of truth for every API contract.
   For existing API bug fixes, first reproduce the bug using the Failing Test
   Gate above. For a new API, complete this API workflow before creating the
   failing request-handler test, then satisfy the gate before runtime implementation.
   Make API contract changes in the source definitions first, before changing
   implementation or generated clients. In this checkout, the split sources
   live under src/main/resources/cloudformation/api/, including openapi.gotmpl
   and partials/. If their location changes, inspect packaging/openapi/build.gradle
   to find the authoritative inputs; do not edit generated docs as source.
2. From the FormKiQ Core repository root, run ./gradlew validateOpenApiSpecs.
   This generates the complete specifications in docs/openapi/ and validates
   them. Resolve generation or validation failures before continuing. Inspect
   the generated changes, including docs/openapi/openapi-jwt.yaml.
3. After updating and validating the docs, locate the sibling repository
   ../formkiq-client-sdk-java relative to the FormKiQ Core checkout root.
   If it is missing, STOP and report the missing repository.
4. Compare the SDK repository's project version in its build.gradle with the
   com.formkiq:client dependency version actually used by FormKiQ Core. Resolve
   the dependency from Core's build configuration; currently it is the
   formkiq-client version in gradle/libs.versions.toml. Compare exact versions,
   including any -SNAPSHOT suffix. Do not compare against Core's own release
   version or the OpenAPI info.version instead of the SDK dependency version.
5. If the versions differ or either version cannot be determined, STOP the task
   and report both values (or the missing value) and their source files. Do not
   run SDK generation, switch branches, or change versions to bypass this gate.
6. Only when the versions match, read any applicable AGENTS.md instructions in
   the SDK repository, inspect its working tree and generate.sh, and preserve
   unrelated work. The script regenerates src/ and restores some build files;
   if existing changes would be overwritten, STOP and report that blocker.
7. Set the shell variable formkiq_core_root to the absolute FormKiQ Core checkout root. From
   the SDK repository root, run:
   `OPENAPI_SPEC="$formkiq_core_root/docs/openapi/openapi-jwt.yaml" ./generate.sh`
   Set OPENAPI_SPEC explicitly to the newly generated local JWT specification;
   do not use the script's default remote specification. If generation or its
   build fails, resolve the failure within scope or report the blocker.
8. Inspect the SDK diff and report the validated contract and SDK results to
   the task owner. For a new API, next create and run the failing handler test
   using the regenerated client. Runtime implementation can begin only after
   the required pre-implementation test failure has been recorded and all
   preceding API stages have succeeded.
   In the handoff, report changes in both repositories, the compared versions,
   and generation and check results.

## Build, Test, and Development Commands
- Use the Gradle wrapper and Java 25 toolchain configured by the build.
- Prefer checks scoped to the affected modules. For S3 changes: `./gradlew :adapters:aws:s3:test :adapters:aws:s3:checkstyleMain :adapters:aws:s3:checkstyleTest :adapters:aws:s3:spotlessCheck :adapters:aws:s3:spotbugsMain`. Also run configured SpotBugs tasks for affected test or other source sets, such as `spotbugsTest`, when applicable.
- Prefer module-scoped `check` tasks, such as `./gradlew :adapters:aws:s3:check`, for affected modules. Use `./gradlew check` when broader or cross-module verification is warranted. Confirm the required tests, Checkstyle, SpotBugs, and formatting checks ran; invoke any required tasks not included by `check` explicitly.
- Avoid `./gradlew build` for routine development verification. Several subprojects use GraalVM, so build and assembly tasks can trigger expensive native-image work. Run packaging, assembly, or native-image tasks only when the task specifically requires verifying those artifacts, and scope them to the affected subprojects. Cross-module changes alone call for broader `check` tasks rather than a full `build`.
- Avoid `clean` unless stale outputs are part of the problem; preserve incremental build outputs for routine verification.
- `./gradlew test` — run tests only; respects `-Ptestregion`, `-Ptestprofile`, `-Ptestappenvironment`, `-Ptestchatgptapikey` when AWS context is required.
- Run the affected module’s `spotlessApply` after editing Java, then `spotlessCheck`, `checkstyleMain`, `checkstyleTest`, and applicable SpotBugs tasks. Formatting alone does not satisfy Checkstyle or SpotBugs; document fields and follow naming and complexity rules, and resolve static-analysis findings.
- `./gradlew licenseReport` — regenerate license inventory under `docs/licenses/`.

## Checkstyle, SpotBugs, and Dependency Review

- Changes to Java code, dependencies, or static-analysis configuration must pass the affected modules' Checkstyle and SpotBugs Gradle tasks. Inspect the configured tasks for affected source sets; run `checkstyleMain`, `checkstyleTest`, `spotbugsMain`, and additional configured analysis tasks as applicable. Report the exact commands and results in the handoff. A failed, disabled, or unexpectedly skipped task is not evidence that its analysis passed.
- Fix ordinary Checkstyle violations in the code. When Checkstyle reports an import-control violation, first review whether the new dependency belongs in that module. Consider module responsibility, dependency direction and cycles, coupling, existing abstractions, and whether an existing dependency can meet the need.
- If the dependency is appropriate, update the affected module's `config/checkstyle/import-control.xml` with the narrowest class or package permission needed. Explain the architectural rationale in the change description and handoff, and include the rule change in the final code review. If the dependency is inappropriate, change the implementation or its module placement instead of allowing the import.
- Review every change to `import-control.xml` as an architectural dependency change. The reviewer must assess whether the dependency makes sense, whether its scope is minimal, and whether the implementation respects module boundaries; a green Checkstyle result alone is insufficient.
- Resolve SpotBugs findings in the code. Do not disable tasks, turn on `ignoreFailures`, or broaden exclusions or import permissions merely to make checks pass. Any justified false-positive suppression must be narrow, explained, and included in the final review.
- After correcting code or changing import-control rules, rerun the affected Checkstyle and SpotBugs tasks and any tests affected by the fix. A failed or unavailable required analysis check blocks completion and must be reported.

## Coding Style & Naming Conventions
- Java code formatted via Spotless/Eclipse profile (`spotless.eclipseformat.xml`); let the formatter decide indentation and wrapping.
- Use descriptive, AWS-aligned names for modules/resources (e.g., `apps/lambda-s3`, `adapters/aws/dynamodb`), and keep package names consistent with service boundaries.
- Prefer immutable data where practical; validate inputs at module edges (API handlers, S3 triggers, event listeners).
- Prefer existing `com.formkiq.strings.Strings` helpers for null, empty, and blank checks instead of inline null/string predicates. Use `isEmpty` or `isEmptyWithTrim` according to the intended whitespace semantics; checking blankness must not rewrite identifiers.

## Testing Guidelines
- Default to JUnit tests in `src/test/java`; mirror package structure of the code under test.
- Every new or modified test must clearly separate setup, execution, and assertions with the literal comments `// given`, `// when`, and `// then`, in that order. Follow nearby tests for naming and fixture conventions. For multi-step scenarios, repeat the execution/assertion sections as needed.
- Keep the operation under test in the `// when` section and assertions in `// then`. For exception tests, define an `Executable` in `// when` and use `assertThrows` in `// then`, or follow an established nearby exception-test pattern that preserves these sections.
- Test observable behavior and meaningful failure paths. For concurrency and streaming, use bounded synchronization to prove overlap or incremental progress rather than relying on elapsed-time speed assertions.
- API and integration tests must use the request builders in `testing/test-utils/src/main/java/com/formkiq/testutils/api/` for request setup and execution, including fixture creation, instead of calling API clients directly. Use `submitOk(client, siteId)` for expected success and the builder's response helpers for expected errors. Extend an existing builder or add one in test-utils when the required operation is not supported.
- Prefer the existing local test infrastructure for AWS-dependent flows; tests using Floci or DynamoDB containers require Docker. When selected tests require AWS context, supply Gradle properties (`-Ptestregion`, `-Ptestprofile`, etc.) pointing to sandbox credentials/profiles.
- Run a focused test with `--tests 'fully.qualified.TestClass'`, then the affected module’s suite. Mark slow/integration tests with JUnit tags when appropriate, and use tag filters only when the selected Gradle test task explicitly configures them; do not assume `-DexcludeTags=integration` is supported.
- Add fixtures in `src/test/resources`; avoid hardcoding secrets.

## Commit & Pull Request Guidelines
- Commit messages follow short, imperative summaries and often include issue references (e.g., `#443 - Enable a "Group" for API Keys`).
- PRs should describe scope, risks, and deployment impacts; link issues/tickets; add screenshots for `console` UI changes.
- Update docs or CloudFormation templates when behavior or contract changes; note backward-compatibility and migration steps.

## Security & Configuration Tips
- Do not commit AWS credentials; rely on `~/.aws/credentials` profiles or runtime environment vars.
- Keep generated CloudFormation outputs reproducible: run Gradle tasks instead of manual edits, and verify hashes produced by `ytt` specs.
