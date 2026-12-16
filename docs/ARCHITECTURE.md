# Architecture (archive baseline inspected)
Repository https://github.com/SymtellServices/Next-OS ; Apache 2.0. Expected baseline 0.5.6-g build 19. Android minSdk 26, target/compile 35, JVM 17, Compose BOM 2025.02.00, Shizuku 13.1.5. Kotlin/Compose/Canvas. Owner develops on Android using Termux/GitHub, validates signed APK on Samsung Galaxy S26 Ultra Android 17, locked bootloader. GitHub Actions uses Java17/Gradle8.9, builds release, publishes once per version tag. Keep com.symtell.nex and existing signing. Secret names NEX_KEYSTORE, NEX_STORE_PASSWORD, NEX_KEY_ALIAS, NEX_KEY_PASSWORD; never expose values or regenerate key. Do not commit keystores. Main push triggers publishing; branch first.

Source under app/src/main/java/com/symtell/nex:
- MainActivity.kt: launcher lifecycle, HOME, navigation, core drawing, quicklinks.
- Modules.kt: INDEX, icons, settings, terminal/history UI.
- NexVisual.kt: current shared theme/card layer.
- Pulse.kt: notification listener, weather state, location picker, PULSE UI.
- ContextCore.kt: calendar agenda, context strip, device dashboard.
- Synapse.kt: profiles, telemetry/history and graphs.
- Nexus.kt: optional Shizuku system interface.
- IndexDatabase.kt / IndexRules.kt: package classification and rules; assets/index/packages.json; tests/IndexRulesTest.kt (inspect how invoked; do not assume wired into Gradle).
Manifest: HOME and LAUNCHER intent filters, singleTask, notification listener, Shizuku provider, internet/network state, coarse location and calendar permission. No background location. Android backup disabled; explicit local export/import desired.

Use GitHub actual main to reconcile archive snapshot before coding. This document does not assert a full code audit. Existing prefs and component identities must migrate safely. Network provider Open-Meteo forecast/geocoding, NWS US alerts. No user inventory upload. Preserve cache and timestamp; forecast independent of alerts. No hardcoded local geography.
