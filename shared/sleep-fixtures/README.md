# Sleep fixtures

`nights.json` holds realistic activity timelines with the result each one should give. The Kotlin
and Swift engines both run every case, which is what keeps the two implementations identical.

- Times are local to `zone`. A `null` end of `coverage` means "until `now`".
- `usage` is `[start, end, "strong" | "weak"]`, `history` is `[bedtime, wake time]`.
- `expect.has` lists factors that must be among the reasons; `expect.score` pins the exact score.

To change the algorithm: change `docs/sleep-estimation.md` and both engines, then add a case here.
