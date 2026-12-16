# NEX//OS agent instructions
Read docs/VISION.md, DESIGN_SYSTEM.md, ARCHITECTURE.md, FEATURES.md, DEVELOPMENT_STATUS.md, ROADMAP.md, TESTING.md and DECISIONS.md before changing code. GitHub main is the source of truth; inspect actual files and git history, not assumptions from old notes. Baseline expected: 0.5.6-g, versionCode 19. Next planned candidate H (20), not implemented.

- Native Kotlin/Compose/Canvas Android launcher, package com.symtell.nex. Preserve install compatibility, preferences, signing and working behavior. No root, mandatory accounts, ads, AI or servers. Shizuku optional.
- Implement cohesive changes, not superficial recoloring or repeated partial patches. Report exact scope, remaining gaps and actual tests. Never claim build/device validation without evidence.
- Use real data; never invent telemetry or forecast values. Preserve privacy, accessibility, ECO lifecycle constraints. No private app inventory or notification content in repo, logs or fixtures.
- Work on a branch and review diffs before merging. Do not change signing keys, expose secrets, publish releases or merge without owner approval. Existing main push workflow builds signed APK and publishes once per tag. Coordinate version changes across Gradle and workflow.
- Prefer native reusable composables and Canvas; retain readable semantics and touch targets. Do not substitute static concept art for working UI. No unnecessary dependencies. Test migration and permission denial.
- For each task, inspect source, plan changes, implement, run available checks, report failures and provide device validation checklist. Ask owner about material design tradeoffs; do not interpret demo clicks as preferences.
