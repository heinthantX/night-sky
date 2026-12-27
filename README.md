# Night Sky

A calm, dot-matrix digital-detox theme for Android, made for the Nothing Phone. Apps that eat your time fall asleep: opening one shows a short breathing pause first, and the pause grows with every visit. Messages still reach you.

[![Night Sky demo](docs/demo/demo.webp)](docs/demo/demo.mp4)

[Watch the video](docs/demo/demo.mp4) (50 seconds, recorded on a clean Android emulator with made-up data)

- **Sleeping apps:** search, filter and change many at once. New apps start asleep.
- **The pause:** a picture that breathes in and out with you, a growing wait, one mood tap, and a hard-to-use skip (hold, reason, random code, fingerprint) with your own daily limit or none.
- **Look:** six moving wallpapers with shuffle and brightness, five widgets, and app characters that close their eyes. Nothing style, phone icons and installed icon packs also work.
- **Full theme (optional):** a home screen with only a few apps on named pages. Tap or slide the dots to change page; drag to sort.
- **Lock screen shortcuts:** up to four apps or home pages, starting with your first pages.
- **Notifications:** always, normal, silent, only in Night Sky, or blocked, per app and by schedule.
- **Your week:** when you slip, why, and one suggestion.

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
[MIT](LICENSE): use it, change it and share it, as long as the notice stays in. The fonts Doto and Familjen Grotesk have their own licences (OFL) in `look/licences`.
