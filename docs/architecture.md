# Architecture

Two independent native apps share concepts, wording and test data, but no code.

```
android/  core/engine   Pure Kotlin: sessions, timeline, sleep estimate, statistics, insights
          core/data     Usage events, Room database, background sync, export
          core/ui       Material 3 theme, night sky, charts and shared components
          features      The five sections and settings
          app           Navigation and packaging
ios/      Core          Swift package: sleep estimate, statistics, movement analysis
          Data          Movement history, Core Data store, export
          Features      The five sections and settings
          ActivityReport  Extension that draws Apple's Screen Time data
shared/   sleep-fixtures  Timelines that both engines must score identically
```

## Data flow

**Android:** system usage events → `ActivityRepository.sync()` → Room → engine → screens. A sync runs
when the app is open and every six hours in the background. Android keeps events for a few days, so a
delayed background run loses nothing.

**iOS:** movement history → `NightBuilder` → engine → Core Data → screens. iOS keeps seven days of
movement, so the app reads it when opened and does no background work. Screen Time data is separate:
iOS draws it inside a sandboxed extension, and the app never sees the numbers.

## Data model

- **Event**: something the system reported, with its time.
- **Coverage**: a period in which events were being collected. Outside it, silence means "unknown", not
  "inactive".
- **Session**: derived from events. An app that leaves the foreground is never described as closed.
- **Night**: the estimate, its reasons and score, or why there is none. Named after the day of waking.
- **Correction**: times entered by the user. It always wins, and is kept apart from the estimate.

## Decisions

| Decision | Reason |
|---|---|
| Two engines instead of shared code | Fully native apps. The shared test cases prevent them drifting apart. |
| Compose on Android | It supports the same oldest version as the rest of AndroidX, so Views would not widen support. |
| Own colours on Android, not the wallpaper's | Sleep, waking and phone use each have one colour on every screen and chart. |
| Core Data instead of SwiftData | SwiftData needs iOS 17. |
| Movement history for sleep on iOS | It is the only suitable signal that an app may read and store. |
| No Accessibility Service | It exists for assistive tools, not monitoring. |
| No third-party runtime libraries | Android uses AndroidX and Kotlin libraries only; iOS uses only Apple frameworks. |
| No database encryption of our own | Both systems encrypt app storage and isolate it from other apps. |

## Third-party assets

The Android app bundles the [Figtree](https://github.com/erikdkennedy/figtree) typeface
([SIL Open Font License 1.1](https://openfontlicense.org)) and icons from
[Material Symbols](https://github.com/google/material-design-icons) (Apache License 2.0).
