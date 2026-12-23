# Sleep Story

Native Android and iOS apps that show how you use your phone and estimate when you slept, without a
sleep timer. Everything stays on the device: no account, no server, no analytics, and no networking
code.

The sleep times are estimates based on phone activity, not medical measurements.

## What each platform can do

| | Android 6+ | iOS 15 | iOS 16+ |
|---|---|---|---|
| Sleep estimate | From phone use | From movement history | From movement history |
| Highest confidence | High | Medium | Medium |
| App usage | Every session | Not available | Daily totals, shown by Apple's Screen Time |
| Screen on/off times | Android 9+ | Not available | Not available |

Apple does not let apps read session times or screen events. [iOS compatibility](docs/ios-compatibility.md)
and [Android compatibility](docs/android-compatibility.md) have the details.

## Download

The [latest release](../../releases/latest) has an APK for Android and an unsigned IPA for iPhone and
iPad. Its notes say what each file is for. The IPA must be signed with your own Apple account before it
installs; see [the release process](docs/release-process.md#files).

## Development

**Android** needs JDK 17 or newer and the Android SDK (platform 37):

```bash
cd android && ./gradlew test :app:lintRelease :app:assembleDebug
```

Tests on a connected device or emulator. They **delete the data** of the debug app they install:

```bash
cd android && ./gradlew :app:connectedDebugAndroidTest
```

**iOS** needs a Mac with Xcode 26. Open `ios/SleepStory.xcodeproj`, or test only the engine:

```bash
swift test --package-path ios/Core
```

The simulator has no motion data and little Screen Time data, so judge estimates on a real iPhone.

## Documentation

- [Architecture](docs/architecture.md)
- [Sleep estimation](docs/sleep-estimation.md)
- [Privacy](docs/privacy.md)
- [Android compatibility](docs/android-compatibility.md)
- [iOS compatibility](docs/ios-compatibility.md)
- [Release process](docs/release-process.md)
