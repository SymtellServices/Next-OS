# Development status
Main G is 0.5.6-g, build 19. H test baseline is commit 055f273 on candidate-h-immersion. I is an in-place test update on that same branch. Production approval is outstanding.

| Candidate | Reported results | Notes |
|---|---|---|
| A | 18/19 | Structural cleanup, remove SCOUT, HOME button; NEXUS discoverability issue |
| B | 31/31 | PULSE, CONTEXT, Core, ECO, classification |
| C | 22 pass, 2 fail, 1 untested | Weather refresh/timestamp failed; audit confidence untested |
| D | 11 pass, 2 skipped | PULSE swipes, units, refresh preferences; coordinate tests skipped |
| E | 27 pass, 2 skipped | Weather/location all 9 passed, search, hide/unhide, Agenda; app info/uninstall skipped |
| F | 14 pass, 2 fail | Typography and INDEX frames rejected; HOME less cluttered, performance subjective pass |
| G | 13 pass, 1 fail | Contrast, full-width INDEX, category swipes, layout, dock passed; weather presentation rejected |
| H | 20/22 (90.9%) reported by owner | Surrounding touch and atmosphere failed. Owner also rejected INDEX navigation, layout and scrolling. |
| I | Pending device validation | Adaptive Command Library, HOME response and supporting module changes. See TESTING.md. |

H introduced bundled typography, native procedural views, forecast and telemetry improvements and grouped settings. Keep those gains. Earlier acceptance of G category swipes is superseded. H test was distributed as build 19 with the immersiontest suffix. Build 20 was proposed. Candidate I debug is build 21. No battery benchmark or production readiness claim.
