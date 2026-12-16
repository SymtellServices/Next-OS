# Candidate H · Immersion

Development branch for owner review. The code and tests were checked at `4fe72a4`. No merge, tag, signed upgrade or release was performed.

## Starting point

GitHub main at `f63232d` differs from Candidate G (`7a1fdfe`) only in AGENTS.md and the nine handoff documents. Gradle identifies version 0.5.6-g and build 19. The workflow references the same version and publishes on pushes to main or manual dispatch. The manifest, runtime dependencies, release signing, workflow and version are unchanged. Reserve 0.5.6-h / 20 and the coordinated workflow change for an approved release. A debug build cannot replace an installation signed by the release key.

The fonts and notices are in `02e8ad9`. Commit `fd00f43` separates formatting of G's single-line sources. Review the functional diff with `git diff fd00f43..4fe72a4`.

## What changed

| Area | Candidate G audit and implementation |
|---|---|
| Visual system | G used Android sans and a uniform framed card. NexVisual now supplies the local font families, high-contrast tokens, translucent gradient surfaces, tabs, selection rows, switches and confirmation UI. See assets/fonts for licensing and provenance. |
| HOME | MainActivity and Immersion replace the flat dial and repeated geometry creation with a cached perspective plane, light pool, layered lens, split inclined orbits and battery arc. Directional paths use real RX/TX deltas. Charging, core contact and Android notification importance affect the rendering. The preview remains explicit. The center opens Core or the active notification signal. Weather opens PULSE. |
| INDEX | Keeps G's full-width categories, paging, native icons, grid/list options and app actions. Labels have flexible height. Updating the installed app list runs off the UI thread. QUICKLINK still stores flattened component IDs. |
| PULSE | Pulse, Forecast and WeatherDashboard preserve the earlier summary and timestamp until refreshed. Open-Meteo supplies current readings, local hourly temperature and precipitation chance, daily ranges and conditions. NWS failure cannot discard the forecast. Known non-US country results outside supported territories skip NWS. Manual and legacy coordinates have no country metadata and may still be sent to NWS. The agenda uses a scrollable day selector and timeline with native event intents. Notification packets retain open, expand, dismiss and native actions. Privacy hides event and notification content. |
| Core and telemetry | ContextCore, Device, Charts and Synapse replace generic progress indicators and index-spaced traces with radial gauges, separate directions, time-positioned samples, gaps, units, ranges, extrema, tap and previous/next inspection. Missing new readings stay null. Historical zeros from G cannot be disambiguated. The sample cap remains 240. |
| Power | Visibility and screen state gate active work. Battery, connectivity, Android animation settings and thermal state use callbacks. Thermal status requires API 29+. HOME has peak/idle limits of 60/30, 60/15, 30/static or static. Other modules have static backgrounds. Memory uses 10 seconds or 60 under Ultra Saver. Clock, storage and history use roughly one minute. Network rates use an initial two-second window and then two seconds on eligible HOME/Core screens or one minute otherwise. Weather uses 5/15/30 minutes or manual, with custom intervals, stale checks and failure backoff. Frame rates and battery impact still require measurement. |
| Control panels | SYNAPSE exposes manual selection and rule order. Settings group existing controls. Diagnostics show Android access, default launcher, weather and Shizuku status. The existing optional INDEX audit now warns before opening the share chooser. NEXUS separates read-only diagnostics from confirmed force-stop and tracks binder/permission changes. The local terminal retains the existing command set. |

## Verification

The workspace started without Gradle or the Android SDK. Checks used a local JDK 17, Gradle 8.9, Android SDK 35 and Build Tools 34.0.0. JUnit and Robolectric are test-only dependencies. The project does not include a Gradle wrapper.

```sh
gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --offline --continue --console=plain -Pkotlin.compiler.execution.strategy=in-process
git diff --check f63232d..4fe72a4
```

The offline pass used already resolved dependencies. The first run in a new environment needs network access to populate Gradle and Robolectric caches.

* Debug assembly, Kotlin compilation and whitespace checks passed. Android aapt confirmed com.symtell.nex, MainActivity, 0.5.6-g / 19, min SDK 26 and target SDK 35. APK inspection found all five font files and the three license notices. The debug APK passed Android apksigner verification.
* Nine API 35 Robolectric tests passed, including the existing 12 synthetic classifier assertions. Coverage includes saved settings on activity recreation, old forecast and telemetry formats, missing measurements, coordinate bounds, manual weather and provider failures, ECO intervals, profile precedence, and startup with optional permissions denied. No release key was used.
* Android lint completed with zero errors and four warnings covering the two pinned AndroidX versions, the existing backup attribute and absence of an explicit launcher icon. No baseline or suppressions were added.
* An independent Open-Meteo request using zero coordinates returned 168 hourly entries, seven daily entries and the requested units. A workspace-only native graphics harness used this response as saved data. The harness used 393 × 850 dp at default scale and 320 × 640 dp at 140% text. It exercised HOME → Weather → Back → Core → INDEX → PULSE in Robolectric. Device readings in this environment are simulated or unavailable. The checks do not establish real sensor accuracy, notification action delivery or on-device performance.
* The six primary text and accent tokens gave approximately 7.77–13.94 to 1 against the solid #13263D surface. Translucent layers, disabled states, system font fallback and assistive interaction need device review.

## Device validation still required

- [ ] After approval, test a clean install and an in-place upgrade signed with the existing key. Check HOME role, system Back, pins and order, categories, hidden apps, profile rules, weather preferences, saved history and context toggles.
- [ ] Exercise compact, comfortable and list layouts, long names, search, category swipes, hide/unhide, manual override/automatic restore, app info and Android uninstall confirmation.
- [ ] Check light and heavy traffic, charging, high-importance notifications, reduced motion, Battery Saver, thermal constraints, all ECO modes, screen lock, rapid HOME returns, rotation, landscape, larger fonts and TalkBack.
- [ ] Check page transitions, scrolling and the keyboard. Deny and revoke optional permissions. Verify notification privacy, open/dismiss/reply, calendar boundaries and all-day events. Test Shizuku unavailable, authorized and disconnected. Check cancellation of destructive actions.
- [ ] Test city/postal, coarse cached location, invalid coordinates, both units, offline resume, reconnect, timestamp freshness, alert failures and manual refresh. Compare chart readings with the provider. Verify telemetry gaps, inspection and clear confirmation.
- [ ] Compare 30 minutes on HOME and eight hours screen-off against stock under similar conditions. Record temperature, drain and offscreen requests. No battery benchmark or physical-device approval is implied.

## Follow-up scope

The broader backlog still includes complete category management, database updates, shortcuts, per-app notification rules/grouping, calendar selection, severe-weather context and refresh triggers, a fresh coarse location fix, terminal history/autocomplete, gesture and haptic options, onboarding, backup/restore and the full CHROMA theme editor. This branch does not add those features. No private inventory, calendar, notification or personal location data belongs in review artifacts.
