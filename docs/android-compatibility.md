# Android compatibility

Supported: **Android 6 (API 23) to Android 17 (API 37)**. Usage events exist since Android 5, but the
AndroidX libraries require Android 6.

| Feature | 6–8.1 (23–27) | 9 (28) | 10+ (29+) |
|---|---|---|---|
| App sessions | Yes | Yes | Yes |
| Sleep estimate | Yes, from app use | Yes | Yes |
| Screen on/off, screen time | Not available | Yes | Yes |
| Unlocks | Not available | Yes | Yes |
| Restarts | Startup only | Startup only | Yes |
| Colours from the wallpaper | No | No | Android 12+ |

Where a signal does not exist, the app says so rather than showing zero, and the estimate loses the
points that signal would have given.

## Limits

- **Usage access** is granted in system settings. Without it the app opens, but has nothing to show.
- **History starts small.** Android keeps detailed events for only a few days.
- **Manufacturers** may delay background work or omit events. Syncs re-read recent events, and a
  longer pause is recorded as unknown time.
- **Locked after a restart** (Android 11+), usage events are unreadable. The app waits instead of
  recording inactivity.
- **Charging** is only checked when a sync runs, so it is a minor hint.
- **Work profiles and other users** are not visible.

## Library versions

The newest Compose, Core, Navigation and WorkManager releases need Android 7. The app stays on the
last versions that support Android 6. When one of them needs a fix that only newer versions have,
raise `minSdk` to 24.

## Tested

| | How |
|---|---|
| API 24, 28, 36 | Database and collection, simulated by Robolectric |
| API 23, 28, 36 | Real system events on emulators in CI |
| Physical devices | **Not yet.** Test Samsung and Xiaomi first; they restrict background work most. |
