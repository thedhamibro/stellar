# Stellar

[![Download pre-release](https://img.shields.io/github/v/release/thedhamibro/stellar?include_prereleases&label=download%20pre-release&style=for-the-badge)](https://github.com/thedhamibro/stellar/releases)

An Android launcher forked from [Stario](https://github.com/albu-razvan/Stario) by Răzvan Albu.

It uses Stario as a base, but it doesn't follow Stario's vision. I'm taking it in my own direction, so expect things to look and work differently over time. Stario itself is archived, so please don't send Stellar bugs there.

It's still early, so expect bugs. You can get the APK from [releases](https://github.com/thedhamibro/stellar/releases). Updates install over the previous version and keep your settings.

## Screenshots

<p>
  <img src="docs/screenshots/home.png" width="180" alt="Home screen">
  <img src="docs/screenshots/drawer.png" width="180" alt="Category drawer">
  <img src="docs/screenshots/folder.png" width="180" alt="An open folder">
</p>
<p>
  <img src="docs/screenshots/search-apps.png" width="180" alt="Search finds YouTube with yt">
  <img src="docs/screenshots/search-calculator.png" width="180" alt="Search as a calculator">
  <img src="docs/screenshots/settings.png" width="180" alt="Settings">
</p>

## What's different so far

**Search**
- Enter opens the top app, or searches the web if nothing matches
- Typing an app's full name can open it straight away
- When only one app matches what you typed, it opens by itself (Settings > Search, on by default)
- Optional close matches for typos, off by default
- Apps you open more often come up first
- Initials work, so `yt` finds YouTube
- Type `45*12` to get the answer, tap it to copy
- Type a link to open it
- Search can open together with the app drawer

**Folders**
- Sort apps by most used, A to Z or your own order
- A folder with your most used apps, which you can switch off
- On first start it can fill that folder from your Android usage history, if you allow usage access. You can say no
- Resize folders by dragging their corners, and pick how many columns you want
- Export your categories as text, sort them with an AI chat, paste the answer back
- The export can carry folder sizes, order and columns, and optionally open counts, hidden apps and screen size
- Every import can be undone, and you can restore the layout from your last export

**Other**
- Back up and restore settings
- Double tap to lock works more reliably
- Updated libraries

## Building

You need Java 17 and Android SDK 36. Runs on Android 10 and newer.

    bash gradlew assembleDebug

The APK ends up in `app/build/outputs/apk/debug/`. It installs next to the release version, so you won't lose your setup.

## License

GPL-3.0, same as Stario. See [LICENSE.md](LICENSE.md). Most of the code is still Răzvan's work, and the original copyright notices are in place.
