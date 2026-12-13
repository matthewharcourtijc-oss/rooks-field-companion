# Maximum Field Companion upgrade — implementation record

**Branch:** `upgrade/max-field-companion-v1-2026-12-12`  
**Base:** `main`; combined candidate includes the expanded knowledge engine and readiness planner  
**Status:** development implementation; no merge or production deployment.

## Delivered in this branch
- New Readiness tab with preparation checklists for departure, clothing/shelter, water/food, navigation/communications and safety.
- User-defined checks, bounded to 120 items and 160 characters each.
- Progress count and local persistence under the isolated `harcom_field_readiness_v1` key.
- Portable JSON export/import with format validation, 128 KiB import limit and explicit replacement confirmation.
- Reset requires confirmation.
- All user text is rendered as text nodes; no HTML interpretation.
- Service-worker app-shell precache includes the new script.

## Data boundary
The planner does not read or modify the existing Tasks, Notes, Mission Log, knowledge database or backup records. Its backup is separate and must be exported separately. Clearing browser/site data can erase it.

## Verification
- Static JavaScript parse and source-contract checks: pending local run.
- Existing repository test suite: pending local run.
- Browser interaction, offline reload and physical Samsung Galaxy S22 acceptance: pending.
- The PR #25 expanded knowledge library is inherited as the base candidate and remains unmerged; its independent content and safety review gates still apply.
- No GitHub Actions workflow was deliberately triggered by this implementation.

## Release gates
Do not merge or deploy until static checks, full existing tests, physical-device checks, storage/export/import regression and independent safety-content review are complete.

## Reliability hardening follow-up
- Service-worker updates no longer call `skipWaiting()`; an update waits for existing clients to close before activation.
- Existing app-shell caches are removed only during successful activation. The first install still claims its initial page so offline control works without requiring an extra reload.
- Readiness saves now perform read-back verification before showing success.
- A failed save rolls back the visible checkbox/custom-item change rather than leaving an unsaved state displayed as complete.
- Invalid saved data is locked against ordinary edits. A confirmed import/reset first writes and verifies a separate recovery copy of the original raw value; an existing different recovery copy is never overwritten.
- Imported data now rejects unknown checklist keys, non-boolean check states, malformed/oversized IDs and duplicate custom IDs.
- Export reports that a download was requested rather than claiming the file is safely stored; object-URL cleanup is delayed to avoid racing the browser download.
- Added a Node VM test harness for normal persistence, custom items, quota failure rollback, damaged-data recovery and export lifecycle.

## Updated verification status
- Source changes and GitHub branch integration have been inspected after each commit.
- Runtime test harness has been added but **has not yet been executed** in a local Node environment.
- GitHub Actions remains deliberately untriggered to conserve the monthly allowance.
- Browser/Chromium interaction tests and physical S22 acceptance remain pending.
- The knowledge-library base PR #25 remains a separate draft prerequisite with independent safety/content review outstanding.

## Remaining hardening work — not yet complete
- The planner still uses its own isolated `localStorage` key. Read-back verification and recovery copies improve failure handling, but this is not equivalent to an IndexedDB transaction with strict durability.
- Multi-tab concurrent editing is not yet protected by a cross-tab lock or transactional conflict check.
- Browser storage can still be evicted or cleared. The app cannot guarantee persistence without an independently stored backup.
- A browser download request is not proof that the file reached durable storage; the user must check Downloads and keep a second copy.
- The Node VM tests cover the implemented failure paths but have not been executed yet. They are not a substitute for a real browser test.

## Further reliability batch
- Cross-tab storage events now lock a stale planner window after another window changes the saved checklist. The stale page must reload before editing, preventing silent last-writer-wins data loss.
- The runtime harness includes a stale-tab conflict test.
- Startup now checks browser storage persistence support, requests persistent storage where available, and reports approximate storage usage/quota. A grant reduces automatic eviction risk but is explicitly not described as a backup or absolute guarantee.
- Existing planner storage remains the dedicated localStorage key. IndexedDB migration is still a future hardening task; no claim of transactional durability is made.

## Final candidate integration gate
- PR #29 now targets `main` so its aggregate candidate includes the offline Knowledge Engine and the Readiness Planner in one reviewable change set.
- This supersedes the separate PR #25 draft for release evaluation; do not merge the two independently.
- The combined candidate is still a draft. The main branch remains unchanged.
- Final CI must execute the original app validator, knowledge structural/runtime suites, readiness runtime harness and Chromium offline/browser suite.
- Merge/deploy only after all checks pass and the final review confirms the existing personal-data boundary. If any test fails, fix the candidate and rerun only the necessary validation.

Candidate review status: ready for automated validation against the production base; no production release has been made.


## Android installation hardening — 2026-12-12
- Manifest now declares a stable same-origin app identity (`id: "./"`) and explicitly sets `prefer_related_applications: false`.
- The Android install control remains hidden until the browser actually exposes a supported installation mechanism; no fake/non-functional install button is shown.
- Added feature-detected support for the modern Web Install API, called directly from the user's tap, with `beforeinstallprompt` retained as the Chromium fallback.
- Installation outcomes, cancellation and errors are reported accessibly; status receives focus before the install control is hidden.
- The existing manual Chrome hand-off and step-by-step fallback remain available when browser install criteria/engagement heuristics have not yet been met.
- Browser/Android consent remains mandatory. Silent installation is technically prohibited and is not attempted.
- Service-worker cache bumped to `harcom-field-companion-v0.9.17` so existing installs fetch the updated installer and manifest.
- Isolated V8 runtime checks passed for both modern and legacy install paths; all inline and application JavaScript parsed successfully. These checks do not replace real Chrome/Samsung Internet or physical S22 acceptance.

## 12 December hardening continuation
- Fixed a cross-tab edge case: a browser-wide `localStorage.clear()` event (`StorageEvent.key === null`) now locks an open planner window just like a direct change to the planner key. This prevents the stale window from continuing to edit against data another tab has cleared.
- Added a dedicated regression case for the storage-clear event in `tests/field-readiness.mjs`.
- Commits: `8966746028b7935b52886d70335edbd7665c3357` (fix) and `1aae75b96f3f5b947f0998743f2ba8205c6ccbc6` (test).
- This environment could not reach GitHub from the local shell, and no GitHub Actions run was triggered. The new regression has therefore been added but its execution is **pending**; do not mark this follow-up test as passed until run locally or in an approved CI window.
- The planner remains localStorage-based, not transactionally durable. Browser eviction, manual site-data clearing and simultaneous writes before storage events are delivered remain residual risks. Keep exporting separate backups.
- Android installation remains user-confirmed. Browser and operating-system security rules do not permit a website to silently install itself; the current guided PWA flow can present an install prompt when the browser supports it, otherwise it gives the Chrome menu route.

## Final consolidation note — 12 December
- Updated the readiness test's terminal summary so it lists the storage-clear conflict and import-validation coverage now present in the harness.
- Corrected the validator's service-worker cache assertion message to match the actual `harcom-field-companion-v0.9.17` revision.
- The PR remains a draft. Its branch is still five commits behind `main`; do not merge or deploy until the base-branch divergence and CI policy are reconciled.
- Latest verification boundary is unchanged: source edits and test cases are committed; the latest regression has not been executed in this session. The local environment cannot resolve GitHub, and no GitHub Actions or CircleCI jobs were launched.

## Read-only source audit — 12 December
- Parsed the packaged UK knowledge JSON directly from the candidate branch: 48 articles, 18 categories and 51 source records.
- Structural metadata checks found no article with a missing/unknown source reference; all 51 listed sources are referenced by at least one article. All articles have a non-empty stop/help instruction; all high-safety-level articles have danger notes. No future review dates were found relative to this checkpoint.
- Parsed the manifest JSON and syntax-compiled the current app's six inline scripts, `field-readiness.js`, `service-worker.js`, and the four Knowledge Engine JavaScript files in an isolated V8 environment. The two Node `.mjs` test files also passed syntax parsing only after their import declarations were removed for parser compatibility.
- **Not performed:** execution of the Node runtime/browser test suites, live HTTP verification of the 51 source URLs, expert clinical/field safety review, or physical Samsung Galaxy S22 acceptance. Metadata integrity is not a substitute for checking source accuracy or field safety.


## Consolidated release candidate — 13 December 2026

- Clean release branch: `release/max-field-companion-2026-12-13`, based directly on current `main`; latest comparison is 43 commits ahead and zero behind.
- Review PR: [#30 — Maximum Field Companion upgrade](https://github.com/matthewharcourtijc-oss/rooks-field-companion/pull/30). The older diverged PR #29 is closed and was not merged.
- Corrected a significant integration omission: the knowledge database and readiness planner existed as modules but were not mounted in the app. Added real Library and Readiness tabs, panels, controls and script loading.
- Corrected the Android install flow: the install button now starts hidden and is shown only when the browser exposes `navigator.install()` or `beforeinstallprompt`; both paths are covered by the validator harness.
- Product release candidate label: v0.9.10. Service-worker cache: `harcom-field-companion-v0.9.21`.
- Fixed IndexedDB transaction lifecycle operations; added automatic five-release retention with active and rollback protection.
- Fully disabled the Pages, Android TWA and nightly GitHub Actions workflows using no triggers (`on: []`) and read-only permissions. Pages has no deploy job. No Actions minutes were used.
- Added `docs/local-release-test.md` with the complete local Node/Playwright test route.

### Verification actually completed
- `tests/validate.mjs`: PASS in an isolated JavaScript harness, including HTML IDs/links, install-flow simulations, manifest/icon checks, disabled-workflow assertions and all 20 app-shell path declarations.
- `tests/knowledge-engine.mjs`: PASS in an isolated JavaScript harness; 48 articles, 18 categories, 48 unique sources and all 7 referenced illustrations checked.
- `tests/field-readiness.mjs`: PASS using its supplied DOM and storage test doubles, including quota rollback, damaged-data recovery, stale-tab conflict, storage-clear conflict, import and export cases.
- JavaScript syntax checks: PASS for all app modules and inline scripts.
- Article metadata/source-reference audit: PASS; no missing required fields or broken internal source IDs found.

### Still blocking production release
- The native Node IndexedDB runtime suite using `fake-indexeddb` has not run.
- The Playwright Chromium end-to-end/offline browser suite has not run.
- The actual installed app has not been accepted on the Samsung Galaxy S22 with this candidate.
- The 51 external source URLs have not all been live-checked, and a qualified clinical/field safety review remains outstanding.
- The GitHub commit still receives a CircleCI Pipeline error status from the external CircleCI integration despite the absence of a repository CircleCI config. Repository workflows cannot remove that external webhook/project connection. For a GitHub OAuth project, CircleCI's documented **Project Settings → Overview → Stop Building** action removes followers and the VCS integration; GitHub App pipelines require their triggers to be removed in CircleCI Project Setup/Triggers. See CircleCI's [Stop Building guidance](https://circleci.com/docs/guides/security/stop-building-a-project-on-circleci/) and [trigger management guidance](https://circleci.com/docs/guides/orchestrate/set-up-triggers/).

**Release decision:** not released. The candidate is integrated and the static/readiness checks above pass, but the remaining IndexedDB, browser and physical-device gates must pass before merging or deploying. Do not spend GitHub Actions minutes to bypass this local test route.
