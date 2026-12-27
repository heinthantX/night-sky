# Android Limits

## Rules
- Swipe-up opens old launcher after default home change; one force stop fixes it (#swipe-old-launcher)
- Set swipe tip flag before Android's home question, not after (#swipe-tip-flag-order)
- Only 4 Nothing widgets are normal Android widgets; others need signature permission (#nothing-card-widgets)
- No accessibility service, ever; some bank apps refuse to run with one (#no-accessibility)
- Shuffle runs in WatchService; changes only Night Sky's own wallpaper (#shuffle-wallpaper-only)
- Device admin lockNow() refuses fingerprint and asks for PIN (#device-admin-locknow)
- uiautomator dump fails while a moving widget is on screen; use screenshots (#uiautomator-moving-widget)
- localBoundingBoxOf returns empty rect for zero-height nodes; use localPositionOf plus size (#zero-height-bounds)
- Robolectric + compose ui-test can simulate drags on HomeScreen; shortcuts need custom ShadowLauncherApps (#robolectric-drag-tests)
- Menus: always use app/src/main/java/app/nightsky/ui/Menu.kt, never plain DropdownMenu/Popup (#menu-outside-touch)
- Clocks: coroutine delay freezes during sleep; re-read time in repeatOnLifecycle(STARTED) (#clock-sleep-reread)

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

## Zero-height bounds
_Fix_

A page without widgets has zero height. Compose localBoundingBoxOf returns an empty rect for it, so nothing could be dropped there. Fix: measure the target with localPositionOf plus size (src: temp Compose test on Mac, 2026-12-28). Code: app/home/HomeScreen.kt drop. Spec: home-1-5-drag.md (N1).

## Robolectric drag tests
_Convention_

Robolectric with compose ui-test can simulate drags and touches on the real HomeScreen (src: temp Compose test on Mac, 2026-12-28). Shortcut drags need a custom ShadowLauncherApps (src: handoff, 2026-12-28). Spec: home-1-5-drag.md.

## Menu outside touch
_Fix_

A plain Compose DropdownMenu/Popup closes on an outside touch. A back swipe starts with a touch beside the menu: the plain menu is removed at that touch, then androidx.navigationevent 1.1.0 (still in 1.2.0) throws "This input is not added to any dispatcher." Seen on phone 2026-12-28 01:04 (src: phone, 2026-12-28). Reproduced in temp Robolectric test (src: Mac, 2026-12-28). Menu.kt closes when the finger lifts; dialogs already close on finger up. Use app/src/main/java/app/nightsky/ui/Menu.kt.

## Clock sleep reread
_Fix_

A coroutine delay stands still while the phone sleeps. Clocks re-read the time in repeatOnLifecycle(STARTED) (src: handoff, 2026-12-28).
