# Release process

Every push to `main` builds and tests both apps, including on Android emulators. If everything
passes, a GitHub Release is created with the files. Pull requests are only built and tested. Nothing
is published to Google Play or the App Store.

## Versions

`VERSION` holds the current `MAJOR.MINOR.PATCH`. If it is already released, CI uses the next free
patch number, so a version is never reused. For a new feature or a breaking change, edit `VERSION`.
Android's `versionCode` is derived from it: `1.2.3` becomes `1002003`.

## Files

| File | Without signing secrets | With them |
|---|---|---|
| APK | `-test-key`: installable, for testing | Installable |
| AAB | `-test-key`: Google Play rejects it | Ready to upload to Google Play |
| Unsigned IPA | `-ios-unsigned`: must be signed before it installs | Same |
| Signed IPA | Not built | Signed for the chosen channel |

The test key differs in every build. Installing another build means uninstalling first, which
**deletes the app's data**. Set up a real key before relying on the app.

The unsigned IPA is for real devices, not the Simulator. Sign it with your own Apple account, for
example with a sideloading tool. It carries no entitlements, so Screen Time reports work only if it is
signed with [Family Controls](ios-compatibility.md#entitlement). The rest of the app does not need it.

## Secrets

Add these in the repository under Settings → Secrets and variables → Actions. Never commit them.

### Android

| Secret | Value |
|---|---|
| `ANDROID_KEYSTORE_BASE64` | The keystore file, Base64-encoded |
| `ANDROID_KEYSTORE_PASSWORD` | Its password |
| `ANDROID_KEY_ALIAS` | `release` in the command below |
| `ANDROID_KEY_PASSWORD` | The key's password; usually the same |

```bash
keytool -genkeypair -keystore release.jks -alias release -keyalg RSA -keysize 4096 -validity 10000
```

Keep a safe copy of the keystore. If it is lost, existing installations cannot be updated.

### iOS

Needs a paid Apple Developer account, both bundle identifiers registered with Family Controls, and a
distribution profile for each.

| Secret | Value |
|---|---|
| `IOS_CERTIFICATE_BASE64` | Apple Distribution certificate with its key (`.p12`), Base64-encoded |
| `IOS_CERTIFICATE_PASSWORD` | Its password |
| `IOS_APP_PROFILE_BASE64` | Profile for `com.mazmk.sleepstory` |
| `IOS_REPORT_PROFILE_BASE64` | Profile for `com.mazmk.sleepstory.ActivityReport` |
| `IOS_TEAM_ID` | Ten-character team identifier |

The signed IPA is exported for App Store Connect. To install directly on registered devices instead, use ad
hoc profiles and set the Actions *variable* `IOS_EXPORT_METHOD` to `release-testing`.

The signing steps have not been run yet, as no credentials exist.

## If iOS waits for a long time

GitHub sometimes has no free macOS machine and gives up after 15 minutes. Choose "Re-run failed
jobs".
