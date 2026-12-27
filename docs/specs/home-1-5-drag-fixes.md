---
feature: home-1-5-drag-fixes
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/src/main/java/app/nightsky/ui/Menu.kt", "app/home/Clocks.kt", "ClockTest.kt", "app/home/HomeScreen.kt"], env: []}
parts: [home-1-5-drag.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R17 | back swipe while menu open | back swipe starting beside open menu | menu closes, no crash | temp Robolectric test (Mac) | pass (Mac); phone test open |
| R19 | tap beside app name on page | tap empty area beside an app name on a page | opens nothing; hold there opens page menu; icon and name still open app | temp Robolectric test (Mac) | pass (Mac) |
| R18 | words clock | time 01:09 | two lines: "It's nine" / "minutes past one" | ClockTest (gradle testDebugUnitTest: every minute has own words, two lines) + temp Compose render: widest 883 of 958 px at 40 dp (src: Mac, 2026-12-28) | pass (Mac) |

## Rules
- Edge: back swipe while menu open closes menu, no crash (R17)
- Flow: words clock says exact minute, always two lines (R18)
- Edge: tap beside app name on page opens nothing; All apps list keeps whole-row taps (R19)

## Limits
- R17 tested on Mac only; phone test open (src: handoff, 2026-12-28).
