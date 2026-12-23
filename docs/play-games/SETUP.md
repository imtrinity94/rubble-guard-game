# Google Play Games setup

The app already sends achievements and scores. Google only accepts them once the game exists in your Play Console, so these steps need your account. Until then, trophies are kept in the app.

## 1. Create the game
1. In [Play Console](https://play.google.com/console), create the app **Rubble Guard** (type Game, free). Its package name is `com.imtrinity94.rubbleguard`.
2. Open **Grow users › Play Games Services › Setup and management › Configuration** and create a new Play Games Services project. Follow its prompts for the Google Cloud project and consent screen.
3. Add an **Android credential** for each key that signs the app:
   - APK from GitHub: SHA-1 `DF:22:7D:03:6F:9B:E6:91:79:66:D1:0E:0A:6F:3C:DF:56:BF:5D:C7`
   - App from Google Play: the SHA-1 shown under **App signing** in Play Console

## 2. Add the achievements
Under **Play Games Services › Achievements**, choose **Import achievements** and upload `achievements.zip` from this folder. It holds all 24 names, descriptions, points and icons (1,110 of the 2,000 points allowed).

## 3. Add the leaderboards
Create four, all "larger is better", with exactly these names:
- Maps
- Last stand
- God mode
- Angel mode

## 4. Connect the app
1. On the Achievements page choose **Get resources** and copy the Android XML.
2. Paste it over everything in `game/android/src/main/res/values/games-ids.xml`. The app finds each ID by its name, for example `achievement_first_blood` and `leaderboard_last_stand`.
3. Raise `versionCode` and `versionName`, then push to `main`.

## 5. Test, then publish
Add your Google account under **Play Games Services › Testers**, install the new build and open **Service record** in the game. When it works, publish the Play Games Services project.

Trophies earned before signing in are sent the first time you sign in. Games where a cheat was used never count.
