# Momenten for Android

Backs up photos and videos to your own S-Base server, and uploads files you pick or share. It never deletes or
changes anything on the phone. Protocol: `docs/photos-spec.md` (Upload, Devices).

## Build

Needs JDK 17+ and the Android SDK (platform 36, build-tools 36.0.0), with `ANDROID_HOME` set.

```sh
cd android
./gradlew assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest    # unit tests
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # also writes app/build/screenshots
./gradlew lintDebug
```

Target SDK is 36 (Android 16). Newer SDKs and Compose libraries need Android Gradle Plugin 9 and Gradle 9.

## Sign

Put `keystore.properties` in `android/` (gitignored), or point `MOMENTEN_KEYSTORE_PROPERTIES` to one elsewhere.
`storeFile` is relative to the properties file.

```properties
storeFile=momenten.jks
storePassword=...
keyAlias=momenten
keyPassword=...
```

The variables `MOMENTEN_KEYSTORE` (with a path relative to the properties file's folder),
`MOMENTEN_KEYSTORE_PASSWORD`, `MOMENTEN_KEY_ALIAS` and `MOMENTEN_KEY_PASSWORD` override it. Without any of these
the debug key is used.

Keep the keystore and its password safe: Android only accepts an update signed with the same key.

## Install

- With a cable: enable USB debugging, then `adb install -r Momenten-1.0.0.apk`.
- From a file: copy the APK to the phone, open it in Files, and allow that app to install unknown apps.

Then allow access to all photos and videos, and pair: in Momenten on the web choose to pair a phone and scan the
QR code (or type the address and code). `http://` only works for local network and Tailscale addresses. Behind
Cloudflare Access, fill in a service token under "Geavanceerd" (the Access application needs a Service Auth rule).

## Update

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, build with the same key and install over the old
app (`adb install -r`, or open the new APK). Settings and the upload history stay.
