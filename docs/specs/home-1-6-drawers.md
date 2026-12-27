---
feature: home-1-6-drawers
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["Settings.kt (core)", "Widgets.kt (look)", "DrawerActivity.kt (app)", "ui/Drawer.kt (app)"], env: []}
parts: []
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 (most misread) | R: unedited widget | widget with no `drawer_of_<id>` key | shows main drawer list; follows later main-list changes | Robolectric (temp) on DrawerActivity; GateTest.eachDrawerWidgetHasItsOwnApps | Mac pass; phone open (src: handoff, 2026-12-28) |
| R2 | R: edit isolated | edit widget A | only A changes; main list and widget B unchanged | Robolectric (temp); GateTest.eachDrawerWidgetHasItsOwnApps | Mac pass; phone open (src: handoff, 2026-12-28) |
| R3 | R: emptied widget | remove all apps from widget | widget stays empty | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R4 | R: name | set name, max 24 | shown as title; saved once when leaving Edit | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R5 | R: reset | tap "Use the apps of the Drawer icon" | back to main list; name stays | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R6 | N: wrong target | Drawer icon, unknown id, deleted widget, or widget of another kind | opens main drawer | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R7 | R: same page, other widget | another widget asks for same page | list switches (onNewIntent) | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R8 | R: page restart | activity restarts | widget keeps its list (saved state) | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |
| R9 | R: widget deleted | delete widget | its list and name forgotten (SkyProvider.onDeleted) | Robolectric (temp); GateTest | Mac pass; phone open (src: handoff, 2026-12-28) |

## Rules
- Key `drawer_of_<widget id>` holds that widget's apps and order (src: handoff, 2026-12-28).
- Key `drawer_name_<widget id>` holds that widget's title, max 24 chars (src: handoff, 2026-12-28).
- Widget id `0` = main drawer, Settings key `drawer`.
- Flow: unedited widget shows main list and follows its changes.
- Flow: edit in one widget saves only that widget's keys.
- Edge: emptied widget stays empty; it does not fall back to main list.
- Flow: name saved once, when leaving Edit.
- Flow: "Use the apps of the Drawer icon" returns to main list; name stays.
- Edge: Drawer icon, unknown id, deleted widget, or other-kind widget opens main drawer.
- Flow: same page requested by another widget switches list in onNewIntent.
- Flow: page restart keeps widget's list via saved state.
- Flow: SkyProvider.onDeleted forgets the deleted widget's list and name.
- Edge: no migration; old widgets have no list of their own, so show main list.
- Edge: rollback to 1.5 ignores the keys; widgets show main list.

## Decisions
- D1: per-widget keys over shared `drawer`; editing one widget changed all; 2026-12-28 (src: handoff, 2026-12-28)
- D2: no migration of old widgets; they have no own list to copy; 2026-12-28 (src: handoff, 2026-12-28)

## Limits
- Phone test not run; all rows Mac-only (src: handoff, 2026-12-28).
- Robolectric test is temporary; not kept as a permanent test (src: handoff, 2026-12-28).
- Rollback to 1.5 behavior is stated, not tested: unverified.

## Risks
- Orphan keys after widget delete → R9 check run → Mac pass; phone open (src: handoff, 2026-12-28).
- Rollback to 1.5 shows wrong list → no check run → unverified.
