# Releasing FieldMate

## Every change
1. Make the change on a branch and open a pull request. GitHub Actions builds a test APK for every push.
2. Add a line to `CHANGELOG.md` under a new version heading.
3. Bump `appVersionCode` (+1) and `appVersionName` in `app/build.gradle.kts`.

## One-time setup for Play Store releases
1. **Create an upload key** on a computer with Java installed:
   ```
   keytool -genkeypair -v -keystore fieldmate-upload.jks -alias upload -keyalg RSA -keysize 2048 -validity 10000
   ```
   Keep this file and its passwords safe (for example in a password manager). Never commit it.
2. **Add four repository secrets** (GitHub → Settings → Secrets and variables → Actions):
   - `RELEASE_KEYSTORE_BASE64`: the keystore file as base64 (`base64 -w0 fieldmate-upload.jks` on Linux, `certutil -encode` on Windows, then remove the header lines)
   - `RELEASE_KEYSTORE_PASSWORD`
   - `RELEASE_KEY_ALIAS` (for example `upload`)
   - `RELEASE_KEY_PASSWORD`
3. **Google Maps key**: in Google Cloud, add the SHA-1 of the upload key, and later the SHA-1 of the Play app signing key (Play Console → Setup → App integrity), with package `com.himoralabs.fieldmate`.

## Making a release
1. Run the **Build APK** workflow manually, or push a tag like `v0.6.0`. When the release secrets exist it also builds a signed `app-release.aab` and a signed APK, attached to the workflow run. For a version tag they are also attached to the GitHub release of that tag as `FieldMate-<version>.aab` and `FieldMate-<version>.apk`.
2. In Play Console, create the app, complete the store listing (suggested title "FieldMate: Area Measure & KML", short description "Your field companion: measure land, mark corners and manage KML files."), content rating, data safety form (location is used on device only, no data collected by the developer) and the privacy policy link (`PRIVACY.md` on GitHub).
3. Upload the `.aab` to the **Internal testing** track first, then Closed testing, then Production. New personal developer accounts must run a closed test with at least 12 testers for 14 days before production.

## Tester builds (test ads only)
Builds for the internal or closed testing track should show only Google's test ads, so testers never see or tap FieldMate's real ads (AdMob can count those as invalid traffic).

- **On a computer:** `./gradlew bundleRelease -PtesterBuild=true`, or put `TESTER_BUILD=true` in `local.properties` while you build it (remove it again afterwards). The bundle is `app/build/outputs/bundle/release/app-release.aab`, and Gradle prints a `TESTER BUILD` warning.
- **On GitHub Actions:** run the **Build APK** workflow manually and tick **Tester build**. The bundle is attached to the run as `FieldMate-tester-testads-aab`.
- Its version name ends in `-testads` (for example `0.8.1-testads`), so you can tell it apart in Play Console.
- **Never promote a tester build to production.** For production, build again without the flag (plain `./gradlew bundleRelease`, or a version tag) with a higher `appVersionCode`. That build uses FieldMate's real AdMob IDs.
- Debug builds always use test ads, with or without the flag.

## Platform requirements
- New apps and updates must target the Android API level Google Play requires (API 36 from 31 August 2026). `compileSdk`/`targetSdk` are 36.
- New personal developer accounts need a closed test with at least 12 testers opted in for 14 days in a row before production.

## Ads (later)
AdMob is not added yet. When it is: add the AdMob app ID to the manifest from a secret (like the Maps key), use test ad units in debug builds, show the Google consent form (UMP) for users in the EEA/UK, update `PRIVACY.md`, and update the Play data safety form.
