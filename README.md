# Rubble Guard

A free top-down tank game for phones and computers. Defend your base, collect powers, and survive the Fortress.

![Rubble Guard](docs/social-preview.png)

**[Download the Android app](https://github.com/imtrinity94/rubble-guard-game/releases)** or [play in your browser](https://rubble-guard.vercel.app). Free, no ads, no purchases.

<p>
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="23%" alt="A daytime battle on map 1">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="23%" alt="Extreme mode with the four-gun tank">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4.png" width="23%" alt="A night map">
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6.png" width="23%" alt="The garage">
</p>

## Play modes

- **Maps:** 16 maps in two acts with a story, "The Last Relay" and "The Counterattack", including dramatic set pieces. See SECRETS.md for spoilers.
- **Last stand:** level 4 gun and stone walls against endless waves.
- **God mode:** a monster tank with three guns, against an enemy monster at the end of every wave.
- **Extreme mode:** a tank with four guns and a platinum base, against artillery, minelayers, bomb trucks and the Fortress.

## Also in the game

- Missions and stars on every map, a daily challenge, and a garage for paint colours and upgrades.
- Ice, mud, bridges, ghost tanks, prisoner rescues, rain, sandstorms and night maps.
- Continue a battle after closing the game, and a service record with 24 trophies and your recent games.
- Angel mode, with a friendly monster tank on your side.

## Controls

- **Phone:** direction pad and fire button. Their sides can be swapped in the menu.
- **Computer:** arrow keys or WASD, Space to fire, P to pause.
- **Game controller:** Bluetooth or USB, in Chrome or the Android app. Stick or D-pad to drive, A to fire, Start to pause.

## Android app

Download the APK from [Releases](https://github.com/imtrinity94/rubble-guard-game/releases). It needs Android 8 or later and works on phones, tablets and foldables.

The Android game in `game/` is its own native game (Kotlin and libGDX), separate from the website’s `index.html`. `game/core` holds the game, `game/android` the app, `game/desktop` a test runner, and `art/` the scripts that make the pictures and sounds. GitHub builds it on every push and tries it on a foldable emulator. To release a new version, raise `versionCode` and `versionName` in `game/android/build.gradle.kts` and add the version to the changelog.

Google Play Games achievements and leaderboards: see [docs/play-games/SETUP.md](docs/play-games/SETUP.md).

## Run it

The website game is one file, plus its fonts, with no build step. Open `index.html` in a browser.

All art, maps and music are original. The Saira fonts are used under the Open Font License (see `fonts/`), and the Android game is built with libGDX (Apache 2.0). See [CHANGELOG.md](CHANGELOG.md) for versions.
