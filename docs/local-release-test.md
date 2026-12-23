# Local release test — Field Companion

GitHub Actions, scheduled regression and Android build workflows are deliberately disabled. These checks are intended to run locally and do not consume Actions minutes or deploy the site.

## Requirements

- Node.js 20 or newer
- Python 3
- A supported desktop Chromium build for the Playwright browser test

## Install isolated test dependencies

Run from the repository root:

```sh
npm install --no-save --no-package-lock fake-indexeddb@6.2.4 playwright@1.56.1
npx playwright install chromium
```

No package manifest or lockfile is created or changed by this install command.

## Run all checks

```sh
node tests/validate.mjs
node tests/knowledge-engine.mjs
node tests/knowledge-engine-runtime.mjs
node tests/field-records-runtime.mjs
node tests/field-readiness.mjs
node tests/knowledge-engine-browser.mjs
```

The browser test serves the repository on `127.0.0.1:4173` and uses a fresh local origin. It does not connect to or modify the live GitHub Pages origin or its stored user data.

## Pass criteria

Every command must exit with code 0. The browser test must report no uncaught page errors and must pass the existing Tasks, Notes, Mission Log, backup/restore, offline cache and knowledge-library checks.

## Release discipline

- Do not run GitHub Actions or CircleCI as part of this procedure.
- Do not merge or publish until the complete local suite passes.
- After merge, deployment remains a separate, explicit release action.
- Before installing an upgrade over an existing phone installation, export and independently retain a backup of Tasks, Notes and Mission Log.
