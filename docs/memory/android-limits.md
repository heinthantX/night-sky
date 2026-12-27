# Android Limits

## Rules
- Swipe-up opens old launcher after default home change; one force stop fixes it (#swipe-old-launcher)
- Set swipe tip flag before Android's home question, not after (#swipe-tip-flag-order)
- Only 4 Nothing widgets are normal Android widgets; others need signature permission (#nothing-card-widgets)
- No accessibility service, ever; some bank apps refuse to run with one (#no-accessibility)
- Shuffle runs in WatchService; changes only Night Sky's own wallpaper (#shuffle-wallpaper-only)
- Device admin lockNow() refuses fingerprint and asks for PIN (#device-admin-locknow)
- uiautomator dump fails while a moving widget is on screen; use screenshots (#uiautomator-moving-widget)

## Swipe-up opens old launcher
_Fix_

The phone's own launcher draws the swipe gesture and can keep its old home target after the default home app changes. Seen on Nothing OS; one force stop of that launcher fixed it (src: adb dumpsys activity service TouchInteractionService, 2026-12-27). No app may stop another, hence the tip in home/SwipeTip.kt. That switching the full theme off and on causes it: unverified.

## Swipe tip flag order
_Fix_

The swipe tip flag must be set BEFORE Android's home question. Android opens the new home screen before the answer comes back. Code: home/HomeSetupActivity.kt.

## Nothing card widgets
_Architecture_

Only 4 Nothing widgets are normal Android widgets (news, earbuds, battery photo, battery status). Others go through com.nothing.cardservice with permission BIND_CARD_SERVICE, protection signature|preinstalled|knownSigner, so no other home app can host them (src: adb dumpsys package com.nothing.cardservice, 2026-12-27).

## No accessibility
_Decision_

No accessibility service, ever: some bank apps refuse to run while one is on. So no short-video blocking and no instant screen off through it.

## Shuffle wallpaper only
_Architecture_

Shuffle ("every unlock", "every day") runs in WatchService (USER_PRESENT, day change). It changes only Night Sky's own wallpaper. With another wallpaper set, the Look page says so (src: look/SkyWallpaper.kt; phone wallpaper read by adb dumpsys wallpaper, 2026-12-27).

## Device admin lockNow()
_Decision_

Double tap screen off does not use device admin lockNow(): on the phone it refused the fingerprint and asked for the PIN (src: adb on phone, 2026-12-27). Chosen instead: black screen plus screen_off_timeout 10 s (home-1-4.md D1).

## uiautomator dump with moving widget
_Fix_

`uiautomator dump` fails while a moving widget is on screen. Take screenshots instead (src: adb on phone, 2026-12-28).
