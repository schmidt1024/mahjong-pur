<img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="Mahjong Pur icon">

# Mahjong Pur

Mahjong solitaire for Android with a four-slot tray and large, hard, always solvable puzzles.
No ads, no tracking, no internet permission.

Website with a small puzzle to try: https://schmidt1024.github.io/mahjong-pur/

<p>
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="240" alt="A game in progress">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="240" alt="Start screen with levels and daily puzzle">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3.png" width="240" alt="Statistics with streak and wins per day">
</p>

## Install

Needs Android 8.0 or later.

### With updates: Obtainium

[Obtainium](https://github.com/ImranR98/Obtainium) installs apps straight from their GitHub releases and tells you about
new versions.

1. Install Obtainium, open it and tap **Add**.
2. Paste `https://github.com/schmidt1024/mahjong-pur` into **App source URL** and tap **+**.
3. Tap **Install**. The first time, Android asks you to allow installs from Obtainium; if you end up back in the list
   afterwards, open the entry and tap **Install** again.

### With updates: F-Droid app

Mahjong Pur is not in the main F-Droid repository. It has its own one, which you add once to the F-Droid app:
**Settings → Repositories → +**, then paste

    https://schmidt1024.github.io/mahjong-pur/fdroid/repo?fingerprint=1BBC9AFEDE220966E0ED6BD7EFE6E462AB358500896BED69A2392D4BC34FD349

It holds the same APKs as the GitHub releases, so you can switch between both ways without reinstalling.

### Just the APK

Download it from the [latest release](https://github.com/schmidt1024/mahjong-pur/releases/latest) and open it on the
phone. The app has no internet permission, so it cannot tell you about new versions.

### Signature

All releases are signed with the same key. SHA-256 of the certificate:

    def00ff7fce228ce7f835e6c5e58ddf6af1dfb2301c473c74082821d3a15eeea

## Rules

A tile is free if nothing lies on it and its left or right side is open. Free tiles go to the tray, pairs
disappear, four singles lose. Face-down tiles turn over once they are free.

## How puzzles are made

`Dealer` plays an empty board to the end and writes the faces down as it goes, so every deal has a solution.
From 32 candidates it keeps the one whose measured win rate for a quick, non-planning player is closest to the
tier's target and, on the harder tiers, rarely shows a ready-made pair. `Solver` (beam search) powers hints from any position.

## Build

Needs JDK 17+ (a full JDK, not just a runtime) and the Android SDK.

    ./gradlew :app:testDebugUnitTest :app:assembleDebug

For judging how the game feels on a phone use `:app:assemblePlaytest`: optimised like a release, signed with the
debug key, installs over the debug app.

`:app:assembleRelease` signs the APK if `keystore.properties` exists in the project root (`storeFile` as an absolute
path, `storePassword`, `keyAlias`, `keyPassword`; never commit it). Without that file the APK stays unsigned.

Tile artwork is drawn in code (`TileArt.kt`); the sounds for a lost and a won game are
synthesised by `tools/make_sounds.py`. The tile sounds are cut by `tools/cut_tiles.py` from
[Domino pieces 2](https://freesound.org/people/Macif/sounds/329100/) by Macif (CC0).

### Releasing

F-Droid rebuilds every release and compares it with the published APK. Leftovers of earlier builds can change the
bytecode, so build the APK from the committed state and from scratch:

    ./gradlew --no-build-cache --no-configuration-cache clean :app:assembleRelease

Before publishing, compare it with a build from a fresh clone; apart from the signature they must be identical.

After publishing a GitHub release, `tools/update_fdroid_repo.sh` rebuilds the F-Droid repository in `docs/fdroid/repo`
from the three latest releases; commit the result.

## Donate

The app is free and stays free. If you enjoy it, you can give something with Monero:

    43fWoF9hUBMWj4v4PTDu4ajMHPq5cZsJ769N6XTirjXbTa1sKwcZirtKvJ2xJTTYQa1ZyxaCbXkGna1ox1na7XXX73PCYLK

## License

Copyright (C) 2026 Schmidt

This program is free software: you can redistribute it and/or modify it under the terms of the GNU General
Public License as published by the Free Software Foundation, either version 3 of the License, or (at your
option) any later version. See [LICENSE](LICENSE).
