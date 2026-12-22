# Privacy

| Data | Platform | Why | Kept for |
|---|---|---|---|
| App opened and left, screen, lock and restart events | Android | Usage, timeline, sleep | 90 days |
| Clock changes, and whether the phone was charging at a sync | Android | Judging an estimate | 90 days |
| Movement history (still, walking and so on) | iOS | Sleep | Read from iOS when needed |
| Nightly estimates and corrections | Both | History and averages | Until deleted |
| Screen Time totals | iOS 16+ | Usage | Never stored; iOS draws them |

The apps never read messages, content, websites or location.

## How it stays on the device

- **Android:** the app does not hold the internet permission, so the system blocks any connection. CI
  inspects every finished APK and fails if its permissions change. Cloud backup and device transfer
  are off.
- **iOS:** there is no such permission to leave out. CI rejects networking code and third-party
  packages instead. The database is excluded from backups and encrypted while the phone is locked.

Data leaves the app only through **Export**, to a place the user picks. Exports are not encrypted.

**Delete everything** removes all stored data. Android and iOS keep their own short history, which
the app cannot erase.

Uninstalling also deletes the data. As there is no backup, export first if you want to keep it.
