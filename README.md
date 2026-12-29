# Night Sky

A calm digital-detox theme for Android, made for the Nothing Phone. Apps that eat your time fall asleep: opening one shows a short breathing pause first, and the pause grows with every visit. Messages still reach you.

[![Night Sky demo](docs/demo/demo.webp)](docs/demo/demo.mp4)

[Watch the video](docs/demo/demo.mp4) (55 seconds, recorded on a clean Android emulator with made-up data)

![Six of the moving pictures](docs/demo/pictures.webp)

![The ten widgets](docs/demo/widgets.webp)

- **Sleeping apps:** search, filter and change many at once. New apps start asleep, or awake if you prefer.
- **The pause:** water rises and falls over your picture as you breathe in and out, a growing wait, one mood tap, and a hard-to-use skip (hold, reason, random code, fingerprint) with your own daily limit or none.
- **Look:** sixteen moving pictures (ten in colour, six in dots) that react to touch, or your own photo or SVG. Choose one for the home screen and one for the lock screen, let them shuffle, or switch to a still picture. Ten widgets drawn in dots, one of them a drawer whose apps open at a tap (add several, each with its own name and apps), and app characters that close their eyes. Nothing style, phone icons and installed icon packs also work.
- **Full theme (optional):** a home screen with only a few apps on named pages, up to five more always at the bottom, five clock faces and room for widgets from any app. Pull down for notifications, swipe up for all apps with an A to Z rail, search and a switch to see the newest installs first. Hold an app for its shortcuts, or hold and move it: apps, shortcuts and widgets are dragged to any place, to another page, to the bottom row or off the screen. Apps can also be pulled out of the full list onto a page. Optional: tap twice to turn the screen off.
- **Lock screen shortcuts:** up to four apps, app shortcuts or home pages, starting with your first pages.
- **Notifications:** always, normal, silent, only in Night Sky, blocked, or collected and shown together at the times you choose, per app and by schedule.
- **Your week:** one number for the day and how it compares, then a table of apps and times of day. Tap an app to see when it was open and what you did at each pause.

![Your week: a day and the whole week, with made-up data](docs/demo/week.webp)

It has no internet permission and uses no accessibility service. Everything stays on the phone.

## Build
Needs JDK 21 and the Android SDK (platform 37.2). Put `sdk.dir=/path/to/sdk` in `local.properties`, then:

```
./gw testDebugUnitTest lintDebug :app:assembleRelease
adb install -r app/build/outputs/apk/release/app-release.apk
```

The release build is signed with your local debug key, so it is for your own phone only.

Icons for more apps: put your own lists in `look/local/` (ignored by git) and run `node look/tools/icons.mjs`.

Design and failure cases: [docs/design.md](docs/design.md).

## Licence
[MIT](LICENSE): use it, change it and share it, as long as the notice stays in. The fonts Doto and Familjen Grotesk have their own licences (OFL) in `look/licences`. SVG files are drawn with [AndroidSVG](https://github.com/BigBadaboom/androidsvg) (Apache 2.0).
