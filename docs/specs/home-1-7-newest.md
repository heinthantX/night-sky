---
feature: home-1-7-newest
status: built 2026-12-30
touches: {tables: [], routes: [], files: ["Settings.kt (core)", "Logic.kt (core)", "Phone.kt (core)", "home/FullTheme.kt (app)", "home/HomeScreen.kt (app)"], env: []}
parts: []
updated: 2026-12-30
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 (most misread) | R: came with phone | system app, or app with no date | listed last under "Came with the phone", sorted by name | LogicTest.newestInstallsComeFirst | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R2 | R: groups | installs in this week, this month, earlier | headings "This week", "This month", then "LLLL yyyy" months, newest first | LogicTest.newestInstallsComeFirst; temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R3 | R: same date | apps with same install date | sorted by name | LogicTest.newestInstallsComeFirst | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R4 | R: future date | install date after today | counts as "This week" | LogicTest.newestInstallsComeFirst | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R5 | R: switch | tap A–Z / Newest switch beside search | list changes order | temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R6 | R: remembered | choose Newest, close All apps, reopen | Newest still chosen | temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R7 | N: letter rail in Newest | open Newest list | letter rail hidden | temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R8 | R: search in Newest | type in search while Newest | keeps Newest order; no headings | temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R9 | R: drag from Newest | drag app from Newest list onto a page | drop works | temp Robolectric on HomeScreen | Mac pass; phone not tried (src: handoff, 2026-12-30) |
| R10 | R: large font | font scale above 1.3 | switch shown above search box | screenshot only | unverified (src: handoff, 2026-12-30) |
| R11 | R: existing users | upgrade with no saved choice | stays A–Z | none named in handoff | unverified (src: handoff, 2026-12-30) |

## Rules
- Key `newest_first` in core Settings; default `false` = A–Z (src: handoff, 2026-12-30).
- Source: `Phone.kt` `installedAt` = `PackageInfo.firstInstallTime`; `cameWithPhone` = `FLAG_SYSTEM` (src: handoff, 2026-12-30).
- `AppLists.byDate` builds the Newest order; `AppGroup` and `Since` hold groups (src: handoff, 2026-12-30).
- Switch lives in `home/HomeScreen.kt` `AllApps`; heading text from `SinceTitle` (src: handoff, 2026-12-30).
- Scope: All apps list only; Calm drawer unchanged (D1).
- Flow: choice is remembered after closing the list.
- Flow: Newest groups are This week, This month, then "LLLL yyyy" months.
- Flow: "This week" starts from the locale's first weekday.
- Flow: same install date sorts by name.
- Edge: system apps and apps with no date go last, under "Came with the phone", by name.
- Edge: a date in the future counts as This week.
- Flow: search keeps the chosen order and shows no headings.
- Flow: dragging an app from Newest onto a page works.
- Edge: letter rail is hidden in Newest.
- Edge: font scale above 1.3 puts the switch above the search box.
- Edge: default stays A–Z for existing users.

## Decisions
- D1: Newest sort on All apps only, not Calm drawer; user chose it; 2026-12-30 (src: handoff, 2026-12-30)

## Limits
- Updates keep the install date; reinstalling gives a new date (src: handoff, 2026-12-30).
- Apps copied from an old phone probably share the set-up day: unverified.
- Phone not tried; all checks are Mac only (src: handoff, 2026-12-30).
- Temporary Robolectric test on HomeScreen is not kept (src: handoff, 2026-12-30).
- Large-letter layout has screenshot only, no automated check (src: handoff, 2026-12-30).

## Risks
- Wrong date source on phone → LogicTest.newestInstallsComeFirst run → Mac pass; phone not tried.
- Switch overlaps search at large font → screenshot only → unverified.
- Drag from Newest fails → temp Robolectric on HomeScreen run → Mac pass.
