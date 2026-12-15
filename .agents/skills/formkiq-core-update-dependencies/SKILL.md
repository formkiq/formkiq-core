---
name: formkiq-core-update-dependencies
description: Update standalone FormKiQ Core dependencies to the latest supported LTS releases, or latest stable releases where no LTS exists, including Gradle, Java tools, Docker images, CI dependencies, and the Tesseract Lambda layer.
---

# Update Core dependencies

Perform dependency maintenance in the standalone FormKiQ Core repository. “Latest LTE” means latest LTS where the upstream project offers an LTS channel, otherwise latest stable supported release. Research current targets when invoked; version numbers in an earlier task are not authoritative.

## Choose the base and isolate work

Read applicable `AGENTS.md` files and inspect existing worktrees and dirty state. Preserve existing work. Never edit Platform's protected `formkiq-core/` submodule. Resolve checkout paths instead of assuming a developer's home directory.

Refresh remote branch information and combine it with local branches, deduplicating names. Select the **lowest** branch starting with `v` by version ordering (`v1.9.0` precedes `v1.10.0`). Do not select the highest release, sort lexically, use tags, or include names such as `fix/v1.9.0`. Resolve ambiguous non-version `v*` names before choosing. A failed remote lookup is not evidence that no release branch exists. Only when there are no `v*` branches may `main` or `master` be used; prefer the remote default if it is one of those, and stop if neither exists.

Create a new worktree on a uniquely named maintenance branch from that base, or continue a worktree already created for this same task. Report the base branch/commit and worktree; do not switch or reset the user's checkout. For joint Platform/Core work, choose each repository's lowest `v*` branch independently, then follow Platform's exact local-Core version gate and composite-build wiring rules. Stop on a version mismatch; do not choose a higher release or bump versions to bypass the gate.

Present the required difficulty assessment and plan and follow the revision-bound evidence requirements in `AGENTS.md`. Preserve HIGH-plan, API-contract, SDK-version, failing-test, and ordered-verification gates when their scope applies. Routine dependency updates do not by themselves require a new handler test or SDK regeneration.

## Inventory and release policy

Inspect `settings.gradle`, root/subproject build files, and convention plugins to identify actual dependency owners. Inventory `gradle/libs.versions.toml`, inline coordinates, BOMs/constraints and resolved transitives, Gradle wrapper/plugins, Java/GraalVM tools, Node manifests/lockfiles where present, CI actions/downloads, Dockerfiles/Compose/test images, native binaries/layers, download/build scripts, and CloudFormation/distribution references. Cover every subproject, not just the root catalog.

For each dependency family:

- Consult fresh authoritative release/support documentation, package metadata, or registry manifests. Record current version, latest supported LTS target (otherwise latest stable), support-channel evidence, source URL and lookup date. State when no LTS channel exists. Exclude prereleases, nightlies, snapshots and end-of-life targets unless explicitly requested.
- Check toolchain/plugin compatibility, Java minimums, BOM alignment, native ABI/OS/CPU architecture, Lambda runtime support, licenses and migration notes. Prefer updating the BOM/direct owner of an outdated transitive dependency to unrelated forced overrides. Keep duplicated pins consistent where appropriate and preserve intentional differences.
- Identify the newest eligible target even if incompatible; report the blocker and any compatible interim target separately. Do not silently call an older compatible release “latest.” Resolve potential downgrades from a newer installed release to an older LTS with the user. Do not change FormKiQ's own release version or SDK dependency version solely to bypass a gate.

## Native artifacts and images

Trace upstream releases through producers, published assets and consumers. Check every Docker `FROM`, CI/service/test image, downloaded executable and native layer. Preserve reproducible versions/checksums/digests and verify image platform manifests; do not introduce floating `latest` tags or guessed hashes. Existing moving tags may need refreshed digests/builds even when their spelling is unchanged.

For Tesseract, inspect `apps/lambda-ocr-tesseract/build.gradle` and all callers/packaging sources. Determine both the upstream engine's eligible version and the layer provider's actually published compatible asset. Check the provider release URL, trusted checksum when available, output `layer-tesseract-*` ZIP, native libraries/loader paths, tessdata, Lambda OS and architecture, and all CloudFormation/distribution references. Update owning inputs together and use configured generation tasks for derived outputs. If upstream is newer but the provider has no matching layer, report the gap; do not invent an asset URL or conflate layer and engine versions. Any proposal to replace the provider with a new build pipeline needs a reassessed plan before implementation.

When Platform also participates, inspect its OPA, ClamAV scheduled/published layers, LibreOffice and other images in the Platform checkout under its own guidance. Core-only work should report any discovered Platform follow-up without modifying that repository implicitly.

If artifact availability, checksums or compatibility cannot be verified, retain working references and report the unresolved item. Dependency maintenance does not itself authorize publication, deployment, or dispatching workflows that publish artifacts. Apply applicable AWS credential stop rules without exposing credentials.

## Implement, verify, and report

Update the owning source pins and regenerate affected lockfiles or generated outputs with existing tools. Keep changes focused on dependency maintenance and approved compatibility adjustments. Honor API-agent and contract-approval gates if an actual API or RequestBuilder change becomes necessary. Reproduce bugs before fixing runtime behavior as required by `AGENTS.md`.

Select checks from the actual Gradle project/source-set configuration. Follow the repository's ordered focused tests, containing classes, formatting/Checkstyle/SpotBugs and affected full suites. Include configured integration tests and analysis tasks omitted by aggregate `check`. Regenerate license inventory when affected. For layer/image changes, verify archive integrity/layout, binary versions/shared libraries, and existing runtime smoke tests on the intended OS/architecture, including a real OCR fixture for Tesseract changes. Validate packaging and rendered CloudFormation references with scoped tasks. Avoid expensive native packaging unless it is needed to verify the changed artifact; do not deploy to obtain ordinary test results.

Finish required review and revision-bound verification. Report worktree/base, difficulty/approval status, changed repositories/files, current/target versions with upstream links and dates, and each dependency's status: updated, current, incompatible, unavailable, or unverified. Distinguish upstream releases from published layer/image assets. Include exact checks/results and unresolved items; never claim complete coverage when entries remain unchecked. For joint Platform work, also report compared Core versions, wiring changes, and the live protected-submodule result.
