# iOS compatibility

Supported: **iOS 15 and newer**. Usage reports need iOS 16.

| Feature | iOS 15 | iOS 16+ |
|---|---|---|
| Sleep estimate from movement | Yes | Yes |
| Screen time, app totals, pickups | Not available | Yes, drawn by Apple's extension |
| Start and end of each app session | Not available | Not available |
| Screen on/off and unlock times | Not available | Not available |
| Use shortly before bed as a sleep signal | Not available | Not available |

## What Apple does not allow

- Screen Time data is readable only inside a **report extension**. It may draw the data, but cannot
  pass it to the app, store it or send it. The app therefore cannot use it for sleep or export it.
- There is no interface for screen or unlock events.
- From iOS 26.4 apps can request the data itself, but only for customers in the EU and with a further
  entitlement. This is not used, though it could improve estimates there.

## Sleep from movement

An iPhone records whether it is still or moving and keeps seven days of it. A long still period is a
weaker sign than an unused phone, so confidence never exceeds medium. **Open the app at least once a
week**, or nights are lost. iPads and the simulator have no such history.

## Entitlement

Usage reports need **Family Controls**. It works in development builds, but Apple must approve it for
distribution, separately for `com.offlinewellbeing.app` and `com.offlinewellbeing.app.ActivityReport`.
Without it the rest of the app still works.

## Tested

CI runs the engine and storage tests and compiles the app. **Movement and Screen Time have not been
tested on a physical iPhone.**
