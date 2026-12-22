# Sleep estimation

The engine is deterministic: the same activity always gives the same result, with its reasons. The
Kotlin and Swift versions are tested against the same cases in `shared/sleep-fixtures`.

## Method

1. **Window.** A night runs from 18:00 to 18:00. A quiet period belongs to the night that contains its
   midpoint, so shift workers are covered.
2. **Quiet periods.** These are the gaps between uses. A gap touching unrecorded time has an unknown
   edge.
3. **Interruptions.** Checking the time or a short use at night does not end sleep, if enough quiet
   surrounds it. Limits: 2 minutes for a glance, 10 for real use.
   Real use joins an earlier quiet period only if that brings bedtime closer to the usual one, or to
   23:00 until a schedule is known. Otherwise a quiet evening would count as sleep.
4. **Candidates.** Quiet periods of 3 to 16 hours. Anything longer means the phone was not in use,
   not that someone slept.
5. **Ranking.** By plausible length and by closeness to the usual schedule, or to typical night hours
   until three nights are known.
6. **Score.** See below.

No estimate is given if there was no recording, too little quiet, 16 hours or more of it, an unknown
edge, or weak evidence. A quiet period at an unusual hour also needs the preceding night to have been
recorded; otherwise a first quiet morning would look like sleep.

## Confidence

| Reason | Points |
|---|---|
| Length of the quiet period | up to +25 |
| Complete records before and after (barely complete) | +20 (+10) |
| Exact screen on and off times | +10 |
| Clear use after waking (weak use) | +15 (+7) |
| Use shortly before bed | +10 |
| Matches the usual schedule (typical night hours) | up to +15 (+8) |
| Charging | +5 |
| Unusual time | −10, or −25 if the schedule is known or the period is under 5 hours |
| Each interruption (glance) | −6 (−2), at most −24 |
| Clock changed | −15 |
| Phone was off | −10 |
| Another period is about as likely | −12 |

High is 75 or more, medium 50, low 30. Below 30 there is no estimate. Scores from movement data are
capped at 70, because a still phone says less than an unused one. The weights are reasoned choices,
not the result of a clinical study.

## Learning

The usual schedule is the most central of the last 28 nights, so a few odd nights do not shift it.
Corrections count double. Low-confidence nights do not count, and are left out of averages.

## Known errors

- Reading a book in bed looks like sleep; so does an evening without the phone.
- In the first nights, an early sleeper who uses the phone during the night may get too late a bedtime.
- Waking without touching the phone makes the estimate too long.
- Someone else using the phone, or a second device, is invisible.
