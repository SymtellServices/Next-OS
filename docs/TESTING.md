# RC1 · Unified Menu System device validation

Candidate I passed 26 functional tests according to the owner. RC1 device results are pending. For each item record pass, fail or skipped, device and Android version, text scale, orientation and ECO mode. Use disposable apps and nonsensitive messages.

- [ ] 01. Open the RC1 APK with Candidate I Test installed. Choose Update. Stop on a signature mismatch or removal request. Confirm build 22 and check settings, default HOME, both pin lists and hidden entries. G should remain separate.
- [ ] 02. Hold apps at the corners and middle of INDEX. Check the original color icon, readable label, compact action groups, muted red uninstall where supported and absence of the raw package ID until Advanced.
- [ ] 03. Launch from the sheet and return. Independently pin and unpin both lists. Hide and explicitly rediscover an app, unhide it, open Android app info and verify the list keeps its position.
- [ ] 04. Open Advanced. Edit an alias, assign a custom term, restore Automatic and verify search. Test Back, the visible return action and keyboard insets.
- [ ] 05. Check INDEX Options, alphabetical jump, all sorts, all layouts, discovery and adaptive switches. Cancel and then confirm history clearing on disposable data. Pins must survive.
- [ ] 06. Pin at least five shortcuts. Hold a QUICKLINK item near each edge. Verify the compact menu stays visible, shows the correct icon, name and position, and dismisses without opening the underlying app.
- [ ] 07. In each pin list, move the selected app using arrows and drag the icon strip in both directions. Check the first and last disabled controls, immediate preview, cancellation, multiple moves, persistence after restart and independence of the two lists.
- [ ] 08. Hide or temporarily remove a pinned app, reorder neighbors, then restore the same component. Verify its dormant slot. Remove a HOME shortcut and check that its app remains installed.
- [ ] 09. Search and select a shortcut in the HOME picker. Try empty results, the keyboard, landscape, split screen and enlarged text. Verify scrolling and the final row are reachable.
- [ ] 10. Check PULSE expand, open, dismiss, native actions, reply and Privacy. Test Agenda calendar access and create/open. Check weather search, location, units, intervals and retry controls.
- [ ] 11. Check Core, ECO, SYNAPSE, telemetry clearing, settings, font license expansion and diagnostics. Check NEXUS offline and authorized states. Cancel force stop. Only test confirmation with a disposable app.
- [ ] 12. Verify uninstall hands off to Android. Cancel first and only confirm for a disposable application. Permission requests must still use Android prompts.
- [ ] 13. Try outside taps, explicit close and Android Back. Check that dismissing a warning does not approve it. Test TalkBack labels, selection and disabled states, large type, contrast and touch targets.
- [ ] 14. Compare Performance and Adaptive transitions to static Efficiency and Ultra Saver. Check reduced motion, power saver, screen lock, return from background, repeated openings and any visible lag.
- [ ] 15. Repeat all 26 owner checks from Candidate I, including HOME touch, Core, search, scrolling and PULSE. Record RC1 separately and report any regressions before production consideration.

## Candidate I reference checks

Use Java 17, Android SDK 35 and Gradle 8.9. Run `gradle :app:assembleDebug :app:testDebugUnitTest :app:lintDebug --continue` and `git diff --check`. Offline mode requires a populated cache. Compare aapt badging and apksigner certificate digests with the distributed H Test APK. Never upload a key, app list, notification contents or private screenshot.

### Earlier H to I checklist

Record pass, fail or skipped for each item. Include screen size, Android version, profile and reproduction steps for failures. Use disposable apps and non-sensitive messages. H to I is the intended upgrade. Keep H installed and pick Update. Stop if Android requests removal or reports an incompatible signature. A separate clean device or profile is useful for first-run checks.

1. [ ] Update H Test to I Test 0.5.6-i-test (21). Confirm G remains separate. Verify default HOME, profile, hidden apps, QUICKLINK order, category overrides, settings, weather and telemetry history.
2. [ ] Open INDEX from the dock with no automatic keyboard. Check one vertical scroll, no category navigation and access to all visible launchable entries. Test empty, small and large libraries.
3. [ ] Fling to the end and back. Rotate, use split screen and increase text size. Try Compact, Comfortable and List with long labels, original multicolor adaptive icons, TalkBack and system gesture insets.
4. [ ] Search by exact name, prefix, fragment, alias, package, custom semantic term, Android settings and launcher destination. Try no results. Verify HOME search focus, keyboard resize, Clear and Back. Quick Access and suggestions disappear during search.
5. [ ] Pin three apps, move the last earlier twice, unpin one, disable and re-enable Quick Access. Reboot. Change HOME QUICKLINK separately from the menu and confirm independence.
6. [ ] Enable suggestions with empty history. Launch via HOME and INDEX. Verify stable order on return and new suggestions next visit. Exclude pins and hidden apps. Disable, clear and check Privacy. No Usage Access prompt.
7. [ ] Try each sort and the alphabet jump at 60+ entries. Verify alphabetical order stays fixed, app launch and menus preserve position and the complete library includes pins and suggestions.
8. [ ] Hide a pinned app. Verify absence from HOME, suggestions and ordinary results. Explicitly enable discovery, unhide and edit alias/advanced classification. Leave and re-enter INDEX to reset discovery.
9. [ ] Check app info, cancel uninstall, then confirm on a disposable app. Install and reinstall while the launcher is active and away. Expect dormant pins to return for the same component.
10. [ ] Tap open HOME space above, below and either side of the core. Check ripple origin, propagation, glow and fade. Only the center opens Core or a live PULSE signal. Test scroll, clock, weather, CONTEXT, long press, search, dock and native HOME.
11. [ ] Compare idle, charging, real transfer and high-importance notification reactions. Assess atmosphere, legibility and depth without added readouts.
12. [ ] Check Performance, Adaptive, Efficiency and Ultra Saver. Test system reduced motion, power saver, low battery, warm device, lock, unlock and app switching. Check for stuck effects, drawing or polling while hidden.
13. [ ] Inspect Core measurement states, idle traffic, battery, temperature, memory and storage. Compare available values to Android. Inspect telemetry time ranges, graph selection, units, gaps and confirmed clear.
14. [ ] Swipe PULSE repeatedly at normal and enlarged text. Check clipping, grouped notification identity, timestamps, live changes, expand, open, reply, native actions, dismissal, revocation and Privacy.
15. [ ] Test Agenda seven-day navigation, all-day events, create/open, permission denial and reconnect.
16. [ ] Test city/postal, approximate device location, invalid and saved coordinates. Explicitly look up a name where supported. Verify location, F/C switch offline, hourly and seven-day data, timestamps, stale cache, manual refresh, interval, alerts and diagnostics.
17. [ ] Check terminal help/status/apps/profile/nexus/privacy/clear and session reset. Verify optional Shizuku offline, denied and authorized states, separate diagnostics and application controls, and cancel force stop.
18. [ ] Check settings hierarchy, SYNAPSE automation, Back/HOME, restart and clean-install permission refusal. Compare 30 minutes of HOME use and eight hours screen-off against stock under similar conditions. Record temperature and battery delta. The extra-drain target of at most one percentage point overnight is aspirational.

## Future gates
Test portable backups, import failure recovery and onboarding when available. Judge classifier accuracy against labeled public or synthetic examples, independently of coverage. Device and cross-version results require actual observations.
