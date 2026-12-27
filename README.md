# Stellar

[![Download pre-release](https://img.shields.io/github/v/release/thedhamibro/stellar?include_prereleases&label=download%20pre-release&style=for-the-badge)](https://github.com/thedhamibro/stellar/releases)

An Android launcher forked from [Stario](https://github.com/albu-razvan/Stario) by Răzvan Albu.

It uses Stario as a base, but it doesn't follow Stario's vision. I'm taking it in my own direction, so expect things to look and work differently over time. Stario itself is archived, so please don't send Stellar bugs there.

It's still early, so expect bugs. You can get the APK from [releases](https://github.com/thedhamibro/stellar/releases).

## What's different so far

**Search**
- Enter opens the top app, or searches the web if nothing matches
- Typing an app's full name can open it straight away
- Apps you open more often come up first
- Initials work, so `yt` finds YouTube
- Type `45*12` to get the answer, tap it to copy
- Type a link to open it
- Search can open together with the app drawer

**Folders**
- Sort apps by most used, A to Z or your own order
- A folder with your most used apps
- Resize folders by dragging their corners, and pick how many columns you want
- Export your categories as text, sort them with an AI chat, paste the answer back

**Other**
- Back up and restore settings
- Updated libraries

## Building

You need Java 17 and Android SDK 36. Runs on Android 10 and newer.

    bash gradlew assembleDebug

The APK ends up in `app/build/outputs/apk/debug/`. It installs next to the release version, so you won't lose your setup.

## License

GPL-3.0, same as Stario. See [LICENSE.md](LICENSE.md). Most of the code is still Răzvan's work, and the original copyright notices are in place.
