# Candidate I · Reconstruction

This is an update to the existing H test track on `candidate-h-immersion`. H code and handoff baseline is `055f273`. The owner reported 20/22 passing in H, rejected HOME atmosphere and INDEX, and authorized the navigation change. Candidate I needs owner review.

## Installation

Keep NEX//OS H Test installed and choose **Update** when opening the APK. The label becomes **NEX//OS I Test**, version **0.5.6-i-test** (21). The distributed H Test was built as 0.5.6-g (19). Both use `com.symtell.nex.immersiontest`. If Android asks to remove the existing app, stop and check the installed package and signer. Removing it may erase test data. Production G remains `com.symtell.nex`. No production signing, version or publishing workflow changes.

## Findings and implementation

| Area | Evidence and change |
| --- | --- |
| INDEX | H measured changing controls above a horizontal pager. Each page built unkeyed rows by chunking the filtered list. Width, labels and category changes could rebuild the row structure. Launching an app explicitly navigated HOME. These are code-level causes of lost position and sources of layout instability. The specific device fling symptom still needs reproduction. One keyed vertical grid now spans sections. Browse and results have independent positions. Package updates and semantic results wait for scrolling to settle. |
| Access | Search checks folded labels, aliases, package IDs, internal terms, NEX//OS routes and resolvable Android settings. Hidden discovery is an explicit visit option. Hold to launch, manage either pin set, move, hide, inspect, request Android uninstall or edit advanced aliases and classifications. Quick Access preserves component slots across reinstalls. The full library defaults to alphabetical and offers three other orders and a letter jump at 60+ apps. |
| Suggestions | Off initially. Store one count and last successful start time per component locally, excluding hidden apps and Privacy. No Usage Access, outside-launch claims, event log or fabricated entries. Frequency decays over a week and recency over a day. The session snapshot avoids launch-driven rearrangement. Options can clear the data. Diagnostics no longer offers an app inventory share intent. Backup rules explicitly exclude preferences. |
| Icons | H used ResolveInfo.loadIcon, drew the drawable to a bitmap and displayed it with Image. No explicit H tint, dynamic color extraction or monochrome selection was found. The new loader reads original density-specific resources or an unbadged activity icon, retains adaptive layers, isolates bounds and caches bitmaps. A synthetic color check covers conversion. OEM theming, app-supplied artwork and device display settings remain possible causes of the reported color shift. |
| HOME | H observed only the core rectangle and made that entire rectangle a button. Surrounding taps either missed the observer or opened another page and disposed the effect. A non-consuming viewport observer now shares pixel coordinates with the light field. Only the central disc activates Core or PULSE. Cached pathways light up with distance from the touch, fade to idle and share the frame clock with vaulted contours, traffic, charging and notification cues. Efficiency draws a final decay frame. Power, thermal, reduced-motion, screen and visibility gates remain. |
| Core and telemetry | H mapped several initial, unsupported and missing states to the same placeholder. Explicit sampling states and guarded counters distinguish zero, loading, unavailable, unsupported and stale. The gauge cluster includes relative traffic bars and time-axis inspection. Historical G zeros cannot be reconstructed. |
| PULSE and weather | Notifications group by package with app icon, time and wrapping actions. Native actions, reply, dismissal and Agenda remain. H’s wrapping tab rail could consume vertical space. A single-row rail, bounded pages, spacing and IME-aware chrome address clipping risks. The exact transition artifact remains device-dependent. Weather adds day/night and precipitation layers, observation time in forecast zone, unit validation and local conversion of cached hourly and daily values. Android name lookup is optional and explicit. Coordinates may be sent to the system geocoder when requested. Existing source diagnostics, NWS coverage and refresh policies remain. |
| NEXUS and typography | IBM Plex Mono session terminal with a bounded, clearable transcript, command shortcuts and the existing command set. Application controls and diagnostics have separate views. Shizuku remains optional with force-stop confirmation. Manrope and Space Grotesk remain bundled. Library appearance tokens prepare CHROMA. |

## Changed files

- Build and manifest files include app/build.gradle.kts, app/src/debug/AndroidManifest.xml, debug icon resources under app/src/debug/res, app/src/main/AndroidManifest.xml and app/src/main/res/xml/local_data.xml.
- Kotlin sources under app/src/main/java/com/symtell/nex include new CommandLibrary.kt and LibraryModel.kt and updates to MainActivity.kt, Immersion.kt, Device.kt, ContextCore.kt, Charts.kt, Forecast.kt, WeatherDashboard.kt, Pulse.kt, Modules.kt, Nexus.kt and NexVisual.kt.
- Tests under app/src/test/java/com/symtell/nex include ReconstructionTest.kt and LibraryLayoutTest.kt. Existing classifier code, rules, database assets, tests and font assets remain intact.
- AGENTS.md and all nine docs cover vision, design, architecture, decisions, features, status, roadmap, agent handoff and validation.

## Checks and limitations

The workspace uses Java 17, Android SDK 35, Build Tools 34.0.0, Gradle 8.9 and cached dependencies. Commands used for verification are below.

```sh
gradle :app:clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --continue --console=plain -Pkotlin.compiler.execution.strategy=in-process
git diff --cached --check
aapt dump badging app/build/outputs/apk/debug/app-debug.apk
apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk
```

The API 35 Robolectric suite uses synthetic apps. Native drawing exercises a small Comfortable library, 350 long labels on a 320×640dp display at 1.4× text, and 85 List entries in 720×360dp landscape. It dispatches simulated keyboard insets and checks browse position across a query, clearing and library re-entry. It dispatches taps around and at the core and checks the resulting action count. The package-manager test removes and restores a synthetic launcher activity. No private device inventory was used.

No physical upgrade, real keyboard or OEM icon behavior, scrolling smoothness, HOME aesthetic acceptance, notification actions, Shizuku authorization, actual permission dialogs, live provider reliability, screen-off power or thermal measurements are certified by these tests. There is no accuracy claim for semantic classification. Suggestions are limited to starts requested successfully through this launcher. They cannot confirm time spent in an app or launches elsewhere. See [the device checklist](docs/TESTING.md).

### Final results

Clean debug assembly succeeded. All 19 tests passed with zero skipped (9 existing, 9 ReconstructionTest, 1 multi-configuration LibraryLayoutTest). Final clean offline lint reported no issues. Earlier incremental lint also surfaced available dependency updates for Activity Compose and the Compose BOM. Versions were kept unchanged. The staged diff passed whitespace checks. AAPT verified the package, label and increasing version code. APK signature verification succeeded with the same SHA-256 signer fingerprint as the distributed H Test.

The delivered APK has SHA-256 `10342aa3e0aee7c590e1c2dbd6c4f0c1a2a2ec77a5139d1210e1bc73fdec915e`.
