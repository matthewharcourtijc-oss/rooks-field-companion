# Maximum Field Companion upgrade — implementation record

**Branch:** `upgrade/max-field-companion-v1-2026-12-12`  
**Base:** expanded knowledge-engine candidate `df955358f9caa0c2f45650f11ebb12322999d729`  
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
