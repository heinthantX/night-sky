---
feature: home-1-4-week
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/src/main/java/app/nightsky/ui/WeekView.kt", "UseStore.kt", "Usage.kt"], env: []}
parts: [home-1-4.md, home-1-4-apps.md, home-1-4-digest.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 | R: opens on today | open week page | opens on today (day starts 04:00); day bars Mon-Sun; "Whole week" chip; head card: total against a usual day | phone | passed (real data) |
| R2 | R: one table | open week page | row per app; hour columns 4-10, 10-14, 14-18, 18-22, 22-4, Total; whole week: days as columns; one red peak cell | phone | passed (real data) |
| R3 | R: sort and switch | open week page | sleeping apps only by default; "Also show awake apps" switch | phone | passed (real data) |
| R4 | R: tap row | tap app row | strip of that day and its pauses | phone | passed (real data) |
| R5 | R: measure switch | switch Time / Pauses | table shows selected measure | phone | passed (real data) |
| R6 | R: fold | open week page | reasons folded | phone | local render only; not on phone |

## Rules
- Flow: opens on today; day bars Mon-Sun; "Whole week" chip.
- Flow: head card shows total against a usual day.
- Flow: Time / Pauses switch.
- Flow: one table; hour columns 4-10, 10-14, 14-18, 18-22, 22-4, Total; one red peak cell.
- Flow: "Whole week" shows days as columns.
- Flow: "Also show awake apps" switch; default sleeping apps only.
- Flow: tap row → strip of that day and its pauses.
- Flow: reasons folded.
- Rule: use.db keeps 60 days (src: UseStore.kt, 2026-12-28); rules in Usage.kt.
- Rule: "opened N times" joins gaps under 1 minute into one visit.
- Edge: Android has no events for an older day → shown as "no data", never 0.
- Edge: app used over midnight or across parts of the day → minutes split at the border.

## Limits
- Number of days Android keeps usage events: not in handoff (unverified).

## Risks
- Older day with no events shown as 0 → user reads false zero → check "no data" on an old day → unverified (not in handoff).
- Older days vanish after Android drops events → use.db keeps 60 days → passed on phone with real data (R1-R5).
