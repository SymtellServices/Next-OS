# NEX//OS agent instructions
Read every file under docs/ before editing. Inspect source and Git history. Production baseline is G (0.5.6-g, 19). The existing candidate-h-immersion branch is the shared development branch for H, I and RC1. Continue there. RC1 updates Candidate I Test in place using the same debug identity and certificate. Do not create a separate Candidate I app or branch.

The owner retired category-based INDEX navigation. Preserve the Adaptive Command Library, one vertical lazy layout, persistent search, optional manual Quick Access, optional local suggestions and complete alphabetical default library. Never restore category tabs, pages or directories. Preserve the classifier, package database, overrides and custom terms for internal use. Never upload or share app inventory or launch data.

- Native Kotlin/Compose/Canvas Android launcher, package com.symtell.nex. Preserve install compatibility, preferences, signing and working behavior. No root, mandatory accounts, ads, AI or servers. Shizuku optional.
- Implement cohesive changes, not superficial recoloring or repeated partial patches. Report exact scope, remaining gaps and actual tests. Never claim build/device validation without evidence.
- Use real data; never invent telemetry or forecast values. Preserve privacy, accessibility, ECO lifecycle constraints. No private app inventory or notification content in repo, logs or fixtures.
- Work on a branch and review diffs before merging. Do not change signing keys, expose secrets, publish releases or merge without owner approval. Existing main push workflow builds signed APK and publishes once per tag. Coordinate version changes across Gradle and workflow.
- Prefer native reusable composables and Canvas; retain readable semantics and touch targets. Do not substitute static concept art for working UI. No unnecessary dependencies. Test migration and permission denial.
- For each task, inspect source, plan changes, implement, run available checks, report failures and provide device validation checklist. Ask owner about material design tradeoffs; do not interpret demo clicks as preferences.

Candidate I passed the owner's 26 functional checks. Preserve its primary interfaces under the visual freeze. The RC1 exception covers launcher-owned menus, actions, selection controls and dialogs. Use NexMenus.kt and MenuStyle across modules. Keep Android-owned confirmations, permissions and settings native. Record RC1 device results separately from Candidate I.
