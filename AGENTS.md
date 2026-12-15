# Repository Guidelines

## Project Structure & Module Organization
- Multi-module Gradle build (see `settings.gradle`): AWS adapters in `adapters/aws/`, application entry points and the console in `apps/`, business modules in `domain/`, shared code in `libs/`, test infrastructure in `testing/`, and distribution/specification projects in `packaging/`. The shared Lambda request handler remains in `fkq-lambda-core/`.
- Use the actual Gradle project paths, such as `:adapters:aws:s3`, rather than the former flat module names.
- Source lives under each module’s `src/main/java` and `src/main/resources`; tests under `src/test/java` with fixtures in `src/test/resources`.
- Infrastructure templates and assets: `src/main/resources/cloudformation/`, `docs/`, `images/`, `docker/` and `docker-compose*.yml` for local stacks.

## Implementation Scope and Reuse

- **Make the smallest complete change needed for the request.**
- **Remove abandoned implementation completely.** When approved requirements replace or remove an approach, trace the superseded flow and remove its unused fields, serialization, builder methods, helpers, imports and import-control permissions, tests, and documentation within the task scope. Include affected API inputs and derived artifacts through the API agent. Do not leave dead compatibility scaffolding or remove unrelated work.
- **Do not invent compatibility requirements for undeployed changes.** Establish whether the affected behavior, contract, or stored data has actually deployed before adding migration code, aliases, fallback paths, compatibility overloads, or historical-record tests. For an undeployed change, remove the superseded design directly unless the user explicitly requires compatibility or an existing deployed consumer needs it. Do not create hypothetical legacy fixtures merely to justify retaining removed behavior.
- **Keep domain-specific policy in its owning handler.** Keep request-specific audit decisions and metadata preparation in the owning request handler or an existing domain component in its module. Shared services, interceptors, contexts, and persistence infrastructure should operate on generic data rather than branching on a particular feature. Extract a helper type only when it has a clear responsibility or meaningful reuse; inline a small single-caller helper when a separate class adds no value.
- **Use existing helpers directly.** Inspect and reuse established string helpers, activity methods and types, request builders, and attribute converters before introducing custom predicates, wrapper-only classes, or conversion round trips. Choose the helper matching the task's intended semantics and use it directly rather than keeping redundant bespoke checks. Checking whether an identifier is blank must not rewrite the identifier.
- **Use the DynamoDB read abstractions.** Route application-level DynamoDB reads through the appropriate `DynamoDbFind`, `DynamoDbGet`, or `DynamoDbQuery` implementation. Request handlers and domain services must call these abstractions; raw SDK `getItem`, `query`, or `scan` calls belong inside the read abstractions or their underlying DynamoDB adapters. Construct queries with `DynamoDbQueryBuilder` whenever it supports the operation. If an option or operation is unsupported, keep the necessary SDK request details inside the owning read abstraction and document the limitation. Preserve site isolation, read consistency, filtering, projections, and pagination when refactoring a read path. Apply this rule to new and changed reads and check existing reads in the affected flow; do not expand a task into an unrelated repository-wide rewrite.

## API RequestBuilder Preflight and Review

- **Inspect both layers before adding helpers.** The captain must inspect the active Core checkout's `testing/test-utils/src/main/java/com/formkiq/testutils/api/` builders and the actual SDK/HTTP operation before planning test setup. Separately inspect shared runtime utilities such as `getLimit(logger, event)`, `getPagination(cacheService, event)`, and `AttributeValueToMap`. Test RequestBuilders are transport helpers, not substitutes for handler utilities. Reading or reusing these existing facilities does not trigger an API-agent assignment.
- **Keep builders thin and inputs faithful.** Use the existing `HttpRequestBuilder` success/error helpers and forward the intended site, path, query, headers, and body values to the SDK/HTTP operation. Do not silently correct invalid test inputs, implement handler defaults or authorization policy in a builder, or filter responses before tests observe them. Such behavior can hide the server defect the test is meant to expose.
- **Scope builder gaps narrowly.** Reuse an existing builder or request only its missing operation/option through the API-agent dispatch gate. If the SDK already supports the operation, a builder-only change does not by itself require OpenAPI changes or client regeneration. Apply protected-Core, version, contract-approval, and failing-test gates when their actual scope requires them; do not invent extra API work for an ordinary test or helper refactor.
- **Trace the real request and fixture path.** The reviewer must verify the builder calls the intended SDK/HTTP method with the correct parameter wiring, including selected site, omitted values, and deliberately invalid inputs. Follow execution into the real handler and use current issuance/creation flows for representations the feature claims to support. Assertions must cover required values, state, and relevant failure paths; a builder call, successful status, or non-null response alone is insufficient.
- **Check raw responses when field omission matters.** Typed SDK models can discard unknown response fields, so DTO getters or DTO reserialization do not prove the server omitted internal fields. Inspect actual serialized response keys/values where the approved contract requires exclusions. Reuse existing server callbacks or raw-response fixture access before adding HTTP dependencies or a new harness; substantial new scaffolding remains a STOP condition.
- **Review requirements and reuse, not only agreement.** Tests and a specification written in the same task can share an incorrect assumption. Before approving custom parsing, validation, pagination, mapping, or wrapper code, search the established helpers and compare their actual semantics with the user's requirements and approved contract. Identify a concrete gap before accepting a replacement. Do not invent stricter defaults, errors, filtering, or hypothetical compatibility needs merely to justify custom code. When requirements replace an approach, verify obsolete helpers, builder methods, imports, permissions, and assertions are removed or updated without weakening unrelated coverage.

## Implementation Planning and Difficulty Approval Gate

- Before any implementation task, the `captain` must investigate the request, assess its difficulty as **LOW**, **MEDIUM**, or **HIGH**, and present an implementation plan in the task conversation. When a normal Codex session owns the work without a spawned captain, the owning agent must perform the same planning and approval process.
- The plan must include the intended behavior, affected repositories/modules/artifacts, the difficulty level and rationale, ordered implementation and specialist assignments, relevant API/SDK/version/failing-test gates, validation commands, and material compatibility or migration risks. Keep routine plans short but concrete; do not create a repository plan file unless requested.
- **LOW:** a localized change following established patterns, with clear behavior and existing test support. **MEDIUM:** a bounded change spanning several components with understood dependencies and an established implementation and verification approach. **HIGH:** a major architectural change, substantial data or compatibility migration, significant changes to authentication/authorization or tenant isolation, complex concurrency or distributed failure behavior, or substantial unresolved design or testing uncertainty. Use the highest applicable level; routine API/SDK coordination alone does not automatically make a change HIGH. Investigate uncertainty using read-only actions; if material uncertainty remains, assess it as HIGH and explain why.
- **If difficulty is HIGH, STOP and escalate to the user for explicit approval of the presented plan before starting implementation.** Explain why it is HIGH, identify key decisions and risks, and ask the user to approve that specific plan. The original ticket or request to implement the feature is not approval of a plan that has not yet been presented. Silence, elapsed time, a tool permission, or a specialist's agreement is not plan approval.
- While HIGH approval is pending, only read-only investigation, planning, and clarification may continue. Do not edit code, tests, API definitions, Gradle settings, or other implementation files; do not run generators, apply formatters, start implementation through another agent, or execute build tasks that change project files. A specialist may investigate in read-only mode but must not begin implementation until the captain communicates the approved scope.
- After explicit approval, record the approved plan and scope in the task conversation and follow the remaining gates in order. Approval does not bypass version mismatches, missing failing tests, substantial new test scaffolding, static-analysis requirements, or Platform's protected-Core rules.
- LOW and MEDIUM work may proceed after presenting the plan without an additional plan-approval request, subject to the API Contract Approval Gate below. Reassess when investigation or implementation materially changes scope, risk, or difficulty. If work becomes HIGH, stop further implementation, report what has already changed, and obtain approval of the revised plan. For an already HIGH task, obtain renewed approval before implementing material departures from its approved scope or design.
- The final handoff must include the difficulty, plan status, and any HIGH-plan approval or replanning decisions. The reviewer checks the plan and approval evidence; a final diff alone does not prove that approval preceded implementation.

## API Contract Approval Gate

- For every new or changed API contract, the captain must present the concrete source and generated specification changes, including operations, permissions, inputs, responses, and compatibility implications, and obtain explicit user approval before proceeding with SDK generation, dependent new-handler tests, or runtime implementation. This gate applies at every difficulty level and to delegated work.
- Prepare and validate the contract first through the API agent, then STOP for user review. For an existing API bug, the failing reproduction still precedes contract changes. HIGH-plan approval remains required before any contract preparation for HIGH work. When Platform participates, preserve its protected-Core/version gates and required settings changes.
- Record approval and its exact contract scope in the conversation before continuing the remaining API/SDK and failing-test workflow. The original feature request, plan approval, silence, elapsed time, tool permission, specialist agreement, or independent code review does not approve a contract that has not been presented. Obtain renewed approval for material contract changes.
- While contract approval is pending, only contract preparation, validation, review, and read-only investigation may continue; do not generate the SDK or begin dependent new-handler tests or runtime implementation. Final handoffs and reviews must report the approval status and any deferred work.

## Required Development Workflow

Follow these stages for every implementation task. Investigation-only and review-only assignments remain limited to their requested scope and do not authorize implementation or generation.

1. **Establish scope.** Read this file and applicable nested `AGENTS.md` files. Inspect the working tree and preserve unrelated changes. Identify the requested behavior, affected repositories, modules, and public contracts. Resolve paths from the active checkout rather than assuming a developer's home directory.
2. **Investigate.** Trace the relevant request or event flow, existing implementations, and tests. Inspect current Gradle project paths and build configuration before choosing the change. State material assumptions; resolve ambiguity that would change behavior or the scope of work before implementing the dependent change.
3. **Plan and assess difficulty.** Follow the Implementation Planning and Difficulty Approval Gate above. The captain presents the plan and difficulty before implementation; HIGH work stops for explicit user approval before file edits, test creation, generation, or implementation delegation.
4. **Require a failing test.** For every bug fix and new request handler, satisfy the pre-implementation requirements of the Failing Test Gate below before runtime implementation. For a new API, complete contract preparation, validation, the version gate, and Java SDK regeneration before creating the failing handler test. For a bug in an existing API, reproduce the bug before changing its contract or SDK. A missing failing test or substantial new test scaffolding is a STOP condition.
5. **Complete contract changes.** Complete any API Changes stages not already performed before changing runtime implementation. For an existing API bug, these stages follow the failing regression test; for a new API handler, they precede creation of the failing test. The API workflow's STOP conditions halt the task, including downstream implementation; report the blocker rather than bypassing the gate.
6. **Implement.** Make a focused change using existing architecture and conventions. Preserve behavior outside the requested change. Update affected tests, documentation, and infrastructure sources as required; generate derived artifacts using repository tasks. Consider site isolation, authorization, input validation, persistence consistency, resource ownership, and failure handling where affected.
7. **Verify.** Follow the Ordered Verification and Review Gate below: first pass the added or modified tests, then every test in their containing classes. Once satisfied with the implementation, run formatting, required Checkstyle and SpotBugs tasks, and the affected full suites. These checks must pass before requesting independent review; formatting alone is insufficient. Prefer module-scoped `check` tasks and use `./gradlew check` for broader verification; avoid `./gradlew build` and expensive GraalVM tasks unless artifact verification is specifically required. Report failed or unavailable checks with their commands and blocking conditions; never describe an unexecuted check as passing.
8. **Review and resolve.** Only after verification passes, review the complete task diff across affected repositories for correctness, security, compatibility, unintended edits, and missing coverage. Use `reviewer` for an independent review when delegation is available and appropriate; otherwise perform the review directly and report that limitation. Do not start a preliminary reviewing agent while implementation or required checks remain incomplete. Resolve concrete findings within scope, repeat the ordered verification stages affected by fixes, then request renewed review. Report unresolved findings explicitly.
9. **Hand off.** Report what changed and why, relevant file references, checks and results, and remaining risks or blockers. Include pre-implementation failing test and post-implementation passing results for bug fixes and new request handlers, and SDK versions and generation results for API changes. Do not declare the task complete while a required stage is blocked or a required check remains unverified.

## Agent Responsibilities

- **API-agent dispatch gate:** The captain may assign `api` only when concrete work requires an OpenAPI specification change (source, overlay, or generated specification), a test-utils API RequestBuilder addition/update, or FormKiQ client generation. No other standalone triggers apply. Handler implementation/refactors, tests using existing builders, ordinary checks, source inspection, and routine API questions remain captain-owned when those three artifacts do not need changes.
- Determine the required change before delegating. Include specification rendering/validation, relevant SDK-version checks, compatibility checks, and generation cleanup in the qualifying assignment; they are not extra reasons to call `api` on their own. Batch related API work as far as approval and failing-test ordering permit, and return to `api` only for remaining owned work or concrete findings affecting that work.
- `captain` creates the implementation plan, assesses difficulty, obtains approval before HIGH implementation, and owns the complete development task, including general implementation, request handlers, domain logic, adapters, integration, and the final handoff.
- Within qualifying assignments, `api` exclusively owns OpenAPI source definitions and overlays, generated specifications, the related generation/validation and SDK-version gates, FormKiQ Java client generation, and affected test-utils API RequestBuilder additions/updates. It follows the API Changes workflow below. The captain must not take over specification edits or client generation. If a required API assignment cannot be made, stop its dependent work and report the blocker; unchanged-contract checks and ordinary implementation do not require an API-agent handoff.
- `reviewer` reviews the assigned diff and reports evidence-backed findings without editing repository files. It uses the existing strict review guidance in `.codex/code-review-strict.md`.
- These agent definitions are in `.codex/agents/`. Required procedures live in this file so they apply to ordinary Codex sessions as well as custom agents; do not duplicate the API procedure in agent definitions.
- Custom agent files do not execute a pipeline automatically. The task owner supplies each specialist's scope, affected repositories, review baseline, and expected handoff, then checks the results. Honor the API agent's exclusive ownership and the Failing Test Gate ordering: new API contract and SDK preparation precede the failing handler test; an existing API bug is reproduced before contract or SDK changes. Runtime implementation follows the failing test, and independent review follows passing final verification.
- When delegating work, assign clear file ownership and avoid concurrent edits to the same files. Do not begin implementation against a pending API contract or continue past a specialist's STOP condition. If non-API specialists are unavailable, perform the same required workflow directly and report that limitation; do not take over API-owned work.

## Publishing Approved Content

- When the user authorizes committing/pushing already approved, unchanged content, stage only the owned files, commit, and push directly using the existing approval and evidence. Do not rerun tests, analysis, sensitivity review, or independent review; do not create another worktree or publication-only verification cycle solely to commit/push it.
- Preserve unrelated work and protected-Core state, and use an ordinary non-force push. Routine Git status/path selection is sufficient. Staging, commit metadata, or a new commit ID with identical content does not invalidate approval. If content changes after approval, verify/review only the new changes using the appropriate path before publishing them.
- This exception takes precedence over generic fresh verification, review and staged-content verification requirements for publication of unchanged approved content. Retain the original evidence without pretending that checks or review ran again.

## Revision-Bound Verification and Review Evidence

- Use normal development commands. The task conversation, actual test output and reviewed diff provide the evidence for routine handoff. No separate ledger, plugin, command wrapper, session registration or history report is required. Explain material decisions, assumptions, and any verification gaps in the handoff.
- Preserve the required pre-implementation failure and its cause. Review the exact working content, including new files and generated outputs. Confirm the staged proposal matches the reviewed changes when preparing a commit. Repeat affected checks and review if the content changes. A history entry alone cannot establish that the current source passed. The unchanged-publication exception above still applies.
- When Platform participates, use its protected Core and version gates, including the live baseline guard immediately before each final verification. Core-only work needs no Platform guard.

## Failing Test Gate for Bug Fixes and New Request Handlers

1. For a **new API**, first complete the API Changes workflow below: edit source definitions, generate and validate specifications, pass the SDK version gate, and regenerate the Java SDK from the local JWT specification. Only after successful regeneration may the failing test for the new request handler be created. This contract and SDK preparation does not authorize runtime handler implementation.
2. Before attempting any **bug fix** or implementing any **new request handler**, add a focused test expressing the expected behavior. For a bug, reproduce the reported defect against the existing implementation. For a new handler, demonstrate that the requested behavior is missing. Prefer an existing test class, fixtures, API request builders, and local test infrastructure. For a new API, use the regenerated client when creating the test. Test-only setup changes may support the test; do not implement or change runtime production behavior to enable it. For an existing API bug, do not change contract definitions or regenerate the SDK before reproducing the bug.
3. Run the new test before changing runtime implementation and confirm it fails because of the reported bug or missing handler behavior. A compilation error, unavailable dependency or service, unrelated failure, skipped test, or test that already passes does not satisfy this gate. Record the test name, exact command, and relevant failure output. For a new API, record that SDK regeneration succeeded before test creation.
4. If a meaningful failing test cannot be created and run, STOP and report why and what is needed. If it requires substantial NEW scaffolding, such as a new test harness, framework, service infrastructure, or extensive fixture machinery, STOP and describe that scaffolding before building it or attempting implementation. If uncertain whether the scaffolding is substantial, report that uncertainty and stop rather than silently expanding the task.
5. Only after the test has demonstrably failed for the intended reason may runtime implementation begin. For an existing API bug that requires contract changes, reproduce the bug first, then complete the API Changes workflow before runtime implementation. Do not begin or delegate runtime implementation while the failing-test gate is pending or blocked. Do not create a new API's handler test while its contract or SDK generation is pending or blocked.
6. After implementation, rerun the same test and confirm it passes without weakening its assertion or changing the expected behavior to accommodate a defect. Then follow the Ordered Verification and Review Gate below. Include the before-and-after results and relevant generation sequence in the handoff so the reviewer can verify the order. A test added only after implementation does not satisfy this process.

## Sensitive Information Review

- Inspect newly added information and expanded exposure in code/configuration, fixtures, responses/headers/errors, logs/audit records, documentation, and generated artifacts. Consider credentials, keys, tokens and access-granting URLs; personal/customer/tenant/document/business data; and nonpublic operational details. Scope flags to information introduced or newly exposed by the assigned change.
- Rate candidates as **Public** (confirmed intended for public disclosure), **Internal** (nonpublic operational information), **Confidential** (private personal, customer, tenant, document, or business information), **Restricted** (credentials, secrets, authentication material, or access-granting capabilities), or **Uncertain** (classification/context needs confirmation). Flag every potentially sensitive or uncertain candidate for explicit review; do not silently treat uncertainty as public.
- For each flag, identify the field/file and exposure surface, sensitivity rating and confidence/unknowns, intended audience, potential impact, and recommended action or owner-confirmation question. Assess authorization, tenant isolation, redaction, and retention where relevant. Sensitivity is separate from issue severity: an intentional authorized disclosure is not automatically a defect. Record the review flag and existing approval/requirement evidence instead of reopening already approved scope without a concrete new concern.
- Never copy raw secrets or personal data into findings, evidence rationale, or reports; use locations, field names, and redacted examples. Include a concise sensitivity-review section in the report, or state that no sensitive-information concerns were identified. The captain flags candidates during planning/handoff too. Adding potentially sensitive content, including comments/docs, cannot use the formatting-only review waiver.

## Agent Guidance Changes

- For changes limited to agent definitions, `AGENTS.md`, and workflow guidance, validate the affected syntax/structure (including TOML parsing), run `git diff --check`, and review instruction consistency, permissions, approval/verification gates, and contradictions. Do not run Java tests, Gradle builds, SpotBugs, native packaging, or application generation solely for guidance edits. When application code also changes, its normal verification remains required.
- Substantive instruction changes receive a focused guidance review. Formatting-only guidance edits use the review-free exception below. Planning, applicable approvals, evidence, and protected-Core rules remain in force; choose required checks for the actual guidance artifacts rather than an unrelated Java module.

## Formatting and Cosmetic Checkstyle Exception

- Apply this exception before the normal verification sequence when the complete assigned change preserves behavior, resolved types, API/persistence output, test assertions, and fixtures. Examples include line wrapping, indentation, whitespace outside literals, ordinary comments/Javadoc, and import ordering or unused-import removal with unchanged type binding. A Checkstyle failure alone does not establish eligibility.
- The captain must inspect the complete diff and state why it is cosmetic. Changes to logic, values or string literals, exception/null handling, authorization, persistence, concurrency, contracts, dependencies, build/analysis configuration, suppressions, import-control permissions, assertions, or fixtures use the normal workflow. Comments that affect tooling/generated output and any uncertain semantic effect also use the normal workflow.
- For a qualified fix, apply the scoped formatter immediately; no test prerequisite is required. Reproduce the failing style check when available, then run the affected formatting checks, applicable Checkstyle tasks for the changed source sets, and `git diff --check`. Review the complete diff to confirm semantics and literal values are unchanged. Rerun only affected style checks after further cosmetic corrections.
- Do not create a behavioral regression test or run focused tests, containing classes, full unit/integration suites, SpotBugs, or native builds solely for the cosmetic fix. Avoid aggregate `check`/`build` commands that would pull those tasks in unnecessarily. This exception takes precedence over the general test and static-analysis requirements elsewhere in this file.
- A cosmetic follow-up after passing behavioral verification may use this reduced path. Retain the earlier results and evidence that the follow-up is cosmetic; outstanding checks for substantive work remain required. Do not use this exception to bypass existing behavioral failures or reuse passing results after semantic changes.
- Formatting-only tasks do not require independent review. The captain confirms that the entire assigned diff is formatting-only, runs the reduced checks, and records the rationale. Do not start a reviewer agent for such a task. In a mixed change, reviewers focus on substantive changes and do not recheck formatting-only hunks. Cosmetic Checkstyle edits beyond pure formatting retain the normal review requirement after reduced checks pass.
- Planning, approvals when applicable, protected-Core/version rules, and revision-bound evidence still apply. Declare only the reduced style, diff and guard checks and document the formatting-only review waiver when it applies. Report omitted tests/SpotBugs/review with the eligibility rationale. Preserve prior results and never relabel stale checks or imply an approval that was not given. Reviewers of other cosmetic fixes must verify eligibility and request behavioral tests only for a concrete semantic concern.

## Ordered Verification and Review Gate

First apply the Formatting and Cosmetic Checkstyle Exception above. The normal sequence below applies to changes outside that exception.

This sequence applies to the captain, API specialist, reviewer, and every other agent. The captain coordinates it across affected artifacts and supplies the recorded results to specialists.

Finish all known implementation, contract/SDK, test, cleanup, and documentation work before starting final formatting, static analysis, and affected full suites. Do not verify an intermediate implementation while known changes remain pending. Required pre-implementation RED tests and contract/SDK preparation retain their prescribed ordering; they are prerequisites rather than final verification.

1. Preserve the required pre-implementation RED and API/SDK prerequisite ordering above. After implementing the change, run only the added or modified tests first, using method-level `--tests 'fully.qualified.TestClass.testMethod'` selectors where supported. A failure, compilation error, unavailable service, or skipped required test does not pass this stage.
2. Once those tests pass, run every test in each class containing an added or modified test, using `--tests 'fully.qualified.TestClass'`. Inspect the result and confirm the existing tests in those classes pass too. Do not proceed to aggregate checks or the affected full suite while either focused stage is failing or unverified.
3. When both focused stages pass and the implementation is satisfactory, run the affected formatter, formatting checks, Checkstyle, and SpotBugs tasks. Do not use formatting, static analysis, or an aggregate `check` task as the first way to discover whether newly added tests pass.
4. After formatting and static analysis pass, run the affected full test suites and remaining required checks. Inspect aggregate task dependencies so an invocation cannot run broad verification before its prerequisites above have passed.
5. Only after all required current-content checks pass may the captain start or resume the reviewing agent and provide the reviewed scope, exact diff and check results. Do not run an early or preliminary reviewing agent in parallel with implementation, formatting, static analysis, or the full suite.

- If implementation or tests change after a stage passes, repeat the affected added-test and containing-class stages before renewed formatting, static analysis, full-suite verification, and review. Scope renewed checks to affected artifacts rather than rerunning unrelated repositories or suites. Preserve historical RED evidence and bind final checks and review to the resulting content.
- Apply this sequence to the owning artifact. Required contract validation and SDK preparation still precede creation of a new handler's test; those prerequisite commands do not establish that the handler passed its focused or containing-class stages.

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
   the generated changes, including docs/openapi/openapi-jwt.yaml. Then satisfy
   the API Contract Approval Gate before continuing this workflow.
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
- After focused tests and their containing classes pass and all known implementation work is complete, run the affected module's `spotlessApply`, `spotlessCheck`, `checkstyleMain`, `checkstyleTest`, and applicable SpotBugs tasks, then the affected full suites before review. Follow the Ordered Verification and Review Gate. Formatting alone does not satisfy static analysis; resolve code findings and document required fields.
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
- **Tests must demonstrate the requested feature.** Review added or modified tests against the acceptance criteria and trace setup, execution of the actual behavior, and assertions on the required outputs, persisted state, or external effects. Cover relevant failure paths and authorization/site isolation where the feature affects them. Choose unit or integration coverage appropriate to the claimed behavior; do not add unrelated scenarios or new infrastructure merely to expand coverage.
- A passing test run alone does not prove the feature works. Check that assertions would detect relevant missing or incorrect behavior; incidental status codes, non-null results, or interactions are insufficient when the required values or effects remain unasserted. Mocks may isolate external boundaries but must not replace the feature under test. Evaluate this from the tests, source, and supplied results without modifying production code during read-only review; retain the existing Failing Test Gate requirements where applicable.
- API and integration tests must use the request builders in `testing/test-utils/src/main/java/com/formkiq/testutils/api/` for request setup and execution, including fixture creation, instead of calling API clients directly. Use `submitOk(client, siteId)` for expected success and the builder's response helpers for expected errors. Extend an existing builder or add one in test-utils when the required operation is not supported.
- Prefer the existing local test infrastructure for AWS-dependent flows; tests using Floci or DynamoDB containers require Docker. When selected tests require AWS context, supply Gradle properties (`-Ptestregion`, `-Ptestprofile`, etc.) pointing to sandbox credentials/profiles.
- Follow the Ordered Verification and Review Gate: added or modified test methods first, their complete containing classes next, then final formatting and static analysis, affected full suites, and independent review. Mark slow/integration tests with JUnit tags where appropriate, and use filters only when the selected Gradle test task explicitly configures them.
- Add fixtures in `src/test/resources`; avoid hardcoding secrets.

## Commit & Pull Request Guidelines
- Commit messages follow short, imperative summaries and often include issue references (e.g., `#443 - Enable a "Group" for API Keys`).
- PRs should describe scope, risks, and deployment impacts; link issues/tickets; add screenshots for `console` UI changes.
- Update docs or CloudFormation templates when behavior or contract changes; note backward-compatibility and migration steps.

## Security & Configuration Tips
- Do not commit AWS credentials; rely on `~/.aws/credentials` profiles or runtime environment vars.
- Keep generated CloudFormation outputs reproducible: run Gradle tasks instead of manual edits, and verify hashes produced by `ytt` specs.

### AWS profile `dev`: invalid credentials

- For any workflow using AWS profile `dev`, **STOP immediately** when missing, invalid, or expired AWS credentials or an unusable SSO session are detected. Report exactly: **AWS dev credentials are invalid.**
- Stop the current AWS-dependent workflow, including remaining commands and test suites. Preserve completed results. Do not retry authentication failures, switch profiles, run `aws sso login`, refresh/change credentials, or repair the environment on your own; wait for user instructions.
- Apply this to AWS CLI, FK CLI, and SDK errors from Gradle/tests. Inspect actual command output or test failures as well as exit status; a zero exit code does not override an authentication error. Examples include `ExpiredToken`, `InvalidClientTokenId`, `InvalidAccessKeyId`, `UnrecognizedClientException`, and failed/expired SSO authentication.
- Do not label ordinary permission-denied (`AccessDenied`), DNS/network failures, application assertions, or expected negative-test responses as invalid `dev` credentials without evidence of an actual AWS credential/session failure. For test execution, handle errors from the requested test command; this rule adds no preflight credential-validation step.
