# Workout day ratings

Each app or Coach workout create or edit saves one assessment for the owner's recorded date. Its two integer scores range from 1 to 10. The assessment includes every recorded session on that date. A session edit, move or deletion can change which later recording fulfills the same planned occurrence. Recalculate affected dates within the planning week. Deleting the final recording on a date removes its assessment. Replaying a successful creation with the same recording key preserves the original result. The upgrade recalculates alignment for existing automatic ratings. A manually entered rating and an unrated day keep their history until that day’s workout is edited. Training demand and the owner’s saved coaching goal are preserved. Saved weekly reports and reflections retain their original evidence.

## Goal alignment

Use the owner’s planning week in Europe/Madrid, including short transition weeks. Resolve each scheduled date from its historical plan. A session may fulfill one outstanding occurrence anywhere in the same week, including on a planned rest day. An upcoming target must already have been present when the workout started. For an untimed recording, use the start of the recording date. An unrelated plan edit preserves the time at which an unchanged target first became available. Early and late sessions earn the same alignment credit as an otherwise identical session on its scheduled date.

Match saved target snapshots first. For manual recordings, rank exact exercise and sauna matches above targets covered with extra exercises, then identifiable partial rosters. An extra exercise is compatible with a partial match when the recorded work identifies a unique target. Conflicting equally supported targets leave the match uncertain. For identical available targets, prefer the recorded date, then the nearest earlier date, then the nearest later date and original position. A recording can fulfill one occurrence. A partially completed match earns its measured credit once. An attempt with no measured completion leaves the occurrence outstanding.

Match exercises by saved catalog identity, exercise type and tracking mode. Recording-only targets use saved name, type and tracking mode. Compare each set and sauna round in order with its target. For positive repetitions, seconds, breaths, kilograms, speed, cadence, distance, incline or resistance, take the lowest actual-to-target ratio, capped at 100%. Missing or skipped sets give zero credit. Compare actual sauna minutes to planned minutes in each round. Each set and round has equal weight.

A matched session scores 1 + 9 × mean completion. A match with no quantitative targets scores a neutral 5. Average matched recordings on the actual date and round halves up. Unrelated extras cannot lower or raise another match’s alignment. Without a confident match, alignment is neutral except for the established rest-day rule: no completed training load can align at 10, while unplanned training scores 3. If the dated plan is unavailable, saved targets on the recording may support an assessment without consuming a weekly occurrence.

The closed weekly reflection compares original dates and recorded dates using the frozen schedule. It distinguishes moved sessions, partial completion and remaining unrecorded occurrences. Ambiguous or missing historical plan dates leave gaps. Training demand continues to reflect actual work on the recorded date.

For example, two 8-rep targets at 20 kg with one completed exactly and one explicitly skipped score 5.5 before rounding and 6 for a single-session day. A second fully completed planned session raises the day average to 7.75 and its score to 8. Extra sets do not increase either session’s score beyond its targets.

The goal snapshot keeps the saved coaching goal when its start date and last update apply by the end of the workout date. Otherwise it describes the target source. Free-text goals and health advice do not change the calculation.

## Estimated training demand

Count only completed TRAINING segments. Every rep-based or timed strength set contributes one unit. Cardio contributes one unit per 300 recorded interval seconds, including fractional units. Warm-ups, stretching, sauna, skipped sets, breaks and total elapsed or phase times contribute zero. Zero units score 1. Otherwise the base score is 2 + floor(units / 3), capped at 9.

Within the previous 90 calendar days, select the three most recent owned workout dates containing a completed matching exercise ID on the same loading basis. Unweighted and positively weighted sets have separate comparisons. Sum each exercise’s repetitions or seconds across all sessions for each date. Multiply each weighted set’s quantity by its recorded kilograms before summing. Compute current/prior ratios for the shared exercise and loading pairs. Average the ratios equally within each day, then average the comparable days equally. At or below 75% subtract one point from the base. At or above 125% add one. Other ratios, missing measurements on a comparable basis and absent history produce no adjustment. Compare the exact average before rounding for display. When rounding would print a threshold crossed by a small amount, the explanation says “just under” or “just over.” Clamp the final score to 1–10.

For example, six strength sets give a base of 4. If the recorded comparable volume is 125% of the earlier baseline, the result is 5. Twelve minutes of sauna alone always give demand 1 regardless of elapsed session time.

WorkoutRatingRules supplies the live Coach rules. WorkoutAssessmentService applies them inside the workout mutation transaction. The existing Coach assessment context and diary return the same saved scores and explanation.
