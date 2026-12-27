# Night Sky: design (approved in chat, 2026-12-27)

Goal: less time in "sleeping" apps without losing messages. Pass target: the pause appears within 1.5 s in 20 of 20 opens on the Nothing Phone (2a), Android 17; after two weeks, daily time in sleeping apps is half of the 7 days before start.
Look and wording: docs/preview.html is the first visual source (dot characters, widgets, skip steps). Since 1.3 the pictures are drawn by shaders in look/src/main/assets/sky.

## What it is
Kotlin + Jetpack Compose, minSdk 33, one phone user, no account, NO INTERNET permission, backups off. By default it does not replace the launcher, so Nothing's own widgets keep working.

- **Allowed list:** every app with a launcher icon is asleep (gated) unless allowed. New installs are asleep. Never gated: this app, the current home app, settings, dialer, default SMS app, keyboard, system UI, and any package with no launcher icon. The list is preselected (messaging, maps, banking, tools) and the user reviews it before pressing Start.
- **Detection:** foreground service (specialUse) polls UsageStatsManager.queryEvents every 400 ms while the screen is on and unlocked, and stops polling when it is off. A sleeping app in front without a pass opens GateActivity on top (own task, excluded from recents). "Display over other apps" gives the right to start it from the background.
- **Pause:** wait = first + extra x (visit - 1) + extra for this part of the day, capped at 300 s. Visits reset at 04:00. Then "Turn back" (mood tap, optional shuffle, go home) or "Go in" (a pass for N minutes for that app only; when it ends and the app is in front, the pause returns as a new visit).
- **Skip (small dot X, top right):** hold 3 s, reason, random 10-character code (a wrong letter gives a new code, paste blocked), fingerprint. The countdown is frozen meanwhile. Skips per day: any number the user types, or unlimited; default 2.
- **Drawer:** a calm dot-style page for secondary apps (Settings, Files, Calculator...), opened from its own home screen icon or widget, with search. Preselected with system tools, which always open at once; the user can add any app. A sleeping app in the drawer still pauses.
- **Breathing:** water rises over the picture while breathing in and falls while breathing out; one plain function gives the level, so words and water agree. The one-minute breath uses the same wave.
- **Look:** live wallpaper with 10 colour and 6 dot pictures, and the user's own photos or SVG files (placed and cut once, then kept as a picture inside the app). Brightness, a still switch, and shuffle over the ticked pictures (by hand, every unlock, every day, every turn back). The lock screen can have its own picture: with Night Sky as the wallpaper it moves there too, otherwise the phone gets it once as a still picture. 5 widgets drawn as bitmaps. Icon pack with awake and asleep characters. Inside Night Sky the icons can also be Nothing style (one-colour), the phone's own, or any installed icon pack; a sleeping app is always grey with a red z.
- **Full theme (off by default):** a home screen behind a disabled activity alias, so the phone only knows about it after the user switches it on. Up to 6 named pages with up to 8 apps and 4 widgets each, up to 5 apps always at the bottom, five clock faces. Swiping up opens all apps (search at the bottom; the rail shows A to Z, letters without an app are faint and the finger goes to the nearest one), pulling down there goes home, pulling down on a page opens the notifications. Holding an app shows its Android shortcuts, which can also go to the lock screen. Dots at the bottom change page by tap or by sliding along them, with the page name above the finger. Pages, apps and shortcuts are sorted by dragging; TalkBack gets "move up" and "move down" instead. Off returns the old launcher untouched.
- **Lock screen shortcuts:** Android has no way for an app to add lock screen buttons, so up to 4 shortcuts (an app, an app's own shortcut or a home page) sit in one silent notification that exists only while the phone is locked. Until the user makes a list, the first pages are used, so the switch alone shows something. Other Night Sky notifications stay quiet, because Android folds two louder ones together and the row shrinks to a title. A tap asks for the unlock first. They need the pause service, so they are gone while Night Sky is stopped.
- **YouTube Shorts:** not blocked by Night Sky. That needs an accessibility service, and bank apps (seen on 2026-12-27) refuse to run while any is on. The Apps page explains YouTube's own Shorts feed limit of 0 minutes instead.
- **Notifications (off until switched on, needs one Android permission):** per app: always reach me, normal, silent, only in Night Sky, or blocked. Defaults: messaging always reaches the user, sleeping apps are silent, the rest is untouched. Quiet times: name, weekdays, from, to, one choice for sleeping apps and one for other apps; the stricter choice wins. Calls, alarms, ongoing, media and system notifications are never touched. Held ones are listed inside the app for 7 days.
- **Added by us:** making a rule looser needs a 30 s breath first (stricter applies at once), a silent "1 minute left" note before the time inside ends, and a Sunday 19:00 recap.
- **Data:** each pause is one row in a local SQLite table. The week view opens on today: a line per day, a day and time table (tap, slide or hover shows the pauses behind a number), outcomes, reasons, and one suggestion that needs at least 10 pauses. A delete-all button.

## Failure table
| Case | What happens | Handling |
|---|---|---|
| Service killed by the system | the pause silently stops | START_STICKY, boot and app-update receivers, battery exemption request, live wallpaper and the 15-minute check restart it; heartbeat; home screen of the app and a notification say when it was off |
| Same app event read twice | two pauses, visit counted twice | one open pause per app; a pause that is open or was left under 60 s ago is resumed with its remaining time, not counted again |
| Call or alarm during a pause | the pause closes | resumed with the remaining time |
| Go in, then the sleeping app is in front again | endless loop | pass is saved BEFORE the pause closes; the check reads the pass first |
| Clock or time zone changed | waits or passes break | waits and passes use elapsedRealtime plus boot count; only the day key uses the wall clock |
| Reboot | old passes look valid | pass stores the boot count; other boot = no pass |
| Two taps on Turn back / Go in / fingerprint success | event logged twice | outcome is written once per pause id (unique key) |
| Crash between saving a pass and logging | one missing row in data | accepted order: pass first, then log; never blocks the user |
| Permission removed later | pause cannot appear | health check shows which one, with a button to fix it |
| No fingerprint enrolled | skip impossible | falls back to the phone's screen lock; if none, the code step is the last one |
| Skip limit reached / 0 | X still shown | "No skips left. They come back tomorrow." |
| Unlimited skips | counter meaningless | shows "Unlimited skips"; every skip is still logged |
| Split screen / picture-in-picture | a sleeping app may stay visible | the last resumed app is the one checked; PiP of a passed app is ignored |
| Home app, dialer or keyboard gated by mistake | phone unusable | hard never-gate list computed at run time, cannot be switched off |
| Login page opens in a sleeping browser | user must pause during login | accepted: the pass then lasts N minutes |
| App removed / list changed | stale names | the allowed list keeps package names only; unknown ones are ignored |
| Wallpaper battery use | drain | draws only when visible; the frame rate and sharpness follow what the phone can do, 8 frames a second in battery saver, one frame a minute when still |
| A notification arrives before Android tells us | a very short sound is possible for silent apps | removed at once and shown again silently; the app links to Android's own per-app switch for perfect silence |
| Listener restarted by Android | the same notification handled twice | handled once per key and post time |
| Reply button on a silenced message | lost | the silent copy keeps the original actions and tap target |
| Quiet time crosses midnight | ends too early | belongs to the day it starts on |
| Home permission question refused | half-on theme | the alias is switched off again |
| App on a page or shortcut removed | dead icon | not shown; a shortcut to a removed page is dropped |
| Another app's widget or icon pack is broken | home screen or list crashes | widget calls are guarded; icons fall back to the characters |
| Many apps woken at once | the breath is dodged | one breath for the whole batch, then one write |
| Own picture removed while in use | empty wallpaper | the default comes back; a still copy that Night Sky put on the lock screen is taken off, one set by anyone else stays |
| Broken or huge photo or SVG | crash or no memory | sizes are capped while reading, links inside an SVG are not opened, a failure shows a message and keeps the old picture |
| A shader does not run on a phone | black wallpaper | logged, a plain dark ground is drawn |
| Uninstall | nothing left | all data is app-private |
