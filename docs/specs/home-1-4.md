---
feature: home-1-4
status: built 2026-12-28
touches: {tables: [], routes: [], files: ["app/src/main/java/app/nightsky/home/HomeScreen.kt", "app/src/main/java/app/nightsky/home/AppMenu.kt", "app/src/main/java/app/nightsky/WatchService.kt", "app/src/main/java/app/nightsky/ui/LookPage.kt", "look/src/main/java/app/nightsky/look/SkyWallpaper.kt", "core/src/main/java/app/nightsky/core/HomePages.kt", "core/src/main/java/app/nightsky/core/Settings.kt"], env: []}
parts: [home-1-4-widgets.md, home-1-4-week.md, home-1-4-apps.md, home-1-4-digest.md]
updated: 2026-12-28
---
## Rows
| ID | case | input | expected | check | result |
|---|---|---|---|---|---|
| R1 | R: build | gradle testDebugUnitTest, lintDebug, assembleRelease | all exit 0 | gradle (src: handoff, 2026-12-28) | passed, exit 0 x3 |
| R2 | R: double tap empty place (MOST MISREAD: black at once; screen off only after 10 s) | switch ON in Home screen settings; double tap empty place | black full screen at once; off after 10 s; fingerprint works (D1a); switch OFF by default | phone | switch and permission prompt seen; black screen NOT tested (permission is user's to give) |
| R3 | N: double tap on app or widget | double tap app icon or widget | app opens at once; no black screen | phone | not tested on phone (see R2) |
| R4 | R: other wallpaper set | open Look page | says another wallpaper is on; button sets ours | phone | passed |
| R5 | R: shuffle once | unlock; day change | one shuffle, from WatchService only | unit/code | not seen on phone (another wallpaper set) |

## State
| state | trigger | next |
|---|---|---|
| normal | no double tap yet, or switch OFF | none |
| saved | double tap with switch ON (D1a): old screen_off_timeout saved, set to 10 s | restored on screen off, touch, app start |
| restore pending | app dies during the 10 s | restored at next start of the service |

## Rules
- Status: built, version 1.4 (versionCode 6), 2026-12-28.
- Phone results: adb on user's phone, 2026-12-28 (src: handoff, 2026-12-28). Widget rows: home-1-4-widgets.md.
- Context: Kotlin/Compose home app; no INTERNET; no accessibility service. Phone: Nothing Phone (2a), Android 17.
- Found: phone shows Nothing Atmosphere wallpaper; Night Sky live wallpaper does not run (src: adb dumpsys wallpaper, 2026-12-27).
- Found: minimum screen timeout 10 000 ms (src: adb dumpsys on phone, 2026-12-27).
- Found: Android lists 4 Nothing widgets: news, earbuds, battery photo, battery status (src: adb dumpsys on phone, 2026-12-27).
- Found: other Nothing widgets (com.nothing.hearthstone) need BIND_CARD_SERVICE = signature|preinstalled|knownSigner (src: adb dumpsys package com.nothing.cardservice, 2026-12-27).
- Flow: double tap is an optional switch in Home screen settings, OFF by default; "Modify system settings" is asked only when it is turned on.
- Flow: double tap empty place → black full-screen activity at brightness 0, at once (D1a).
- Flow: screen_off_timeout set to 10 s via WRITE_SETTINGS; old value saved first; restored on screen off, touch, app start.
- Edge: device admin lockNow() (D1b) refused fingerprint and asks PIN; not used (src: adb on phone, 2026-12-27).
- Flow: shuffle ("every unlock", "every day") runs in WatchService (USER_PRESENT, day change); changes only Night Sky's own wallpaper.
- Flow: Look page says when another wallpaper is on, with button to set ours.
- Rule: 1.4 includes built, uncommitted 1.3.1 swipe tip (home/SwipeTip.kt, FullTheme.swiper) (unverified).
- Edge: app dies during the 10 s → old timeout restored at next service start; never overwritten while restore waits.
- Edge: user changes timeout meanwhile → restore only if value is still ours.
- Edge: double tap on app or widget → only empty places count; first tap on app opens at once.
- Edge: unlock and new day at same moment → one shuffle; day key written first.

## Decisions
- D1: (a) black at once, screen off after 10 s; double tap is optional switch, OFF by default, in Home screen settings; why: lockNow() refused fingerprint, PIN needed; 2026-12-28
- D2: own clock, date, battery, photo, countdown, breath widgets replace Nothing's private ones; why: user said yes; 2026-12-28
- D3: digest for sleeping apps at set times, times customizable; messaging stays instant; why: user said yes; 2026-12-28
- D4: grants given for install, push, Drive, portfolio; why: user granted all; 2026-12-28

## Limits
- Instant screen off needs accessibility or device admin; lockNow() refuses fingerprint, asks PIN (src: adb on phone, 2026-12-27).
- No accessibility service, ever: no short-video blocking, no instant screen off through it.
- Other home apps cannot host Nothing card-service widgets (see Found).
- Black screen (D1a) not tested on phone; permission is the user's to give.
- External second review did not run (quota).

## Risks
- 10 s black before off (D1a) → user sees delay → check R2 on phone → not run (permission not given).
- lockNow() asks PIN, not fingerprint → PIN prompt → lockNow() tested on phone → PIN needed (src: adb on phone, 2026-12-27).
- Another wallpaper set → shuffle silent → check R5 → unit/code only; not seen on phone.
