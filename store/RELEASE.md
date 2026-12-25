# Releasing TradeHours on Google Play

Everything in the code is ready. These are the steps only you can do.

## 0. Price and countries
Decided: **free, Canada and United States only**. A free app can never be changed to paid later.

Why: Google Play shows the full address of developers who make money on the store or declare themselves a trader. Google says developers who don't distribute in the EEA or UK can declare non-trader.

## 1. Accounts (one time)
1. Create a Google Play Developer account at play.google.com/console (one-time fee, about $25, needs ID verification).

## 2. Testing rule for new accounts
New personal developer accounts must run a **closed test with at least 12 testers for 14 days in a row** before they can apply for production access. Start this early: invite 12+ friends/coworkers by email in the Console and have them install. Check the Console for the current requirement, since Google changes it.

## 3. Create your signing key (one time - guard it!)
1. Android Studio: **Build > Generate Signed App Bundle / APK > Android App Bundle > Create new...**
2. Save the `.jks` file **outside** the project folder, pick strong passwords, and **back it up** (cloud + USB) along with the passwords. If you lose it you cannot update the app the normal way.
3. Create `keystore.properties` in the project root (it is git-ignored):
   ```
   storeFile=C:/path/to/your-key.jks
   storePassword=...
   keyAlias=...
   keyPassword=...
   ```
Never commit or share these. Google Play App Signing (on by default) then holds the final signing key.

## 4. Build the release
```
./gradlew bundleRelease
```
Upload `app/build/outputs/bundle/release/app-release.aab`. Each upload needs a higher `versionCode` in `app/build.gradle.kts`.

Test the release build first: in Android Studio pick the **release** build variant and run it on the emulator. Enter hours, copy, restart the app, and check that the data is still there (release builds are shrunk with R8).

## 5. Play Console listing
- Create app > Free. Countries: Canada and United States only
- Text: copy from `listing.md`
- Icon: `icon-512.png`; feature graphic: `feature-graphic-1024x500.png`
- Screenshots: take from the emulator
- **Privacy policy URL:** required. Fill in the blanks in `privacy-policy.md` and host it somewhere public (for example GitHub Pages on the repo), then paste the link.
- **Data safety form:** no data collected, no data shared. (The app declares the notifications and run-at-startup permissions for reminders; neither collects data.)
- **Content rating** questionnaire: no violence, etc. Everyone.
- **Target audience:** 18+ (not for children).
- **Ads:** no.

## Updates must never lose hours
Android updates an app in place, keeping its data, only when the app ID and the signing key both match. So:
- **App ID** stays `com.slingblade.tradehours`, forever.
- **One key everywhere.** The copy on your phone is a release build signed with your own key. When creating the app in Play Console, before the first release goes out, choose **Change the app signing key** and provide that same key instead of letting Google make one (Protected with Play > Play Store distribution > Play app signing). Then the Play version updates your phone's copy in place. Skip this and the Play version can't install over it.
- **Back up the key file and its password.** Losing them means a new app and another export/import.
- **Debug builds are a separate app** (TradeHours Dev), so Run in Android Studio never touches real hours. To update the real app from Android Studio, pick the `release` build variant.
- **Database changes** need a Room `Migration`. Never add `fallbackToDestructiveMigration`: it wipes hours.

## 6. Before each update
Bump `versionCode` (+1) and `versionName`, run `./gradlew testDebugUnitTest bundleRelease`, upload.
