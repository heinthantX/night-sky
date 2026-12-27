---
feature: home-1-5-drag
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/home/HomeDrag.kt", "app/home/HomeScreen.kt", "app/home/HomeWidgets.kt", "AppMenu.kt", "core/HomePages.kt", "core/HomeDropTest.kt"], env: []}
parts: [home-1-5-drag-fixes.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 | sort on page | hold app, move to new cell, lift | app at new cell; saved on lift (D6) | temp Compose test | pass |
| R2 | **!** page to bottom row and back | drag app onto bottom row, then onto page | moves, not copies (D1); pinned, then unpinned | temp Compose test | pass |
| R3 | remove | drop on "Remove" at top | item removed | temp Compose test | pass |
| R4 | hold and let go | hold, no move, lift | menu opens; widget: editing page | temp Compose test | pass |
| R5 | empty bottom row | drag app | empty bottom row is drop zone only while dragging (D4) | temp Compose test | pass |
| R6 | next page by side | drag to screen edge, hold | page changes after 0.45 s, again ~0.8 s (D7) | temp Compose test | pass |
| R7 | from All apps | drag app from All apps onto home; cancel variant | added; old places stay (D1); top shows "Cancel" (D2) | temp Compose test | pass |
| R8 | full page | drop on page with 8 apps, 5 bottom, or 8 widgets | "No more room here"; nothing changes (D5) | temp Compose test | pass |
| R9 | widget swap | move widget onto another widget | widgets swap | temp Compose test | pass |
| R10 | widget to empty page | move widget to empty other page | widget on other page | temp Compose test | pass |
| R11 | widget remove | drop widget on "Remove" | widget removed | temp Compose test | pass |
| R12 | shortcut out of menu | drag shortcut from menu onto home | shortcut added | temp Compose test | pass |
| R13 | touch taken away | Android takes touch mid-drag | nothing changes (D6) | temp Compose test | pass |
| N1 | drop onto page with no widgets | drop on zero-height page | drop succeeds (see memory android-limits.md#zero-height-bounds) | temp Compose test | pass |
| N2 | drop on full place | any full-place drop | layout never changes (D5) | temp Compose test | pass |
| R14 | core drop logic | HomeDropTest, 9 tests incl. 300 random runs | all pass | gradle testDebugUnitTest | pass |
| R15 | build | lint, release build | exit 0 | gradle lintDebug, assembleRelease | pass |
| R16 | real phone | drag on phone | as R1-R13 | phone test | open (phone locked) |

## State
| State | Enter | Leave | Shows |
|---|---|---|---|
| Idle | default | hold | grid |
| Held | hold, no move | lift → menu; move → Dragging (D3) | menu (closes on move) |
| Dragging | move after hold | lift → drop, saved once (D6) | bottom-row drop zone (D4); "Remove" or "Cancel" at top (D2) |
| Paging | finger in 24 dp edge zone | leave zone | next page after 0.45 s, repeats ~0.8 s (D7) |
| Blocked | drop on full place (D5) | next drop | "No more room here" |

## Rules
- Flow: hold and move = drag; hold and lift = menu (widget: editing page) (R4)
- Flow: drop on bottom row pins app (R1, R2)
- Flow: drop on "Remove" at top removes item (R3, R11)
- Flow: drag to screen edge changes page (R6)
- Flow: from All apps or shortcut menu, drag onto home adds item (R7, R12)
- Flow: page to bottom row or other page moves item (R2, R10)
- Edge: while dragging, top shows "Cancel" instead of "Remove" (D2, R7)
- Edge: menu opens at hold; closes when finger moves (D3)
- Edge: full place (8 apps, 5 bottom, 8 widgets) gives "No more room here", no change (D5, R8, N2)
- Edge: save once on lift; Android taking touch = no change (D6, R13)
- Edge: page with no widgets is zero height; drop target measured with localPositionOf + size (N1)

## Decisions
- D1: page to bottom row/other page MOVES; All apps or menu ADDS, old places stay; reversible; reason not recorded; 2026-12-28
- D2: "Cancel" instead of "Remove" at top for new item; reversible; reason not recorded; 2026-12-28
- D3: menu opens at hold, closes when finger moves; reversible; reason not recorded; 2026-12-28
- D4: empty bottom row is drop zone only while app dragged; reversible; reason not recorded; 2026-12-28
- D5: full place shows "No more room here", nothing changes; reversible; reason not recorded; 2026-12-28
- D6: saved once when finger lifts; Android taking touch = nothing changes; reversible; reason not recorded; 2026-12-28
- D7: side zone 24 dp, 0.45 s, then again ~0.8 s; reversible; reason not recorded; 2026-12-28

## Limits
- Real phone test open: phone locked, 2026-12-28 (R16).
- R1-R13, N1-N2: src temp Compose test on Mac, simulated touches, 2026-12-28; not on device.
- Timings (24 dp, 0.45 s, ~0.8 s) not checked on real touch input (src: handoff, 2026-12-28).
- Capacities 8 apps / 5 bottom / 8 widgets: src handoff, 2026-12-28; code not re-read.
- Shortcut drags tested only with a custom ShadowLauncherApps (src: handoff, 2026-12-28).

## Risks
- Drop onto zero-height page fails → temp Compose test after localPositionOf + size fix → pass (N1).
- Real touch timing differs from simulated → phone test → open (R16).
- Android takes touch mid-drag → simulated take-away → pass (R13); real device unverified.
- uiautomator dump fails with moving widget → screenshots (src: memory android-limits.md#uiautomator-moving-widget, 2026-12-28).
