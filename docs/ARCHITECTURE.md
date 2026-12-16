# Architecture
Repository https://github.com/SymtellServices/Next-OS ; Apache 2.0. Production baseline 0.5.6-g build 19. Android minSdk 26, target/compile 35, JVM 17, Compose BOM 2025.02.00, Shizuku 13.1.5. Kotlin/Compose/Canvas. Owner develops on Android using Termux/GitHub, validates signed APK on Samsung Galaxy S26 Ultra Android 17, locked bootloader. GitHub Actions uses Java17/Gradle8.9, builds release, publishes once per version tag. Keep com.symtell.nex and existing signing. Secret names NEX_KEYSTORE, NEX_STORE_PASSWORD, NEX_KEY_ALIAS, NEX_KEY_PASSWORD; never expose values or regenerate key. Do not commit keystores. Main push triggers publishing; branch first.

Source under app/src/main/java/com/symtell/nex:
- MainActivity.kt: launcher lifecycle, HOME, navigation, shared library state, quicklinks.
- Modules.kt: notification groups, settings, terminal and diagnostics.
- NexVisual.kt: current shared theme/card layer.
- Pulse.kt: notification listener, weather state, location picker, PULSE UI.
- ContextCore.kt: calendar agenda, context strip, device dashboard.
- Synapse.kt: profiles, telemetry/history and graphs.
- Nexus.kt: optional Shizuku system interface.
- IndexDatabase.kt / IndexRules.kt: package classification and rules; assets/index/packages.json; tests/IndexRulesTest.kt (called from ImmersionTest).
Manifest: HOME and LAUNCHER intent filters, singleTask, notification listener, Shizuku provider, internet/network state, coarse location and calendar permission. No background location. Android backup disabled; explicit local export/import desired.

Compare main and candidate-h-immersion before coding. Existing prefs and component identities must migrate safely. Network provider Open-Meteo forecast/geocoding, NWS US alerts. No user inventory upload. Preserve cache and timestamp; forecast independent of alerts. No hardcoded local geography.

## Candidate I development build
- Only debug uses the .immersiontest suffix, a debug label overlay and version 0.5.6-i-test (21). Verify signing against the previously delivered H APK. A fresh debug key cannot update that installation. Never commit keys. Android handles uninstall confirmation via REQUEST_DELETE_PACKAGES.
- LibraryModel.kt queries launchable components off the UI thread on visible entry and package changes. The component ID keys stable rows, ordered pins and history. An 8 MiB cache holds original rasterized resources. CommandLibrary.kt uses one LazyVerticalGrid, separate browse/search positions and background semantic enrichment. The full inventory renders independently of classification.
- Retain index preferences including grid/layout, hidden:<component>, categories and cat:<package>. New keys include quick_access, quick_enabled, sort, adaptive and alias:<component>. Missing components keep dormant pin slots. quicklink/pins stays separate. library_usage stores one count and last success time per observed component. The score adds log(1+count) with a seven-day half-life to a recency boost of two with a one-day half-life. Resolve ties by folded label, label and ID. Snapshot on INDEX entry. No event log. No tracking in Privacy or when disabled. Clearing removes launch history alone.
- Immersion.kt observes the initial pointer pass without consumption and draws the response in viewport coordinates. Core has a separate circular button. One draw-phase clock serves procedural geometry, actual device signals and contact decay. Device.kt handles lifecycle-aware sampling and explicit availability states.
- Forecast.kt validates reported units and converts temperatures locally. WeatherDashboard.kt separates observation and retrieval times. Explicit name lookup uses Android Geocoder where available. Charts.kt plots elapsed time and leaves gaps in sparse samples.
