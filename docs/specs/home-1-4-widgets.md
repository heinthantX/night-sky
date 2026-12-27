---
feature: home-1-4-widgets
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/src/main/java/app/nightsky/home/HomeWidgets.kt", "app/src/main/java/app/nightsky/home/WidgetActivity.kt", "app/src/main/java/app/nightsky/home/HomeScreen.kt", "WidgetArt.kt"], env: []}
parts: [home-1-4.md, home-1-4-week.md, home-1-4-apps.md, home-1-4-digest.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R6 | R: edit mode | hold widget | edit mode on home screen; drag, corner resize, X remove, plus add; opens from hold menu | phone | passed (drag, resize, remove, add) |
| R7 | R: old widgets | update with saved widgets | full-width rows, same order | phone | passed; 3 old widgets kept |
| R8 | R: grid | page with widgets | 4 columns | phone | passed |
| R9 | R: hold empty place | hold empty place | menu: Edit this page, Add a widget, Wallpaper and look, Home settings, Open Night Sky | phone | passed |
| R10 | R: widget list | open widget picker | grouped by app name with letter rail; own clock, date, battery, photo, countdown, breath (D2) | phone | passed; countdown, clock, breath, photo added |

## Rules
- Flow: widgets in 4-column grid per page; edit mode on home screen: drag move, corner resize, X remove, plus add.
- Flow: apps on the page can be dragged in edit mode.
- Flow: old saved widgets become full-width rows, same order; clock stays on top.
- Flow: hold empty place → menu: Edit this page, Add a widget, Wallpaper and look, Home settings, Open Night Sky.
- Flow: widget list grouped by app name with letter rail; own clock, date, battery, photo, countdown, breath widgets.
- Flow: own widgets use a separate layout for low wide places (WidgetArt.kt).
- Edge: widget app removed → its place shows nothing; removable in edit mode.
- Edge: two widgets on one place → moved one lands; others move down.

## Risks
- Old saved widgets reflow → layout changes → check R7 on phone → passed; 3 old widgets kept.
