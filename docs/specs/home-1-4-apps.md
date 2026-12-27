---
feature: home-1-4-apps
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/src/main/java/app/nightsky/ui/LetterRail.kt", "app/src/main/java/app/nightsky/home/Shortcuts.kt", "ui/Drawer.kt", "WidgetArt.kt", "NewAppWatch.kt", "NewApps.kt"], env: []}
parts: [home-1-4.md, home-1-4-week.md, home-1-4-digest.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 | R: letter rail | scroll list that has rail | letter at top of list marked, in every list with rail | phone | passed |
| R2 | R: tapped letter | tap letter; list cannot scroll further | letter stays marked | unit test | unit test only (testDebugUnitTest exit 0, 2026-12-28) |
| R3 | R: shortcut to bottom row | hold menu: add a shortcut to bottom row | saved as Link SHORTCUT:pkg/id | phone | passed for a page (browser new-tab shortcut: placed, opened, removed); bottom row not tried (same menu) |
| R4 | R: browser add | "Add to home screen" from a browser | lands on chosen page | phone | not tested |
| R5 | R: pin union | pins on lock screen, bottom row, all pages | one function computes the union | unit test | unit test only |
| R6 | R: drawer edit | edit drawer list | chosen apps on top (cross, drag dots); all apps below (tick boxes); order saved; widget follows order | phone | passed |
| R7 | R: drawer widget | tap app in widget; tap last place | each app opens at a tap; last place (3x3 dots, one red) opens drawer; places from size (52 dp each) | phone | passed |
| R8 | R: wake new apps | turn on "Wake new apps without waiting" | 7 days; turning on takes one breath | phone | passed |
| R9 | R: new apps start awake | install new app | "New apps start awake" applies; app already on phone before is not new | unit test | unit test only |

## Rules
- Flow: letter rail marks the letter now at top of list, in every list with the rail.
- Flow: a tapped letter stays marked when the list cannot scroll further.
- Flow: shortcuts and apps can go to bottom row or any page from hold menu.
- Flow: saved as Link SHORTCUT:pkg/id.
- Flow: "Add to home screen" from browsers lands on a chosen page.
- Flow: drawer edit list: chosen apps on top with cross and drag dots; all apps below with tick boxes (ui/Drawer.kt).
- Rule: drawer order saved in Settings.drawer; flag drawer_ordered marks lists saved since 1.4.
- Flow: drawer widget: each app opens at a tap; last place (3x3 dots, one red) opens the drawer.
- Rule: drawer widget place count from size (WidgetArt.grid, 52 dp each).
- Flow: switch "Wake new apps without waiting": 7 days; turning on takes one breath.
- Flow: switch "New apps start awake" (NewAppWatch.kt, NewApps.kt).
- Rule: an app already on the phone before does not count as new.
- Rule: Android keeps an app's pinned shortcuts as one list; pins = lock screen + bottom row + all pages.
- Edge: shortcut gone or app removed → shown faded, opens the app; removed app not shown.
- Edge: pin list written by two places → one function computes the union.

## Limits
- Browser "Add to home screen" not tested on phone (R4).
- Bottom-row shortcut not tried on phone (R3).
- "New apps start awake" checked by unit test only (R9).

## Risks
- Pin list written by two places → pins lost or duplicated → check R5 → unit test only; two live writers not run on phone.
