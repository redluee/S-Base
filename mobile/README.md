# S-Base for Android

The whole of S-Base as a native app (Kotlin, Jetpack Compose). It talks to the same API as the web app, keeps what
you use on the phone, and works without a connection: changes are stored and sent as soon as the server answers.
How it is put together, and how to add to it: `AGENTS.md`.

The photo backup stays in the separate Momenten app (`../android`); the two can be installed side by side.

## Build

Needs JDK 17+ and the Android SDK (platform 36, build-tools 36.0.0), with `ANDROID_HOME` set.

```sh
cd mobile
./gradlew :app:assembleRelease      # app/build/outputs/apk/release/app-release.apk
./gradlew testDebugUnitTest         # unit tests of every module
./gradlew :feature:todo:testDebugUnitTest -Proborazzi.test.record=true   # also writes build/screenshots
./gradlew :feature:todo:testDebugUnitTest -Proborazzi.test.record=true -Plook=light -Paccent=#ff6b5e   # the same in another look
```

Tests named `Live…` talk to a real backend and are skipped without `SBASE_TEST_URL`. They write data: point it at a
throwaway backend with seed users, never at your own.

The Dutch texts of the web app are copied into the app. Run `bun run scripts/mobile-lang.ts` from the repo root after
changing a lang file.

## Sign

Put `keystore.properties` in `mobile/` (gitignored), or point `SBASE_KEYSTORE_PROPERTIES` to one elsewhere.
`storeFile` is relative to the properties file. Without it the debug key is used.

```properties
storeFile=sbase-release.jks
storePassword=...
keyAlias=sbase
keyPassword=...
```

Keep the keystore and its password safe: Android only accepts an update signed with the same key.

## Install and log in

Copy the APK to the phone and open it in Files, or use `adb install -r app-release.apk`.

1. Type the address of S-Base. `http://` only works for local network and Tailscale addresses.
2. Behind Cloudflare Access, the login page of Cloudflare opens in the app. When the email address belongs to an
   S-Base user, that is all; otherwise log in with your S-Base name and password.
3. Optional: fill in a service token under "Servicetoken". The Cloudflare login expires after the session duration of
   the Access application; with a token the app keeps syncing after that. Create one in Cloudflare Zero Trust under
   Access controls > Service credentials, and add a policy with the action **Service Auth** that includes it to the application.
   A token is as good as the login page for reaching the server, so give it an expiry date. It does not log in to
   S-Base itself.

Without a token the app says when a login is needed. Changes made in the meantime stay on the phone.

## Update

Raise `versionCode` and `versionName` in `app/build.gradle.kts`, build with the same key and install over the old app.
Stored data and waiting changes stay.
