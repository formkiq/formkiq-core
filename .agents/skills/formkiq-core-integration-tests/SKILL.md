---
name: formkiq-core-integration-tests
description: Run and diagnose FormKiQ Core AWS integration tests against an existing deployment, covering API, S3 processing, and console suites. Defaults to AWS profile dev, region us-east-2, environment integration. Platform add-on and local Netty tests are separate scopes.
---

# FormKiQ Core AWS integration tests

Run the existing integration suites against a deployed FormKiQ environment. Creating or explaining this skill does not run tests. A request to run it authorizes the selected tests and their normal fixture side effects, without authorizing deployments or source fixes.

## Checkout and defaults

- Work from the standalone Core root containing `settings.gradle`, `apps/`, and `testing/`. Locate it from the active workspace. From Platform, use its sibling `../formkiq-core`; never run Gradle or edit files in Platform's protected `formkiq-core/` submodule. Follow applicable repository and cross-repository guidance if development becomes necessary.
- Defaults: profile `dev`, region `us-east-2`, application environment `integration`, main stack `formkiq-integration`, support stack `formkiq-integration-tests`. Honor explicit overrides consistently. `testappenvironment` is the environment identifier, not the stack name.
- Record the Core commit, working-tree status, and version from root `build.gradle`; compare the deployed version. Resolve an unintended mismatch rather than changing versions or silently choosing another baseline.
- A method/class or selected suite narrows the scope. Otherwise run all three AWS suites below. Platform add-on suites and `:apps:netty-server:integrationTest` require their own configuration and are outside the default scope.

## Preflight

1. Inspect current root `build.gradle`, `gradle.properties`, and the selected suite's `build.gradle`. The AWS suites use the separate `integration` source set and `integrationTest` task; ordinary `test` does not run them. Use the configured Java 25 toolchain.
2. Check caller identity and the intended deployment. For the defaults:

   ```sh
   aws sts get-caller-identity --profile dev --region us-east-2 --no-cli-pager
   aws cloudformation describe-stacks --stack-name formkiq-integration \
     --profile dev --region us-east-2 --no-cli-pager
   aws cloudformation describe-stacks --stack-name formkiq-integration-tests \
     --profile dev --region us-east-2 --no-cli-pager
   ```

   Pass explicit profile/region on every AWS call, adapting them for overrides. Confirm the expected account when supplied, a healthy stack with no operation running, and matching environment/version. Inspect outputs selectively to avoid exposing credentials. Missing stacks, authentication, and network failures block dependent tests; do not deploy or alter resources to work around them.
3. Check the selected suites' SSM-discovered prerequisites under `/formkiq/<environment>/`. `AbstractAwsIntegrationTest` discovers API/Cognito resources there. SNS tests need `sqs/sns-queue/url`; action tests need `eventbridge/actions-event-bus/name` and `sqs/actions-event-queue/url`. Inspect selected tests for further requirements. For Platform, confirm the support stack's `DeploymentType=platform`. Fulltext coverage needs its configured backend and indexing; verify the linked OpenSearch stack when that backend is selected. Do not retrieve or print decrypted secrets unnecessarily.
4. Use the isolated integration environment. Tests create users, API keys, documents, queues, and other fixtures; S3 tests also exercise IAM/Lambda/S3 notification configuration and restoration. Run suites sequentially without another run consuming the same queues. Use normal fixture teardown, and stop dependent suites if teardown fails or shared state remains altered.
5. The full API suite includes `ChatGptRequestTest`, which requires a real nonempty `testchatgptapikey` and writes it to the environment's configuration. Root `gradle.properties` defaults this to empty; the test's null-only check does not validate an empty value. Use an existing securely configured Gradle property or securely supplied `ORG_GRADLE_PROJECT_testchatgptapikey`, checking effective property precedence. Keep keys out of chat, argv, source, and build scans. If unavailable, report the API suite blocked and run independently requested unaffected suites. Exclude the class only for explicitly requested reduced coverage; never silently skip it or claim a full API pass.
6. The console suite uses Playwright/Chromium. Inspect its browser setup requirements before execution. Missing browsers are a prerequisite failure, not skipped success; use existing dependency tooling when browser provisioning is authorized.

## Run

Use the owning task with `--tests 'fully.qualified.Class.method'` or `--tests 'fully.qualified.Class'` for focused requests. For example, API smoke coverage:

```sh
./gradlew :apps:lambda-api:integrationTest \
  --tests 'com.formkiq.stacks.api.awstest.VersionRequestTest.testVersion01' \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks
```

For all AWS integration suites, execute these commands sequentially, inspecting each result before continuing. Substitute explicit user settings consistently:

```sh
./gradlew :apps:lambda-api:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks
./gradlew :apps:lambda-s3:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks
./gradlew :apps:console:integrationTest \
  -Ptestprofile=dev -Ptestregion=us-east-2 -Ptestappenvironment=integration \
  --no-parallel --no-build-cache --rerun-tasks
```

`--no-parallel` serializes Gradle projects; it does not override JUnit concurrency within a suite. API resources currently enable JUnit parallel execution. Preserve configured concurrency unless diagnosing a demonstrated failure. Do not assume arbitrary JUnit tag or system-property flags are passed into test JVMs.

Keep build scans disabled (`PUBLISH_SCANS` unset or false). Avoid `build`, `clean`, native-image/distribution tasks, and OpenAPI/SDK generation for test execution. A Gradle dry run may clarify task wiring, but is not a passing test. For bug-fix work, honor repository RED and focused-method → containing-class → quality → full-suite gates; an execution request alone does not authorize fixes.

## Results and diagnostics

- Capture each command's exit status and inspect fresh XML at `apps/<module>/build/test-results/integrationTest/TEST-*.xml` and HTML at `apps/<module>/build/reports/tests/integrationTest/index.html`. Verify timestamps belong to this run; old reports after compilation/setup failures are not current evidence. The commands above force test execution instead of relying on cached outcomes.
- Report executed tests, failures, errors, and skips per suite. Zero executed tests, `NO-SOURCE`, filtered coverage, and unexpectedly skipped required tests are not a passing full suite. Preserve earlier failures even if later suites pass.
- Diagnose the first actionable failure from XML stack traces, relevant deployed Lambda logs, and resource state. Distinguish assertion failures from credential, service, dependency, browser, or compilation failures. Redact credentials from excerpts. Retry only after addressing a concrete cause or for a requested diagnostic rerun; retain the original result.
- Hand off account/profile/region/environment, local commit/version and deployed version, exact tasks/selectors, suite counts and limits, report links, any failed restoration, and repository changes made by execution. Deployment success does not establish passing integration tests.
