---
feature: home-1-4-digest
status: built 2026-12-28
touches: {tables: ["held table (name unverified): new column delivered"], routes: [], files: ["core/src/main/java/app/nightsky/core/Quiet.kt", "quiet/src/main/java/app/nightsky/quiet/QuietListener.kt", "quiet/src/main/java/app/nightsky/quiet/HeldStore.kt", "quiet/src/main/java/app/nightsky/quiet/NotifyScreen.kt"], env: []}
parts: [home-1-4.md, home-1-4-week.md, home-1-4-apps.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 | R: digest at set times | "At set times" with custom time 00:20 (D3) | held ones appear in notification panel at each set time | phone | passed; card came at 00:20 by exact-window alarm |
| R2 | R: one card per app | two held notifications from one app | one card for that app | phone | passed |
| R3 | N: always-reach, calls, alarms, media | such a notification while digest is on | never held | unit test | unit test only |
| R4 | N: messaging | message while digest is on | shown instantly, not held | unit test | unit test only |

## Rules
- Flow: notification choice "At set times" plus list of times with weekdays.
- Flow: set times are customizable (home-1-4.md D3).
- Rule: needs "Manage my notifications" switch ON; it is OFF on the phone now (src: adb on phone, 2026-12-28).
- Flow: held notifications stored in existing table; new column delivered.
- Flow: at each time, held ones appear in notification panel, one card per app.
- Flow: card uses fixed notification id per app; a second run replaces the card.
- Flow: a held one is marked delivered after it is shown.
- Rule: always-reach apps, calls, alarms, media are never held.
- Rule: only apps the user or the default put there are held.
- Rule: messaging stays instant.
- Edge: digest alarm late in deep sleep; exact-window alarm used (phone: 00:20 card at 00:20, 2026-12-28).
- Edge: app woken while some wait → waiting ones shown within about a minute; not seen on phone.
- Edge: digest runs twice, or crashes halfway → fixed id per app; second run replaces card; marked delivered after shown.
- Edge: phone off at set time, or clock or time zone changed → on start, missed time delivered at once; next alarm computed again.
- Edge: digest time inside a quiet time that keeps everything in the app → delivered when quiet time ends.
- Edge: control switched off, or app no longer "At set times", while some are waiting → waiting ones delivered at once.
- Edge: after restart the tap target is gone → tap opens the app.
- Edge: notification permission missing → originals are not touched.
- Edge: message already read on another device → may still show in the card (accepted).
- Edge: one-time login codes from a held app → only user- or default-chosen apps are held; messaging and bank apps stay untouched.

## Limits
- Deep-sleep lateness up to about 10 min: unverified for exact-window alarm.
- Message already read on another device may still show in card (accepted).

## Risks
- Alarm late in deep sleep → card appears after the set time → check: run with phone in deep sleep → unverified.
- Digest runs twice or crashes → duplicate cards → check: run twice; one card per app remains → unverified.
