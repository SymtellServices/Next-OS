# SYNAPSE RC1 · Unified Menu System

## Scope and upgrade

Candidate I at `7f28c6d` passed the owner’s 26 functional checks. The owner rejected the menu presentation. RC1 uses the existing `candidate-h-immersion` branch. This amendment changes launcher-owned menus and related action controls. HOME composition, environmental renderer, Adaptive Command Library layout and search, dock, PULSE pages and navigation remain in place.

Install **NEX//OS RC1 Test** 0.5.6-rc1-test (22) over **NEX//OS I Test** (21). Keep the existing installation and choose Update. Both use `com.symtell.nex.immersiontest`. Stop if Android asks to uninstall or reports a signature conflict. Production G, release signing, publishing workflow and main are unchanged.

## Audit and implementation

Five Material AlertDialog definitions were responsible for the inconsistent surfaces. The shared INDEX dialog treated options and long-press actions as centered prompts. HOME used two more for shortcut picking and text-only movement. A shared confirmation covered launch and telemetry history, while NEXUS had a separate confirmation. Several immediate actions also used the same chevron as navigation links.

| Area | RC1 behavior |
| --- | --- |
| Shared presentation | NexMenus.kt owns one Compose Dialog host. NexContextMenu places a small menu above or below its source and clamps to safe bounds. NexActionSheet places larger groups at the bottom. NexConfirmationDialog centers warnings. All use safe drawing and IME insets, bounded bodies, an explicit close control, outside taps and Android Back. |
| Shared design | MenuStyle centralizes gradient, edges, text, cyan accent, muted red, shapes, spacing and motion. Native Canvas action icons, Manrope labels, Space Grotesk headings and IBM Plex Mono position text reuse the existing font assets. NexMenuAction, NexSelectionMenu and NexAppHeader provide common action, selection and identity patterns. |
| INDEX | The app sheet groups launch and both pin actions, management and Android-confirmed uninstall. The name and original icon lead. Advanced contains the identifier, alias input and existing classification overrides. Options retains jump, sort, layouts, switches and history management. |
| HOME and both pin lists | The searchable picker uses a lazy list of app names and icons. QUICKLINK opens an anchored menu. NexReorderControl identifies the selected shortcut, previews its position while dragging the strip and commits on release. Accessible arrow buttons move one slot and disable at the ends. Hidden or unavailable components retain their slots. Removing a shortcut leaves the application installed. The two preference lists remain independent. |
| PULSE, Agenda and weather | Common inline actions cover notification expansion, native actions and replies, calendar access and creation, and weather lookup, search, results, save and refresh. Existing intents, source policy, schedules and permission flows are unchanged. |
| Device Core, ECO, SYNAPSE, settings and diagnostics | Shared choices, switches and contextual actions cover power profiles, automation, layouts, font notices, preview, retry and local history confirmation. Existing tabs, page links, inline navigation and chart controls keep their roles. |
| NEXUS | Shared application matches, diagnostics, authorization and action controls. A centered destructive confirmation retains the guarded force-stop command. Android and Shizuku own their access prompts. |
| Backup and restoration | No launcher-owned backup or restore interface exists. No new backup or transfer capability was added. |

The menu transitions use 145 ms entrance and 95 ms dismissal when motion is eligible in Adaptive or Performance. Efficiency, Ultra Saver, reduced motion, constrained devices and inactive launcher state suppress transitions. Immediate command execution does not wait for an exit animation. No blur, repeating animation, background job, permission, analytics, network dependency or preference migration was introduced. Launch history and classification rules are unchanged.

## Engineering record

- Shared components and state are in NexMenus.kt, NexVisual.kt and LibraryModel.kt.
- Entry points and actions are in MainActivity.kt, CommandLibrary.kt, Modules.kt, ContextCore.kt, Pulse.kt, WeatherDashboard.kt, Synapse.kt and Nexus.kt.
- Test-only version and label changes are in app/build.gradle.kts and app/src/debug/AndroidManifest.xml.
- MenuTest.kt covers placement, power policy, boundaries and dormant pin slots. MenuInteraction.kt runs inside LibraryLayoutTest.kt on the same native Compose frame clock. It dispatches real touch events into simulated dialogs to exercise drag, directional movement, disabled boundaries, outside dismissal, Back, confirmation, Advanced, keyboard insets and pinning.
- AGENTS.md and project docs record the freeze, owner result, shared architecture, design rules and validation gates.

## Validation

The test environment uses Java 17, Gradle 8.9, Android SDK 35, Build Tools 34.0.0 and Robolectric API 35. The workspace has cached Gradle and Android test dependencies.

```sh
gradle :app:clean :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --continue --console=plain -Pkotlin.compiler.execution.strategy=in-process
git diff --cached --check
aapt dump badging app/build/outputs/apk/debug/app-debug.apk
apksigner verify --print-certs app/build/outputs/apk/debug/app-debug.apk
```

Separate native rendering checks used synthetic app data at 393×850dp, 320×640dp with 1.4× font scale, and 720×360dp landscape. The captures show the dialog layer in isolation. They are simulated previews. Long names can truncate after two lines, and short windows require scrolling to reach lower actions.

The physical update, OEM keyboard and gesture insets, TalkBack, actual OS confirmation flows, optional Shizuku actions, subjective appearance and performance remain unverified on hardware. Repeat the 26 original functional checks alongside the [RC1 device checklist](docs/TESTING.md). No production approval is implied.

### Clean build results

Debug assembly succeeded. All 22 tests passed with no skips or errors, including the original 19 with expanded interaction coverage and three new menu tests. Offline Android lint reported no issues. The staged diff passed whitespace checks. The APK signature verified and its signer certificate SHA-256 matched Candidate I. AAPT confirmed the same package ID and the version increment from 21 to 22.

APK SHA-256 `d6962d10fdbe4630ef4bf2371ddd918cefdd382aa4f7c62ea4b0566d225eb0de`
