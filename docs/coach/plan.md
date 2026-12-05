# Weight Control Coach Architecture Plan

For week-based calculations, use the inclusive dated planning periods returned in PROFILE/NUTRITION and weekly context. Saturday–Friday is the default. A weekday change can shorten a transition period. In saved reports use the captured period, comparison dates and follow-up dates. Historical Friday-named API fields remain compatible aliases for a report’s closing date.


## Purpose

Evolve the private Weight Control Reflection GPT into a conversational health and fitness coach that can answer flexible questions using relevant application data.

The coach must support conversations like the reviewed chest-and-belly example without requiring the user to copy workout summaries, nutrition history, health constraints, reflections, or stored progress photos into ChatGPT.

The coach remains informational and must not diagnose conditions, replace clinicians, or override clinician-prescribed exercises.

## Private Chat plugin

The owner-only ChatGPT Sites Worker maps the GPT's 30 operations to MCP tools and calls the existing Weight Control API using its single-owner credential. Ordinary Chat uses a packaged coaching skill. Include writes and readback, calculation, images and dated reflection behavior in cutover acceptance. Keep synthetic writes isolated from the owner's health records. The [plugin guide](../../plugin/README.md) describes publishing and verification.

## Product decisions

- Offer Weight Control Coach privately to the owner. Migrate ordinary Chat to the Sites plugin after acceptance and keep the existing private GPT available during cutover.
- Keep reflections as a specialized workflow and a readable catalog domain.
- Use an adaptive opening: a generic starter produces “What would you like to work on today?”, while a specific request is handled immediately.
- Retrieve relevant read-only data automatically without asking for permission on every call.
- Require explicit user confirmation before writes except the preauthorized Coach warning lifecycle.
- Include data recorded today in general coaching, even when the dashboard day is incomplete.
- Restrict reflection creation to completed dashboard dates.
- Rate a reflection from 1 to 10 only when an active coaching plan applies, using concise evidence-based rationale; unrated reflections remain valid when no plan exists.
- Keep the current single-user bearer token and defer OAuth and Marketplace publication.
- Let the coach assess a stored workout against the active coaching plan, estimate its training demand, and save concise feedback only after confirmation.
- Let the coach retrieve selected stored progress photos automatically when visual comparison is necessary.
- Let users attach meal images directly in ChatGPT; Weight Control stores only the confirmed nutritional estimate.
- Let the coach answer personal-record questions from enabled current records and source-derived progression without treating extrema as health judgments; routine current records are exact, while routine progression contains only configured streak milestones.
- Blood pressure and lipid records are enabled by default and flow through existing RECORDS context; user overrides, privacy boundaries, Actions, GPT instructions, and reflection contracts remain unchanged, with no private GPT publication required.
- Do not add waist, chest, arm, or other body-measurement tracking in this roadmap.
- Link closing-day and two-day follow-up weigh-ins to their completed planning week so reflections can interpret a new comparable weight change against recorded evidence without claiming causation.

## Independent weekly summaries and reflections

Daily reflections remain date-based, including Fridays; their existing records and selected-date cutoffs are unchanged. A separate Weekly summaries archive stores immutable planning-week evidence snapshots and a distinct optional weekly reflection. The three reflection Actions accept `target=DAILY|WEEKLY`; an omitted target keeps the existing daily contract. Weekly dates identify the saved summary's closing date, and weekly context/save require an owned saved summary. Exact confirmation replaces only that summary's weekly reflection. The copied prompt carries the saved period and its dated three-day outcome window, requires full average dates/counts and dated outcome readings, and requests concise required sections before exact confirmation.

Weekly snapshots include metrics recorded during the saved planning period and week/52-week comparisons, per-routine distinct local check-in days, personal records, available historical goal evidence, and independent weight/BP outcomes from the closing day and the next two days. For each outcome type, choose the earliest day with evidence in that window and use its latest local reading. Keep body-composition values with the selected weight record, disclose missing outcomes, and discuss association without causation. Never infer historical goals from today's plan or use weekend outcomes in daily reflections.

The owner-configured weekly Europe/Madrid email (Monday 08:00 by default) reads the saved snapshot and its separate weekly reflection when available; each daily reflection stays attached to its own date. Authenticated archive/detail/preview/create endpoints remain available to every owner, while manual email send and recipient details remain limited to the configured owner. Preview, creation, the weekly Coach overview and manual email send select the latest completed planning period, available at midnight in Madrid after its closing date. Saving fixes the snapshot using evidence recorded at that time; later measurements do not change it or later emails. Repeated creation opens its existing immutable snapshot. Historical backfill remains restricted to periods whose three-day outcome window has closed. The owner-only Settings schedule changes future deliveries without changing report windows, Coach Actions, privacy, or saved evidence. Automatic delivery polls the exact configured minute and stores a per-summary marker under the user-row lock; explicit manual sends remain resends. Summary creation is idempotent under the user-row lock; a one-time opt-in dry-run/apply backfill processes eligible weeks one transaction at a time with scheduling and historical mail disabled.

The email uses its own compact presentation: daily routine completion and attention items, six overview cards, independent workout-category comparisons, seven nutrient averages and the saved reflection title/summary. Weekly routines remain separate from daily completion. Full recommendations, records and measurement detail remain in the app. Version 9 snapshots add optional `emailGoals` with capture time, the calorie ceiling, body-fat limit and versioned fixed sleep/mood/BP rules. Email statuses compare raw saved evidence; later profile changes cannot recolor an old report. Legacy absent goals/rules remain unavailable, and newly captured goals are not asserted to have applied historically. Nutrition comparisons retain each period's captured target and coverage; total omega-3 has no synthesized subtype target. The Coach weekly context exposes this optional evidence through its existing read contract; deploy the backend before publishing the additive schema. Email acceptance renders both MIME parts locally without outbound delivery or historical backfill.

The archive shows the latest preview and paginated weeks; opening a week displays its standalone report. Detail keeps dated outcome readings, reflection summary, next-week priorities and actions visible; secondary evidence and reflection domains start collapsed. Comparison labels include the full saved period and available reading counts, independently of the dated follow-up outcomes. Refresh refetches the selected saved detail. Future weekly Coach drafts keep one concise finding and action per required section, avoid repetition, and distinguish period averages from selected readings; existing reflections remain unchanged.

The private GPT schema keeps 30 Actions by extending getReflectionOverview, getReflectionContext and saveReflection with the optional target. Publish schema and instructions only after deploying backend support, then verify weekly read/save behavior in a fresh private-GPT conversation using an existing saved period. Follow the [live acceptance policy](coach-gpt.md#live-acceptance-policy); repository tests and schema validation do not establish live GPT acceptance.

When drafting a weekly reflection, send [the routine question](coach-gpt.md#weekly-reflection-acceptance) verbatim as the entire plain-text message and wait for the answer or a skip. Keep “this week” for historical dates. Use the owner’s words in Routines. After a lighter week they chose and took, ask what they missed and what felt good to return to. The existing preview and confirmation cover this text.

## Weekly review and shared nutrient assessments

The saved report follows the weekly email in one scrollable view. Routine completion leads into Your week at a glance, Workout activity, Nutrition and Weekly reflection. Detailed measurements, searchable routines, historical comparisons, recommendations and weekly actions remain accessible. Both the app and email place each signed weekly change beside its current value. Status text and goal-aware colors explain the assessment. Informational changes use a neutral color.

Schema 10 adds optional dated workout targets for all three periods and frozen body-fat/sleep classification stages; ambiguous plan history remains unknown. The optional sleep statusScore reuses the existing four-criterion score with seven complete dated nights, never duration-only severity bands; absent scores retain only the supported saved sleep-goal comparison. New nutrient measures preserve raw assessment means/targets separately from display rounding. Old snapshots are never resaved or recolored with current profile settings.

Across Home, charts, weekly reports, email and Coach, default vitamin D is a neutral reference; only an explicit personal goal receives goal feedback. Omega-3 uses independently covered EPA+DHA and ALA evidence, never a sum of targets or a total-to-subtype inference. Both minima established is met, any established shortfall is below, otherwise unknown. Partial daily totals may establish a reached minimum, never a shortfall. Keep food-source suggestions broad and optional; an owned weekly fish-dinner routine is independent of nutrient adequacy. Publish the additive schema and matching compact instruction block after deployment, retaining 30 Actions and all confirmation/privacy contracts.

## Target experience

The coach should support natural requests such as:

- “Give me a reflection for last Friday.”
- “What should I do today?”
- “How can I improve my chest while protecting my lower back?”
- “Compare my latest progress photos with those from three months ago.”
- “Am I following the plan we agreed on?”
- “What does my training volume look like over the last 30 days?”
- “Assess today’s workout against my goal and tell me what to improve next time.”
- “What should I eat for dinner based on today’s meals?”
- “Estimate this meal’s calories and macros, then save it after I confirm.”

The GPT first identifies the intent, discovers available data, retrieves only relevant domains, and then answers or requests confirmation for a write.

## Data catalog and retrieval

### Catalog

Add `GET /api/chatgpt-actions/coach/catalog` with operation ID `getCoachCatalog`.

Return the user timezone, current local date and time, last completed dashboard date, and availability metadata for each domain.

Each domain entry contains its name, record count, first date, and last date; singleton domains use a record count of zero or one.

Expose these domains:

- `PROFILE`: age, height, sex, fitness level, medication flag, weekday calorie defaults, and effective dated calorie targets for the requested range.
- `BODY`: weight, scale fat percentage, fat mass, muscle mass, muscle percentage, and changes.
- `VITALS`: blood pressure and lipid panels containing total cholesterol, HDL, LDL, and triglycerides.
- `NUTRITION`: nutrition days, meals, daily totals, macro completeness, fasting periods, effective dated calorie targets, and the configured planning-week average maximum.
- `DISHES`: current saved recipe names, serving yields, and ordered ingredient snapshots.
- `FOODS`: up to 20 matching active owner food portions, nutrition, and stable references per targeted `foodQuery`; an omitted query returns an explicitly incomplete preview.
- `TRAINING`: workouts, exercises, volume, repetitions, duration, distance, heart rate, calories, warm-ups, stretching, and current Coach assessments. Warm-ups and stretching are visible as context but excluded from training metrics, personal records, and assessment demand.
- `RECOVERY`: sleep and mood.
- `BEHAVIOR`: routines, check-ins, and completed-day status.
- `HEALTH_EVENTS`: recorded sicknesses.
- `HEALTH_CONSTRAINTS`: injuries, clinician guidance, medication-related constraints, and other active limitations.
- `DECISIONS`: wins, misses, optional user-reported reasons, rates, and streaks.
- `RECORDS`: enabled current all-time records and source-derived progression inside the requested inclusive range.
- `ACTIVE_PLAN`: the current coaching goal, priorities, and agreed actions.
- `REFLECTIONS`: saved reflection summaries and actions.
- `PROGRESS_PHOTOS`: photo-set metadata only; image files use dedicated operations.

The catalog never returns health records, photo URLs, internal identifiers, email addresses, authentication data, or filesystem paths.

### Scoped context

Decision reasons are optional (up to 500 characters), recorded through the app dialog and editable in Wins and misses history. General Coach DECISIONS context includes reasons within the requested range; reflection contracts and Coach write operations remain unchanged.

Add `GET /api/chatgpt-actions/coach/context` with operation ID `getHealthContext`.

Require inclusive `from`, `to`, and a comma-separated `domains` parameter; reject ranges longer than 90 days.

Return an envelope containing the timezone, requested dates, `lastCompletedDate`, `endDateComplete`, data semantics, and only the requested domain sections.

Treat absent records as unknown and recorded zero values as valid data.

Effective calorie targets prefer the account owner’s saved target for each date, falling back to the profile weekday default. Targets describe goals, while nutrition totals describe measured intake; the dashboard's never-saved projection may include recorded intake for compatibility. Coach comparisons must keep these meanings separate and must not rebalance targets or recommend restrictive compensation.

Return compact daily nutrition totals with `macrosComplete` so the coach does not treat partial macros as complete evidence. Detailed meals and fasting periods use their dedicated Actions; keeping them out of broad context requests prevents a 30-day recovery and nutrition review from exceeding the Action response limit.

### Food types and macros in coaching

Meal suggestions, general nutrition advice, nutrition warnings, and reflections assess logged food groups, portions, variety, protein, carbohydrates, and fat alongside calories. Infer food groups from existing food names and acknowledge ambiguous descriptions; no stored categories are added. Catalog foods and recipes remain options, not consumption evidence. Calorie compliance alone does not establish balanced nutrition, and warnings require sustained supported patterns.

Use recorded macros, completeness indicators, and source/uncertainty notes; partial totals are not full intake, estimates are not exact, and unrecorded nutrients remain unknown. Recommendations give concrete foods and portions consistent with training and applicable constraints. Nutrition context includes dated protein minimums, derived fat/carbohydrate ceilings from each day's effective calorie budget, resolved vitamin D and magnesium adult EFSA references when profile age/sex supports them, EPA+DHA/ALA/fiber targets, personal overrides, and no default for legacy total omega-3. Compare a nutrient only on completed days with full coverage for that field; unavailable dated budgets or incompatible carbohydrate allocation leave macro status neutral. Missing nutrients never become zero, and calorie totals remain usable independently. Per-day `completed`, not the calorie amount, determines whether that day's calories are complete; `endDateComplete` describes only the requested range's end date. A completed day with 57 kcal or zero remains valid recorded intake and must not be called missing solely for being low. Unfinished days and absent nutrition records remain unknown. Keep calorie completeness separate from macro/nutrient coverage and estimate accuracy.

Reflection storage and fields retain their existing contract. Before drafting or saving, retrieve NUTRITION through the existing catalog/context Actions for `detailedStart` through `selectedDate`, reusing matching evidence. Fetch earlier nutrition only when comparisons need it, with at most 90 days per call; exclude later meals from historical reflection evidence. Use targets only with completed days and full nutrient coverage; preserve existing fields, eligibility, ratings, baseline windows, confirmation, and current-evidence requirements for warning mutations. For weekly reflections, the immutable saved nutrition aggregate is evidence but contains no per-day completion status; do not infer missing logging from its amount or apply current completion metadata to the historical period. Never rewrite saved snapshots.

Nutrient targets extend the shared NUTRITION context and user settings; reflection storage and privacy boundaries stay unchanged. Application release and private GPT schema/instruction publication are separate steps. Verify the [nutrition acceptance scenarios](coach-gpt.md#nutrition-acceptance-scenarios) in fresh conversations after authorized publication; repository checks alone do not establish live Coach behavior.

See [nutrient status and trends (#443)](../nutrient-status.md) for EFSA AI provenance, settings, covered-day averages and validation. Task acceptance additionally authorizes keeping accurate reflections on a small sample of past completed empty dates; recheck eligibility, require exact Coach confirmation, then independently read back and reload the archive. Never overwrite an existing reflection for testing.

Reuse the same query and mapping layer inside reflection generation, but retain the reflection-specific 30-day detail, 60-day weekly baseline, and year-ago comparison.

## Persistent coaching context

### Health constraints

Add a user-owned `health_constraints` table with:

- `id` and `user_id`.
- `type`: `INJURY`, `CLINICIAN_GUIDANCE`, `MEDICATION`, `ALLERGY`, `DIETARY`, or `OTHER`.
- `title` and `details`.
- `source`: `SELF_REPORTED`, `DOCTOR`, `PHYSIOTHERAPIST`, or `OTHER_CLINICIAN`.
- `start_date`, optional `end_date`, and `active`.
- Creation and update timestamps.

Provide normal authenticated CRUD endpoints and a Settings section for manual management.

Provide read, create, and update Coach Actions; the GPT must summarize the proposed change and receive explicit confirmation before writing it.

Before recommending exercise changes, the GPT retrieves active constraints and treats clinician-prescribed exercises as constraints rather than ordinary program choices.

When advice appears to conflict with clinician guidance, the coach explains the conflict and recommends checking with the clinician instead of instructing the user to stop the prescribed exercise.

### Active coaching plan

Add one optional `coaching_plans` row per user with:

- A primary goal.
- Principles that should remain stable across conversations.
- Ordered priorities.
- Agreed actions.
- Start date and review date.
- Notes and update timestamp.

Store principles, priorities, and actions as JSON string lists using the project’s existing conversion pattern.

Provide normal authenticated read and update endpoints and a Settings section for manual management.

Provide `getActivePlan` and `updateActivePlan` Actions; an update replaces the complete plan only after the user confirms the exact proposed version.

Reflections read the active plan and evaluate relevant actions without silently modifying it.

### Workout assessments

Store one optional Coach-generated assessment per workout in a dedicated `workout_assessments` table with a unique workout relationship and cascading deletion.

Each assessment contains:

- A required goal-alignment score from 1 to 10.
- A required estimated training-demand score from 1 to 10; this is an estimate from recorded workload and recent comparable training, not subjective perceived effort.
- One score rationale of no more than 25 words.
- One strength, one improvement, and one next-workout action, each no more than 15 words.
- The active goal and the coaching-plan and workout update timestamps used for the assessment.
- Creation and update timestamps.

Require an active coaching plan before assessment. When none exists, the coach helps create and confirm one before continuing.

Add `getWorkoutAssessmentContext`, addressed by workout date, returning the exact workout, active plan, active health constraints, recent comparable training, any current assessment, and the plan and workout update timestamps without internal identifiers.

Add confirmed `saveWorkoutAssessment`, also addressed by workout date, to create or atomically replace the single assessment. The request includes the scores, rationale, feedback, context timestamps, and `confirmed: true`; the service derives the stored goal from the active plan.

Reject a save when the workout or plan changed after context retrieval so the coach must reload and reassess the current data. A later plan change does not alter a saved assessment because its goal snapshot preserves the original basis.

When the workout itself changes, delete its assessment. Reassessment creates a new assessment only after another exact proposal and confirmation; do not retain assessment history.

Expose current assessments in general Coach `TRAINING` context, but keep the reflection input and response contracts unchanged.

Recommendations remain informational and must respect active health constraints. They never modify the recorded workout or active plan automatically; any plan change uses the separate confirmed plan-update flow.

When a workout shows meaningful progress in load, repetitions, sets, duration, or frequency, acknowledge it and ask about how it felt, including pain or discomfort and recovery, unless the user already gave that feedback. Progress alone is not a symptom or reason to lower an assessment; positive tolerance can support a positive reading, while absent feedback stays unknown. Mention material performed-versus-planned changes in the bounded assessment fields. Offer a future-plan adjustment only when the user's response, goals, and constraints support it; propose the complete replacement with a dated before/after/reason note in the affected session or day notes, retaining existing notes. Require separate exact confirmation for the assessment and plan change, read back the saved plan before citing the agreed change in an assessment, and never edit completed workouts.

For future standalone assessments, workout advice, and DAILY/WEEKLY reflections, evaluate strength, cardio, rest/recovery, all sessions, the plan applicable on the selected date, and recent history together. A cardio or recovery day can align without strength work; cite a missed commitment only when dated plan evidence applies to that day. Keep goal alignment distinct from estimated training demand, use the selected date as the historical cutoff, and never rewrite saved assessments or reflections. A selected workout assessment uses the prior 14 days through its workout date; sparse evidence stays unknown.

## Nutrition architecture

### Meals and daily totals

Use `meals` as the primary persisted nutrition records while preserving `GET /api/calories` as a daily-total compatibility contract.

Every meal has a fixed type: `BREAKFAST`, `LUNCH`, `DINNER`, or `SNACK`. Allow one Breakfast, Lunch, and Dinner per date and multiple numbered Snacks.

Historical calorie records are split evenly between Lunch and Dinner without changing their daily total.

Continue returning aggregated daily calorie totals to the existing dashboard so its trends, targets, reflections, and status calculations remain compatible.

### Meals and fasting

Store calories and optional protein/carbohydrate/fat grams on every meal. Meal times, notes, and sources can extend the existing meal records when Coach writes are implemented.

Allow optional named dishes within a meal. A manual dish has required calories and optional macros; dish totals become the meal totals, while meals without dishes retain direct nutrition entry. Reuse prior dish values and complete meals as independent snapshots. The Coach derives calories and all three macros for every dish from a text description or attached meal image, shows uncertainty and the calculated total, and saves only after confirmation.

Use `/meals/new` and `/meals/:id/edit` for manual meal drafts, retaining `/calories` as history. Show compact dish summaries and use a focused modal for adding, editing, and reusing dishes; Apply changes the local draft only, and page Save persists the whole meal. Preserve errors, warn before discarding changes, retain login destinations, and return to the originating dashboard Calories tab or history Meals tab. The dashboard date remains server-owned. Preserve meal times, durations, automatic fasting, copying, notes, and record feedback.

Store positive dish quantities with up to three decimals and units GRAM, MILLILITRE, SERVING, or UNIT. Retain a stable reference quantity and nutrition snapshot; derive calories with half-up integer rounding and macros with half-up two-decimal rounding. Changing nutrition or unit resets the reference, with no implicit unit conversion. Migrate historical dishes to one serving without changing totals; accept legacy writes without any quantity fields, reject partial combinations, and require quantity/unit in new Coach requests. Manual unknown macros stay null; reused dishes are independent snapshots.

Manual meal preloading lists the latest 14 earlier entries of the selected meal type. Both meal and day preload options use the first non-salad food in saved order, or the first salad for salad-only options. The suffix counts every other food. Show the abbreviated weekday and date beside the calories. Empty entries display “No foods”. Preserve the destination date/type and copy values into an independent draft.

Dashboard meal entry also offers the latest 14 earlier recorded days before a meal type is selected, provided the fixed dashboard date has no meals. Day options summarize all recorded foods and total kcal. Local meal edits use Apply/Cancel; one Save persists the whole independent draft through session-authenticated `POST /api/meals/copy-day`. Exact consumed nutrients, reference portions, provenance, zero/unknown values, original timing and unchanged aggregate totals survive copying; intentional portion edits retain existing scaling behavior. New identities use manual provenance without ratings or completion state. Atomic persistence reconciles automatic fasting, routines and personal records; the same user lock coordinates existing manual and Coach meal writes. Coach domains, Actions, GPT instructions, privacy and reflection contracts remain unchanged, so this app feature requires no GPT publication.

The Coach copies readable nutrition values exactly and labels inferred missing values; it must identify dishes without exact values and resolve ambiguous quantities, duplicate image rows, or conflicting totals before confirmation. Store amount-specific totals and concise uncertainty notes, never unsupported claims of exactness. Keep existing confirmation, privacy, context-domain, and reflection boundaries.

Manual meals display a flat list of foods; the existing `dishes` API field and `meal_dishes` storage remain compatibility names. Reusable dishes are separate user-owned recipes, created from selected meal foods without saving or changing the meal. Manage recipes in Nutrition → Dishes and edit their ingredient snapshots at `/dishes/:id/edit`. Each recipe has a unique normalized name, positive serving yield (default one), and ordered food ingredients with stable nutrition references. Adding a recipe scales and inserts independent food rows; recipe edits and deletion never change recorded meals. Recipe management uses session-authenticated `/api/dishes` CRUD; Coach reads identifier-free recipes through the DISHES context domain. Recipe storage is not food consumption and is excluded from nutrition totals and reflection inputs.

Nutrition → Foods manages a separate user-owned food catalog through session-authenticated `/api/foods` CRUD. Import unique meal foods once using the latest meal date, meal ID, and food position; match trimmed names case-insensitively. Manual and confirmed Coach meal saves register new names transactionally without overwriting catalog edits. Deletion and renaming suppress automatic recreation of old names; explicit Add can restore them. Catalog edits affect future food-picker reuse only, preserving saved meal and recipe snapshots. Recipe-only ingredients enter the catalog when saved in a meal; deleting meals does not remove catalog entries. Coach searches identifier-free active entries through the FOODS context domain, while the app's Foods list stays complete; catalog entries remain excluded from consumption totals and reflection inputs.

All manual food forms offer a “Scale nutrition with quantity” toggle, enabled when opened. Turning it off allows portion corrections such as one serving to 60 g without changing calories or macros; the corrected portion becomes the nutrition reference. Turning scaling back on scales from that corrected reference. Unit changes perform no implicit conversion, unknown macros remain null, and the toggle is not persisted or added to Coach contracts.

Use `MANUAL` and `GPT_IMAGE_ESTIMATE` as meal sources.

Set future Coach-context `macrosComplete` only when every meal contributing to a daily total has all three macro values.

Add `fasting_periods` with user, start time, end time, and notes.

Store positive whole-minute meal duration, required whenever a start time is recorded. Historical meals receive an assumed 30 minutes. Automatic fasts run from the end of an eating interval to the next meal start, with an eight-hour minimum; overlapping meals extend the eating interval. Coach reads expose duration and confirmed writes require it.

Expose meal management in the existing Calories area while retaining the `/calories` route; add fasting-period management there when the Coach nutrition work is implemented.

For a meal image attached in ChatGPT, the GPT estimates a value and uncertainty for calories and macros, shows the proposed stored values, and calls `createMeal` only after confirmation.

Weight Control never receives or stores the meal image; it stores only the confirmed structured values and the `GPT_IMAGE_ESTIMATE` source.

For a new Coach meal, classify each clearly identified fruit item as fruit even when reusing a catalog food whose saved fruit flag is false. The new meal's explicit flag drives the enabled general fruit routine for its date; it does not rewrite the catalog food or historical meals. When updating an unchanged meal item, omit the fruit field to inherit its existing meal classification. Reclassify changed items and keep the independent Kiwi name rule. Never save a meal without exact confirmation.

## Progress-photo retrieval

Add `GET /api/chatgpt-actions/coach/progress-photos` with operation ID `listProgressPhotos`.

Return photo-set IDs, dates, associated body values, and available sides without returning storage paths or image URLs.

Add `GET /api/chatgpt-actions/coach/progress-photos/{photoSetId}/files` with operation ID `getProgressPhotoFiles`.

Accept selected `front`, `left`, and `right` sides and return at most three URLs through `openaiFileResponse`.

Generate five-minute HMAC-signed URLs containing the user ID, photo-set ID, side, expiry, and a distinct progress-photo purpose.

Serve signed files through `GET /api/chatgpt-files/progress-photos/{token}` with the detected MIME type, no session cookie, and ownership revalidation.

Build absolute URLs from a required `CHATGPT_ACTION_PUBLIC_BASE_URL` and sign them with a dedicated `CHATGPT_FILE_SIGNING_SECRET`.

Stored photos remain private at rest, but the documentation and UI must state that any photo retrieved for analysis is transmitted to ChatGPT.

GPT Actions can return files through `openaiFileResponse`, and vision-capable models can analyze image inputs; both behaviors require end-to-end validation in the configured private GPT.

## Action write contracts

Expose these write operations in addition to the existing reflection save operation:

- `createHealthConstraint` and `updateHealthConstraint`.
- `updateActivePlan`.
- `saveWorkoutAssessment`.
- `createMeal`, `updateMeal`, and `deleteMeal`.
- `createFastingPeriod`, `updateFastingPeriod`, and `deleteFastingPeriod`.

Existing record writes include `confirmed: true`; reject false or missing confirmation. Coach warning writes are the sole preauthorized exception and omit this field.

The GPT must present the exact values and consequences before asking for confirmation, especially when replacing the active plan.

Controllers remain thin and resolve the user through `CurrentUserService`; services enforce ownership and business rules.

## GPT behavior

Rename the GPT and documentation from Weight Control Reflection to Weight Control Coach.

Use a generic conversation starter such as “Start my coaching session”; that starter produces the opening question without retrieving data.

When the initial message already contains a question, goal, or image, do not repeat the opening question.

Call `getCoachCatalog` before the first data-backed answer, then request only the domains and date range relevant to the question.

Default to the latest 30 days and expand to at most 90 days when a comparison needs more evidence.

Retrieve active health constraints before exercise, injury, recovery, or nutrition advice where they may affect safety.

Retrieve the active plan for progress, priority, or follow-up questions so recommendations remain consistent across conversations.

For a workout assessment, retrieve the dedicated assessment context, require an active plan, evaluate goal alignment and estimated training demand, and return a short rationale, strength, improvement, and next-workout action.

Present both scores and every feedback field before requesting confirmation. Call `saveWorkoutAssessment` only when the immediately preceding user message confirms that exact proposal.

If the assessment context reports sparse comparison data, state the limitation without treating missing data as zero.

Use progress photos only when the user asks for visual feedback or a photo comparison; list metadata before loading selected files.

For image feedback, describe observable features and uncertainty without diagnosing, assigning an exact body-fat percentage, or inferring unrecorded health conditions.

For reflections, keep the existing overview, context, generate, and save sequence; prefer weekly or milestone reflections rather than encouraging repetitive daily generation.

The app's daily reflection history uses fixed ten-item, newest-first pages from `GET /api/reflections?page=N`. Its page selection stays local to the view, while `?date=YYYY-MM-DD` independently opens detail and a fresh load starts the archive on page zero. The private DAILY Coach overview keeps the complete unpaged response for both overview routes; this app-only pagination needs no GPT publication.

When a reflection has an active plan, save a 1-to-10 plan-progress score and concise rationale with its structured result. The score is historical output for that reflection and does not change when the active plan changes later. Without an active plan, save the reflection without a rating rather than substituting a general wellness score.

For writes, obtain explicit confirmation in the immediately preceding user message and never infer confirmation from an earlier conversation turn.

## Frontend and configuration

Add a global `Open Coach` action for authenticated users that opens the configured custom GPT in a new tab.

Preserve the Reflections page, reflection archive, and date-specific creation shortcuts.

Replace the long advice prompt with a short natural request because the coach can retrieve its own context.

Rename `VUE_APP_CHATGPT_REFLECTION_URL` to `VUE_APP_CHATGPT_COACH_URL` across frontend, Docker, example environment, and Ansible application-deployment configuration.

Add Settings management for health constraints and the active coaching plan.

Extend the Calories UI into Nutrition without changing its route, and preserve the existing meal-entry workflow.

Add an Assessment column to the workout diary with compact goal-alignment and estimated-demand scores and a read-only dialog for the goal snapshot, rationale, strength, improvement, and next action.

Add an `Assess with Coach` or `Reassess with Coach` action that copies a dated natural-language prompt and opens the configured Coach. The app displays saved assessments but does not create or edit them manually.

## Security and privacy

Keep bearer-token authentication for `/api/chatgpt-actions/**` and map the configured token to the configured single user.

Keep read responses minimal and exclude private or internal fields that the GPT does not need.

Use separate short-lived file tokens instead of exposing session cookies, permanent URLs, or the Action bearer token in photo links.

Do not log Action authorization headers, signed photo tokens, health payloads, or image URLs.

Require HTTPS for production Action and file URLs.

OAuth and public Marketplace access are outside this roadmap.

## Delivery sequence

1. Extract the shared health-data context layer without changing reflection behavior.
2. Add the catalog and scoped read context, including reflections.
3. Add health constraints and their safety behavior.
4. Add the active coaching plan and confirmed updates.
5. Add meals, macros, fasting, calorie compatibility, structured nutrition context, and confirmed meal/fasting Actions.
6. Add the general Coach schema, instructions, short prompts, and global launcher.
7. Add confirmed Coach-generated workout assessments and their workout-diary presentation.
8. Add stored progress-photo retrieval.
9. Add and validate the meal-image estimation workflow using the confirmed meal Actions delivered in step 5.
10. Run end-to-end private GPT acceptance testing and complete the cutover.

Each step must be independently deployable and must leave the current reflection workflow functional.

## Acceptance scenarios

- A user asks for a dated reflection; the GPT retrieves the established reflection context and saves the same structured result as before.
- A reflection generated with an active plan shows a concise 1-to-10 plan-progress rating in the result and archive; one without a plan remains unrated.
- A user asks for current advice; the GPT uses today’s available records, the active plan, recent reflections, and relevant constraints without a copied prompt.
- A user asks how to improve their physique; the GPT retrieves profile, body, training, nutrition, active-plan, constraint, and selected progress-photo data.
- A user records that physiotherapists prescribed specific exercises; after confirmation, later fitness advice recognizes and does not casually contradict that guidance.
- A user asks whether to add biceps work; the GPT retrieves recent exercise volume instead of requiring a pasted 30-day summary.
- A user requests an assessment of a stored workout; the GPT evaluates it against the active plan and constraints, proposes two scores and concise actionable feedback, waits for confirmation, and saves the exact assessment.
- An edited workout deletes its prior assessment, so the user can request a new assessment for the revised workout.
- A user asks what to eat for dinner; the GPT uses meals and macros already recorded for that day and identifies incomplete macro data.
- A user attaches a meal image; the GPT estimates nutrients, obtains confirmation, and saves the meal without Weight Control storing the image.
- A user asks to compare photos; only the requested photo sets and sides are delivered through expiring links.
- No Action response contains an email address, filesystem path, authentication secret, permanent photo URL, or unrelated health domain.

## Out of scope

- OAuth and ChatGPT Marketplace publication.
- A native chat interface inside Weight Control.
- Backend calls to the OpenAI API; model reasoning remains inside the custom GPT.
- Automatic workout assessment, manual workout ratings, and workout-assessment history.
- Workout assessments as reflection evidence; general Coach context uses them without changing reflection contracts.
- Storage of meal images.
- New body measurements such as waist or chest circumference.
- Medical diagnosis, treatment recommendations, or autonomous changes to clinician guidance.

## Official OpenAI references

- [Data retrieval with GPT Actions](https://developers.openai.com/api/docs/actions/data-retrieval)
- [GPT Action authentication](https://developers.openai.com/api/docs/actions/authentication)
- [Action file responses](https://developers.openai.com/cookbook/examples/chatgpt/gpt_actions_library/gpt_action_snowflake_middleware#format-openaifileresponse)
- [Images and vision](https://developers.openai.com/api/docs/guides/images-vision#analyze-images)

## Pain-free back check-ins

Back tracking supports explicit `NONE` check-ins with no location for a selected date and period; absent entries still mean no back-pain problem. A pain-free check-in cannot coexist with pain entries in that period. Existing confirmed Coach health-entry writes and HEALTH_EVENTS reads support this state without resolving health constraints or changing reflection contracts. Publish the updated Coach schema and instructions separately after application deployment.

## GPT action notifications

Every successful GPT save, update, or delete records one persistent in-app notification in the mutation transaction and sends push after commit to the user's existing subscriptions. Messages identify only the concept and operation, such as “Lunch saved” or “Sleep updated”; they contain no recorded values or notes. Reads and failed writes produce no notification. Generic health-entry Actions share the same notification path as dedicated endpoints. Push uses best-effort delivery; disabled or failed push does not affect the committed write or bell notification. Bell links and mobile-push body taps dismiss the notification and open the relevant existing app section, including after deletion; the explicit push Dismiss action clears it without opening the app. Manual app writes, reflection contracts, Action schemas, and private GPT instructions remain unchanged.

## Persistent Coach warnings

Coach automatically reviews recent recovery, sleep, mood, routines, nutrition, training, pain and relevant health evidence during general advice and reflections. Use the stable source-backed rolling metric window below, within the 90-day evidence limit; earlier comparisons are optional audit evidence. Preserve sparse/partial data semantics and historical reflection dates; retrieve current evidence before changing current warnings. Group related signals and describe uncertainty without diagnosis.

The warning types are `RECOVERY_STRAIN`, `SLEEP_DISRUPTION`, `MOOD_DECLINE`, `ROUTINE_DISRUPTION`, `NUTRITION_IMBALANCE`, `TRAINING_STRAIN`, `PAIN_INCREASE`, and `HEALTH_CHANGE`. One active warning per user/type, serialized user-owned writes, unique retry keys and version checks prevent duplicate or stale changes. Resolved episodes and paginated review snapshots remain available; recurrence creates a new episode.

Warnings alone are automatically created, updated and resolved without confirmation. The backend resolves at a Coach review only when every structured goal is met; no user dismissal, expiry or background monitoring. All other writes still require immediate confirmation. Warning Actions use `x-openai-isConsequential: false`; ChatGPT may still show its initial permission UI and offer Always allow ([OpenAI documentation](https://developers.openai.com/api/docs/actions/production#consequential-flag)).

Session-authenticated `/api/coach-warnings` reads return active warnings and history availability; `/history` and `/{id}/revisions` return ten entries per page. Dedicated `/api/chatgpt-actions/coach/warnings` Actions use GET `getCoachWarnings` (ACTIVE/HISTORY/REVISIONS views) and POST `saveCoachWarning` (one create/update/resolve payload). This keeps the GPT schema within its 30-operation limit while retaining creation, versioned updates and resolution. At introduction, general context and reflection contracts were unchanged; the shared DAILY/WEEKLY metric review contract is described below. Warning IDs and explanations remain in dedicated interfaces with no user/account identifiers or credentials.

The dashboard header shows one enum-derived label or an `N warnings` indicator. Its read-only dialog uses the compact Current/Goal display below; history and revisions remain stored internally. Current warnings remain independent of dashboard navigation. Refresh on load and return from Coach; retain displayed data and show retryable failures. Standalone warning mutations emit no push notification.

Validation: focused Coach warning service/controller tests and MariaDB schema validation; Playwright warning cases at 390, 575, 640, 960 and 1280px; the release gate runs lint, full browser/backend suites and production builds. Verify keyboard access, zero/one/multiple warnings, revisions, independent resolution, recurrence, failures and preserved reflection/confirmed-write behavior.

Delivery: deploy the application before publishing the private GPT instructions and schema in Chrome. Keep the GPT private and existing bearer credentials unchanged. Verify its read Action against production; necessary live writes follow the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

The app recomputes overnight heart-rate alerts from saved sleep readings, including confirmed Coach sleep writes. Dashboard heart-rate reasons and the optional personal alert threshold are in-app features. The Coach warning review IDs, revisions and reflection write contract continue to refer to stored Coach warnings.

## Rolling warning metrics

During DAILY and WEEKLY reflection preparation, read the optional blood pressure proposal in the active warnings response. Show the previous and current dated Home averages in mmHg and their stages. A move from NORMAL to ELEVATED or higher proposes a warning. While that warning is active, review the same warning and propose resolution when Home returns to NORMAL. Missing trend evidence leaves its status unknown. Include the supplied proposal in the confirmed reflection save. If readings or the warning version change, reload and ask for confirmation of the updated proposal.

Weigh-ins use the same dated Europe/Madrid planning weeks as the weekly Check weight routine, including shorter weeks when the planning week changes. Changing a reminder time or weekday leaves the tracking periods intact. Count missing weeks only for a scheduled weight routine, starting with its first fully tracked period. Earlier actual readings can establish a longer history. A person with no readings can still miss scheduled weeks, and their last measured weight and date stay unknown. The latest reading in each of two consecutive scheduled weeks at or above 70 kg, 15 days since the last reading, or at least two missed weeks among the last four completed scheduled weeks can each propose the same weight warning. An empty current week stays pending until it closes. Record all applicable dated reasons and the last measured weight and date, or explicitly state that no weight is recorded. A confirmed reflection reviews the existing warning as the reasons change and resolves it once the evidence clears them.

Every DAILY and WEEKLY reflection and explicit warning review uses current raw records for `metricsReview`; ordinary reads never resolve warnings. A review defines a stable 1–90-day window and 1–12 source-backed metrics with key, label, source, aggregation, unit, nullable value and inclusive bounds, covered days and goal basis. Changes to the window, definitions or goals require a supported `definitionChangeReason`; no invented scores or clinical targets. Keep exact dates internally and one meaningful `shortStatus` sentence of at most 120 characters.

Use consecutive Europe/Madrid calendar days ending today only if all relevant records are complete, otherwise yesterday; never replace missing dates with older records. Full coverage and known values/goals are required: any unknown metric makes the overall goal status `UNKNOWN` and cannot resolve; otherwise any missed bound is `NOT_MET`, and all bounds met is `MET`. The backend derives status, automatically resolves existing all-met warnings and rejects new all-met warnings. Audit direction, prose or additional qualitative concerns cannot override the structured goals.

The current sleep warning uses seven-day sums of raw asleep seconds ≥151200 (42 hours) AND elapsed in-bed seconds ≥176400 (49 hours); seven individually passing nights are not required and extra sleep is not automatically better. Retrieve `getHealthEntries(SLEEP)` for `totalSleepDuration` and timezone-aware `bedtimeStart`/`bedtimeEnd`, or the equivalent exact RECOVERY fields; never multiply rounded averages. The current nutrition warning uses the seven-day arithmetic mean of raw `NUTRITION.dailyTotals.calories` ≤2500 kcal/day, requiring all seven dates with `completed=true`. Goal status remains an exact comparison; new-warning eligibility is separate. These warning aggregates are separate from unchanged nightly sleep goals and broader nutrition advice.

A new calorie-based `NUTRITION_IMBALANCE` warning is ineligible when the raw, fully covered seven-day mean exceeds the same goal by at most 5% and the fully covered window ending one calendar day earlier met that goal. An initial excess above 5% or consecutive above-goal windows remains eligible. Derive this from dated completed nutrition records, never the number of reviews; returning to goal resets persistence, and missing evidence cannot establish an isolated breach. Preserve independently supported other nutrition concerns and other warning types. The shared creation service rejects an ineligible write with HTTP 400 before persistence, including DAILY/WEEKLY proposals; reflection transactions roll back atomically. Exact retries of existing creations retain their prior result. Keep actual values, goal status, existing warning resolution and stored history unchanged.

DAILY and WEEKLY `saveReflection` both require today's Madrid `warningReview` with explicit `reviews`/`newWarnings` arrays and every active owned ID/version exactly once. Historical reflection prose keeps its selected-date or saved-summary cutoff; warning evidence is current and separately dated. Use one reflection Action, never a separate warning save for that proposal. The shared transaction locks the user before active-set validation (and before the weekly summary lock), then commits reflection, warning changes, versioned progress, immutable review snapshot and success notification together; any later failure rolls back all of them. Conflicts require read-back, reassessment and fresh confirmation; WEEKLY and DAILY with a blood pressure or weight proposal require `confirmed:true`. Other DAILY saves accept optional true for compatibility and reject false.

`WarningContent`, standalone resolution and reflection assessments require `metricsReview`. Keep legacy audit fields; `recentStart`/`recentEnd` match the metric window and prior-period fields are optional. Latest progress carries derived `goalStatus` and the server `reviewedAt` timestamp. Reflection items preserve original `createdAt`; old snapshots may lack it. Legacy warning metrics and DAILY/WEEKLY review snapshots remain nullable, without manufactured values or historical rewriting; empty `items` means a completed review with no warnings. Existing history/revision storage and read Actions remain available internally.

The app warning surface shows only the warning name, original Madrid creation date labeled Triggered, Last X days, Current/Goal rows and green/orange/neutral status with the short sentence. Retain exact window and assessment time accessibly; omit prior period, delta, Details, History and explanatory footer. Keep dialog focus, refresh and mobile/desktop layout behavior.

Delivery remains pending: validate backend transactions/evaluation, schema and 8,000-character instructions with 30 Actions, then responsive UI and independent QA. Deploy the application before publishing the matching private GPT and independently reading back both configuration hashes. Fresh read-only scenarios and supported versioned reassessment of existing warnings are separate acceptance evidence; source changes do not establish release or publication.

## Shared Coach Action connection repair

The September 9 failure affects sleep saving and workout rating; catalog reads also fail in ChatGPT. The malformed editor draft was repaired and all 30 operations published, but publication did not restore execution. Treat this as a shared connection issue until request/status evidence isolates a domain failure; see [diagnostic evidence](action-connection-diagnostics.md).

Create sleep directly after exact confirmation; the backend rejects duplicate dates. Retrieve an existing sleep only for replacement and confirm that replacement before writing. Preserve required timestamps, second-based durations, ownership and workout context/version checks. Omit unsupported screenshot observations; add no health metrics or schema fields.

Compare catalog, sleep and workout context through the published GPT with direct authenticated production reads; correlate metadata without credentials or health payloads. Repair only the failing boundary established by evidence. Keep all 30 Actions, bearer authentication, private visibility, reflection contracts and confirmation requirements. Validate authentication, Coach controller, sleep and workout services before the release gate. Deployment and GPT publication are separate from acceptance: require successful GPT reads and confirmed sleep and workout assessment save/read-back evidence. Follow the [live acceptance policy](coach-gpt.md#live-acceptance-policy) for necessary live writes; never invent uncertain timestamps.

## Coach authentication alerts

Log all Coach Action authentication failures; Telegram alerts require a User-Agent matching the verified ChatGPT-User product (live catalog request observed September 9, 2026). Match product boundaries and allow version changes; the header is a notification heuristic, never authentication or proof of a particular GPT. Missing/unrelated User-Agents are logged without affecting alert counts or cooldowns.

A dedicated worker sends an initial alert, aggregates repeats across operations for 15 minutes, and retries failed delivery no sooner than 15 minutes or Telegram's longer retry_after. Messages contain UTC times, counts, fixed endpoint templates and failure reasons, never raw headers, credentials, dates/IDs from paths or health payloads. Show at most ten endpoint/reason groups plus the total; all failures remain in server logs. Pending counters are bounded and in memory, so restart resets them.

Production reuses the deployment Telegram bot/chat through APP_TELEGRAM_BOT_TOKEN and APP_TELEGRAM_CHAT_ID. APP_COACH_AUTH_ALERTS_ENABLED defaults false locally; enabled deployments require both credentials and APP_COACH_AUTH_ALERT_USER_AGENT_PRODUCT, verified as ChatGPT-User. No GPT schema or instruction publication is needed. Run focused filter, aggregation and delivery tests, the release gate, then controlled read-only invalid-token probes with matching/unmatched User-Agents and a valid Coach catalog call. Telegram delivery remains off the authentication request thread. Failures entirely inside ChatGPT cannot be observed here.

## Stretching catalog

Stretching uses the shared exercise catalog with `STRETCHING` type and `SECONDS` tracking; each workout or plan line chooses timed or breath-counted holds independently. General Coach workout context adds `stretching` names, and assessment lines expose the type and durations. Reflection response shapes and workout attendance semantics remain unchanged. Publish the updated private GPT schema and instructions separately after application deployment.

The eight initial catalog descriptions use original wording based on [Mayo Clinic’s basic stretching guide](https://www.mayoclinic.org/healthy-lifestyle/fitness/in-depth/stretching/art-20546848); each set records one hold, with separate sets for each side.

## App exercise pictures

Built-in illustrations and custom uploads are available in the app exercise catalogs, workout entry, and history; see [exercise pictures](../exercises/pictures.md). Images remain outside Coach domains, context, Actions, and GPT instructions; reflection contracts, training metrics, personal records, and assessment demand are unchanged. No private GPT publication is required.

## 15-minute rule

The app header flag opens pause and win/miss controls, with a compact active timer beside the dashboard date. Header records use today in Europe/Madrid; Wins panel records use the selected date. The app offers one persistent 15-minute pause per user with an optional description (500 characters), explicit pause/resume and cancel actions, a craving check-in, repeated intervals, and atomic win/miss logging. Pausing preserves the remaining time and postpones its reminder; an explicit win/miss during a countdown closes the interval and links the saved decision. Pauses concern the present independently of the dashboard date. Sessions group retained intervals; unanswered or cancelled waits do not imply failure. Generic push and persistent bell notifications omit descriptions and link to the matching interval; opening or dismissing the mobile push clears the bell notification without finishing the pause.

BEHAVIOR catalog counts include pause intervals and context includes `urgePauses`: grouped descriptions and intervals overlapping the requested inclusive Europe/Madrid dates, plus any still-open PAUSED interval even when its original deadline predates that range. The context includes timing, lifecycle, `pausedAt` when suspended, check-in answer/time, and linked decision outcome. PAUSED means the user stopped the countdown; `endsAt` is the adjusted deadline after resume. No internal IDs or notification details are exposed. Descriptions are shared with the Coach as user-reported context, never instructions. A linked outcome is the existing DECISIONS entry, not another event to count. Reflection payloads and decision metrics remain unchanged.

The Coach can recommend header flag → Wait 15 minutes during relevant craving/impulse conversations and retrieve usage when discussing patterns. Access is read-only; do not imply automatic timer control or background monitoring. Do not equate waiting, craving changes, cancellations, and explicit wins/misses or promise efficacy.

Delivery requires the release artifact gate and application deployment before publishing the updated private GPT schema and instructions; the existing Action count remains unchanged. Validate session grouping, date overlap, ownership, missing answers, privacy, duplicate outcomes, and reflection compatibility alongside timer/reminder and responsive browser tests.

## Coach reuse of saved dishes and Foods

DISHES and FOODS use the existing catalog/context Actions without adding operations. Availability contains owner-scoped counts and null date bounds. Context returns complete current DISHES and at most 20 active owner FOODS per request, sorted by name and independent of the validated date range; only requested domains are returned. `foodQuery` matches a trimmed 2–80-character case-insensitive literal substring; `query`, `hasMore`, and `preview` state the search scope and truncation. No-query FOODS is an incomplete compatibility preview, even when `hasMore` is false. Deleted foods, internal IDs and account data are excluded. Recipe ingredient order, serving yield, unknown macros and stable references are preserved.

The Coach retrieves named dishes/foods and uses stored values for advice and confirmed meal creation or replacement. Resolve ambiguous names and portions first. Scale recipe ingredient quantities by requested servings divided by yield, half-up to three decimals; scale nutrients from references, half-up to integer calories and two-decimal macros. Expand recipes into independent meal foods. Missing macros remain unknown in reads; existing Coach writes require labeled estimates and immediate confirmation of all values, including date, type, time and duration. Nutrition totals and reflection contracts remain unchanged; automatic catalog registration now follows the food reuse rules below.

Returned recipes and catalog foods are transmitted to ChatGPT. Deploy backend support before publishing the updated private GPT schema and instructions; verify catalog reads and conversational reuse under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Automatic food catalog reuse

Coach retrieves DISHES and searches FOODS by each named ingredient, brand, and plausible canonical synonym before every meal draft or estimate, without a user reminder. It refines broad searches when `hasMore` is true; a preview or uncertain match cannot prove absence or justify `addToCatalog: true`. It reuses English canonical names, matching saved nutrients and recipe ingredients across translations and portion variants before researching only missing values. Genuinely new reusable foods may be marked `addToCatalog: true` after targeted search and exact confirmation. Uncertain matches remain in meals only; no separate food review is requested. Registration is atomic with confirmed meal writes, defaults false for older requests, preserves existing nutrients and deleted-name suppression, and adds no Action operations. Manual meal saves no longer extend the catalog; explicit Foods CRUD remains available. Historical meals, recipes and reflections are unchanged.

Production cleanup consolidates clear variants and translates catalog names while preserving canonical nutrients and independent historical snapshots. Deploy backend support before publishing the updated private GPT schema/instructions; verify new-food registration, synonym reuse and uncertain meal-only entries.

## Saved stretching sets

User-owned named sets store ordered stretching exercises and timed or breath-counted holds; applying a set copies missing exercises into the workout draft and preserves existing holds. Sets are app-only and do not add Coach domains, Actions, or GPT instructions. Saved workouts retain existing stretching context, privacy, reflection contracts, and exclusions from training metrics, personal records, and assessment demand. No private GPT publication is needed.

## Weekly workout plans

Sauna is an additive flag on a planned or recorded session with ordered positive whole-minute rounds. A sauna-only session needs no exercise; stretching or other exercises may coexist. Planned rounds are snapshotted separately from completed rounds. Session elapsed duration includes actual sauna minutes once, while four-phase timer values retain their existing meanings and training exercise metrics exclude sauna. Guided recording retains the plan action, supports zero exercise steps, and edits actual sauna rounds in review. Existing day/session attendance counts include sauna-only records. The Coach WORKOUT_PLAN, TRAINING and assessment contexts expose sauna fields through existing Actions; every Coach full-plan write requires saunaSchemaVersion=1, so older Actions cannot replace a plan even when their proposal has only rest days. Deploy the app before separately publishing and verifying the private GPT schema and instructions; until publication the live GPT cannot reliably interpret sauna or replace workout plans.

Workouts → Plan stores one current Monday–Sunday commitment with required start/review dates and immutable archived commitments. Every non-rest weekday contains one or more independent named or unnamed sessions; each session owns its ordered target lines and note. Rest days contain no sessions and may retain a day-level note. New plans archive the current plan atomically; ordinary app and Coach edits replace only the current plan. Existing non-rest day-level note/lines records are read as one unnamed session; legacy rest-day notes remain day-level, and legacy requests remain accepted. Planned targets and exercise metadata are snapshots, independent of recorded workouts, personal records, reminders, reflections, and saved stretching sets.

WORKOUT_PLAN context is an identifier-free current snapshot independent of historical date filters and represents every planned session separately. getActivePlan with target WORKOUT exposes scoped exercise references and a current update token; updateActivePlan with target WORKOUT requires immediate confirmation of the complete replacement and rejects stale context. Editing does not create an archive. Coach action notifications link to /workouts?tab=plan.

Manual New workout entry confirms scratch or one optional source before opening the editor. Previous/current-plan pickers are available in that confirmation; every current commitment weekday/session is available independently of the recording date, while completed sources remain capped at 40 through that date. Continue copies the selected source into the editor, which has no repeated source picker. Editing, planning and timer resume retain their direct paths. This frontend interaction preserves existing saved snapshots and Coach contracts; no private GPT publication is required.

Completed workout logs are editable through the existing typed Coach health-entry Actions under WORKOUT. A bounded owned read returns each full session with exercise IDs, ordered recorded lines and segments, exact timing, immutable plan snapshots, actual and planned sauna rounds, assessment presence, and an integer revision token. Creation requires a UUID recording key and fingerprints the complete request: identical retries return the original result without achievement, routine or notification side effects; divergent payloads and keys from app-created recordings conflict. Coach replacement sends the full workout, its unchanged recording key and the latest token; every app or Coach edit increments the revision under the user's row lock, and a stale edit fails before changing the workout or deleting an assessment. Successful create or replacement invalidates the assessment for the affected date, then follows existing personal-record and routine behavior. A workout edit does not alter future plans or sibling sessions. The ordinary app workout JSON keeps its existing shape.

For a new completed-log exercise ID, `getActivePlan(WORKOUT, exerciseQuery=<name>)` returns only case-insensitive name matches, at most 20, without the large weekly plan. Queries shorter than two characters or matching more than 20 exercises require refinement. Omitting the query preserves the complete weekly plan and catalog for plan edits. Workout `startTime` is local `HH:mm`; optional `endTime` is an absolute ISO-8601 instant with `Z` or an offset, so a bare clock time is invalid. Omit `endTime` when only local time is known and preserve an existing full value on edit.

When a user preloads a recorded workout from a planned session, the recording stores the selected session name and target values as an immutable snapshot. It has no live link to the plan; later plan edits, renames, reordering, copying, or deletion do not change recorded evidence.

Validation covers MariaDB migration/persistence, ownership, concurrent creation, immutable archives, snapshot preservation, target rules, stale/confirmed writes, context privacy, shared workout-editor regressions, and responsive browser workflows. Release acceptance includes the artifact gate, production verification, and private GPT publication with read/edit acceptance.

The private GPT editor enforces 30 operations. Weekly workout editing extends getActivePlan/updateActivePlan with target=WORKOUT; absent target or COACHING preserves the original coaching-plan contract. The backend dispatches by target and validates each request independently.

## Vite build migration

The public Coach entry URL is now configured with `VITE_CHATGPT_COACH_URL`; the saved GPT URL and Coach domains, context, Actions, instructions, privacy, and reflection contracts are unchanged. No private GPT publication is required.

## Recorded workout timing

Recorded workouts optionally store local start time and elapsed session minutes. Users may enter a total or a complete warm-up/training/stretching breakdown whose sum determines the total; rest belongs to each phase and explicit zero means skipped. Existing entries remain unknown. TRAINING and workout-assessment context expose these fields through existing Actions, with full-session timing retained for filtered comparable workouts. Exercise-duration metrics, personal records, reflections, ownership, and workout-plan contracts remain unchanged. Timing edits follow existing assessment invalidation. Deploy the application before separately publishing and verifying the private GPT schema/instructions.

## Multiple recorded workout sessions

Each workout row is an independent session; dates and start times may repeat, and missing times remain valid. Diary/dashboard order is date, known start time, then creation order, with untimed sessions last. The dashboard lists all selected-day and previous-week sessions, offers independent add/edit/delete/rate actions, and sums logged duration with an incomplete marker for missing durations. Same-day preloading copies exercises without timing. Existing exercise-metric exclusions, personal-record sources, weekly plans, and reflection JSON shapes remain unchanged; session counts are not training-day counts.

Workout responses, Coach TRAINING, and assessment context carry an immutable opaque sessionReference, an explicit privacy exception limited to session selection; database/account identifiers remain excluded. Existing assessment Actions accept an optional sessionReference query parameter. Date-only calls work for exactly one session and otherwise return HTTP 409 with owner-scoped choices; writes retain confirmation and stale-context protection. Charts and weekly summaries retain every session sharing a date. Deploy the application before separately publishing and verifying the private GPT schema and instructions.

## Workout phase timers

App-only warm-up, training, cardio and stretching timers retain one account-scoped draft in the current browser, recover from closure, and exclude stopped gaps. Saved timing includes separately recorded `cardioMinutes`; legacy training may include cardio and null cardio means not separately recorded. Four-phase totals include rest and round each accumulated phase up to whole minutes. Timers and drafts are not shared with Coach; only saved timing extends existing TRAINING and assessment context. No Actions are added, reflection JSON and exercise metrics remain unchanged, and timing edits retain assessment invalidation. Publish the updated private GPT schema/instructions separately after application deployment.

Guided workouts automatically time the phase of the current set and switch phases after completion, including alternating superset rounds. Optional rest starts only on request, adds to the current phase and total, persists through reload, and remains in overtime until Continue; rest is excluded from exercise time. The final set opens the completion screen without a new rest choice; legacy saved final-set rest continues the completed phase clock without restarting an exercise timer. Pausing the phase timer also pauses rest. Plan exercise rest overrides the default: zero for warm-ups and stretching, otherwise the existing normal preference, initially 60 seconds. Current-workout adjustments remain local, zero skips the choice, and active rest supports 30-second extensions. When a standalone set has positive rest and more work follows, completing it opens the rest choice. Within a superset round, completing a set advances directly to the next exercise. Between rounds, Continue and Rest 1 min appear inline. Before a different exercise starts, a five-second Get ready countdown follows any chosen rest. Start now ends preparation immediately. Preparation is excluded from active exercise time. Current exercise records appear beside applicable set fields, and the next preview includes saved targets. Guided drafts saved before automatic timing remain untimed so their earlier phases are not mistaken for skipped phases. These display changes remain app-only and add no Coach schema or instruction changes. The dedicated `/workouts/guided` page shows current and actual-next pictures, names, set numbers and targets; new work without an original target is marked unplanned, and exercise explanations open from Details dialogs with their type. Rest now opens the current exercise’s rest duration. Start rest remembers the duration for this exercise in this workout and starts the timer. Cancel keeps the previous duration and the set in progress. Continue resumes the same set with its active elapsed time preserved, including after dismissal or reload. It remains available with zero normal rest and uses the existing pause, extension and overtime controls. Today’s plan and the workout editor show estimated total duration and finish together before starting. Guided mode pairs time remaining with the estimated finish and shows one clock for the current action. Applying edits and completing work update the forecast. Completed sessions show zero remaining alongside the recorded finish time, including after reload. Timed exercise intervals count down against the editable duration and show overtime when exceeded. Rep and breath sets show active elapsed time. Rest and preparation use their own countdowns. Timing details includes total, phase and exercise elapsed, saved targets and set estimates. The original workout estimate is captured when a new draft starts and persists through edits. Earlier drafts omit it when unavailable. Rest and pauses freeze active set time. Minimize retains floating controls and ownership; Close retains the resumable draft while releasing editing and wake lock. Neither pauses the timers.

## Stretching breath counts

Stretching entries choose Time or Breaths per exercise in a workout, saved set, or weekly plan; all holds share the unit. Existing entries remain timed. Breaths are positive whole counts of an inhale and exhale, never converted to seconds or included in session timing, training metrics, personal records, or assessment demand. Saved sets remain private and app-only; applying them copies values without changing existing exercises.

Existing Coach workout-plan read/edit and assessment data include `stretchingUnit` and hold `breaths`; retain the complete confirmed replacement and update-token rules. General TRAINING stretching names, reflection contracts, domains and Action count are unchanged. Deploy application support before separately publishing and verifying the revised private GPT schema/instructions.


## Daily workout counts and assessments

Daily alignment uses outstanding dated sessions in the same planning week. A recorded workout can fulfill one occurrence early or late. The frozen weekly reflection context in schema 13 records credited scheduled and actual dates, measured completion, outstanding occurrences and dates with unavailable plan evidence. New reports use these dated facts in Training and recovery. Older reports retain their original evidence. The [workout rating rules](workout-rating-rules.md) describe matching, scoring and training demand.

Training dates count once in dashboard attendance metrics and charts; workload sums all sessions with existing exercise exclusions. Sessions remain independently editable and retain their timing, notes, and identity. Dashboard and diary show one assessment and Rate day action per date; diary pagination counts complete dates.

Assessment context resolves the workout-plan version covering the selected Madrid day. The review date prompts the user to revisit the plan. Active commitments continue until edited, replaced or archived. Return unavailable evidence when the earlier targets cannot be reconstructed. Whole-day adherence requires targets known for the whole day. Same-day creation, changed targets, archival and overlapping lifecycle candidates are AMBIGUOUS. An edit that only postpones review preserves known targets. A gap before the earliest surviving version is HISTORICAL_VERSION_UNAVAILABLE. Creation or a change at the selected midnight and archival at the next midnight can cover the whole day. User-entered session clocks and log times cannot reconstruct missing intentions. AVAILABLE evidence includes the rest state, notes and every session and target. Other states omit the expected day. WORKOUT_PLAN describes current intentions.

Planned `sessionKey` and recorded `plannedSessionKey` use the saved session name plus a canonical multiset of target exercises and segments, exercise type/metric/unit, superset membership and ordered sauna rounds. They ignore catalog IDs, descriptions, group UUID spelling and decimal scale, and compare legacy missing/null stretching units as SECONDS without changing stored snapshots. Coach consumes each matching occurrence once; repeated or unnamed sessions still require separate recordings. Snapshot identity establishes intended work, never actual completion: compare every required set/metric, skipped marker and sauna round against actual evidence, distinguishing completed as planned, changed, partial/skipped and unrecorded work. Extra work cannot replace an unmatched planned session; manual or uncertain provenance prompts a question when material to scoring, without giving or mentioning any numeric score (including provisional, illustrative or rejected examples) before clarification. Missing records are unknown rather than proof of failure; no-workout dates remain outside the saved-assessment endpoint.

The daily token also binds applicable weekly-plan identities, update tokens and lifecycle timestamps. Saving re-resolves this evidence under the existing owner lock; a changed weekly plan rejects the stale proposal. Recorded targets and completed workouts are never rewritten or reconstructed. Deploy the API before publishing the paired Coach schema/instructions and verify the reopened published configuration separately from fresh read-only conversations.

Assessments are unique by owner and date. Migrate ratings only for single-session dates; multi-session dates require reassessment even if only one session was rated. Adding, editing, deleting, or moving a session clears the affected dates’ ratings. User locks serialize mutations and confirmed assessment saves; an opaque workoutContextToken covers the complete session membership and timestamps, alongside the existing planUpdatedAt check.

Existing assessment Actions target dates without sessionReference; old session-targeted calls fail with reload instructions. Assessment context groups every current session and up to three compact comparable days within 90 days. Prior comparisons omit notes, exercise descriptions and repeated plan targets. TRAINING.days groups sessions under one date and one optional assessment. Reflection input/output and session workload rules remain unchanged; no domains or Actions are added.

Validate migration, ownership, daily grouping, stale proposals, concurrent edits, complete-date pagination, responsive controls, and reflection compatibility. Deploy the application before separately publishing and verifying the updated private GPT schema and instructions; publication remains pending for this change.

## Mood comments in daily reflections

DAILY drafts consider dated mood scores, periods and comments together, selected day first and relevant recent notes when useful. Treat comments as user reports and mention them when they change a supported insight or next action; contradictory evidence stays mixed or uncertain. Do not invent notes or causes, force a mood paragraph, quote unrelated private text or use later evidence. Existing detailed context already exposes `period`, `value` and `note`; no API, schema, frontend or stored-reflection change is required.

Preserve the selected-date cutoff, compact DAILY field limits and save contract. Validate with `scripts/check.sh frontend check:coach`, review the instruction budget and unchanged 30 Actions, then publish the private instructions and independently verify exact saved configuration and fresh read-only [mood scenarios](coach-gpt.md#mood-comments-in-daily-reflections). No application deployment is needed.

## Recognizing improving patterns

Before advice or reflections, compare recent and earlier comparable periods and acknowledge supported improvement alongside remaining concerns. A mild recurrence after earlier moderate symptoms does not erase improvement; distinguish symptom locations, explicit pain-free check-ins, severity, frequency, and recording coverage. Use dated evidence and preserve existing missing-data semantics, historical cutoffs, reflection fields, and warning lifecycle rules.

When back-pain check-ins are relevant, use the HEALTH_EVENTS logging instant and each returned workout’s relation, including workouts spanning midnight. Report a check-in after one session and before another as logged between them. Backdated entries and incomplete session times leave the affected order unknown. Timing alone cannot establish symptom onset or cause; no additional form question is needed.

This changes private GPT instructions only; Coach domains, context, Actions, schema, persistence, and privacy boundaries remain unchanged. Validate the instruction limit and [progress comparison scenarios](coach-gpt.md#progress-comparison-acceptance-scenarios), run the release gate, then publish the private GPT instructions and verify fresh hypothetical conversations without production health writes. Repository checks alone do not verify live Coach behavior.

## Shared meal ratings

Home → Status shows each selected-date meal's saved score, using its meal name and snack sequence, with unrated meals kept distinct. Status and Nutrition share loading and refresh; pending, failed and empty reads remain distinct. Nutrition keeps its individual scores and daily average; Coach writes and reflection contracts remain unchanged.

Manual and Coach meal scores share an integer 1–10 scale; migrate existing 1–5 ratings proportionally and preserve unrated meals. Coach meal creation includes its optional rating in the same confirmed meal write; propose the score and brief reason using the meal, recent dated meals, PROFILE and ACTIVE_PLAN. Full meal updates preserve the rating when omitted and replace it when supplied. Never create a meal and then rate it with a second write. For existing meals, reuse `updateMeal` with `target=RATING`, immediate exact confirmation and ownership checks, changing only the rating. `getMeals` returns the persisted score; the Calories panel shows the selected date’s average and rated-meal count. Home offers one copied Coach prompt to rate every selected-date meal, including existing ratings. Show all exact meal-score proposals together, ask whether to save the full list, and get one immediate confirmation before writes. Update meals individually, read back and report saved/unsaved scores; stop on the first failure without rollback or a full-success claim. The Actions do not provide atomic batch writes. Keep 30 Actions, fasting, reflection and privacy contracts unchanged. Deploy the application before separately publishing the updated private GPT schema and instructions; verify read-back under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Coach configuration validation

The supported schema contains 30 Actions; sleep reads use getHealthEntries(entryType=SLEEP) with records under entry, including entry.id for updateSleep. Dedicated backend sleep routes remain compatible. Coach Notes, createSleep and updateSleep remain available.

`check:coach` validates YAML and duplicate keys, unique operation IDs, local references, the 30-operation budget, 300-character operation descriptions and the single 8,000-character instruction block. Lint and production builds run this check; publication requires it too. `test:coach` covers the limit boundaries and malformed configuration. Successful validation/publication does not prove connectivity: verify fresh catalog, generic sleep and daily assessment reads separately under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Meals and Workouts in saved reflections

New daily reflection writes require `meals` and `workouts`, each with a nonblank `summary` (1–200 characters) and `nextAction` (1–120). Validate both sections before replacing any existing record; missing, null, blank or oversized sections reject the entire write. Legacy reads may omit either; weekly writes use their independent contract. Four nullable columns preserve old records without backfill. Replacement for a date replaces these fields too; the detail/save response and recent-reflection Coach context expose them, while archive summaries retain their existing shape.

Retrieve NUTRITION for `detailedStart` through `selectedDate` before drafting; use logged balance, portions, food variety and available macros, explicitly distinguishing partial or missing evidence. Use comparable recorded workout consistency and progression; recovery comments need recorded support, not scores or medical conclusions. Historical reflections exclude later evidence. Each domain has one summary and one next action, without repeating the general insights or actions. Eligibility, ownership, consequential approval, plan progress and privacy rules remain unchanged; no Actions are added.

Render compact Meals then Workouts cards after the reflection header/optional plan rating and before the general insights. Reuse the reflection palette, card spacing and semantic headings; two equal columns on desktop stack at the existing mobile breakpoint. Omitted sections produce no empty cards.

Validate nested DTO limits, save/read/replacement, legacy migration/persistence, recent context and ownership, then responsive reflection journeys at 1280/390/320px. Run the complete release-artifact gate for the shared contract. Deploy application support before separately publishing the private GPT schema/instructions; verify live behavior under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Scale screenshot transcription (#405)

Automatically transcribe readable scale weight, body-fat and total-muscle measurements; do not require manual re-entry. Normalize decimal commas and mass units to kg, convert total-muscle percentage with `weight kg × muscle % / 100` and fat mass with `fat kg / weight kg × 100`, then round half-up to two decimals. Prefer displayed target units, clarify true conflicts and missing/unreadable/ambiguous values or dates, and never substitute skeletal muscle or fat-free mass for total muscle.

Show the date, three values, units and conversions before immediate exact confirmation. Save via `createHealthEntry(WEIGHT)` and verify the same date/values via `getHealthEntries(WEIGHT)`. Scale transcription is permitted; body-photo estimation and photo writes remain prohibited. Clarify units in the generic and dedicated weight write schema descriptions without changing Actions, endpoints, fields, types, validation, backend, storage, historical data, privacy or confirmation rules.

Validate with `scripts/check.sh frontend check:coach`, then `scripts/check.sh backend test --tests '*ChatGptCoachActionControllerTest'`, and review documentation links/commands and `git diff --check`. Retain 30 Actions, operation descriptions at most 300 characters and one instruction block at most 8,000 characters. After application deployment, separately publish the private GPT and verify the [scale screenshot scenarios](coach-gpt.md#scale-screenshot-acceptance) in fresh conversations; repository checks alone do not establish live acceptance.

## Oversized reflection context refresh (#404)

When a combined reflection-context refresh exceeds the Action response limit, continue through the existing `getHealthContext` Action using only the domains needed for that reflection, one domain per call. Every call must reuse the original inclusive `from` and selected reflection date as `to`; never advance the cutoff to today or substitute a newer date. Other Action errors keep the existing configuration-failure behavior. Preserve the 30 Actions, endpoints, response contracts, data coverage, confirmation and privacy rules.

Validate the Coach schema/instruction limits, then publish the private GPT configuration and test oversized-refresh recovery in a fresh read-only conversation. Confirm each domain call uses the same date cutoff and that the Coach completes the reflection draft; do not create or update a production reflection during hypothetical testing.

## Nightly sleep minimums (#403)

Show each recorded night’s time in bed and total sleep against personal minimums of 7 and 6 hours. Evaluate the exact elapsed seconds before display rounding, report each threshold separately, and mark the combined goal met only when both thresholds are met. Missing records or missing duration evidence remain unknown. Apply these personal minimums to every sleep interpretation: save feedback, later reads, trend commentary, daily/weekly reflections and duration-based warnings. The composite sleep score uses the same inclusive duration minimums without an upper time-in-bed limit; total sleep, efficiency and midpoint regularity remain independent criteria. A score remains an assessment rather than a nightly goal result.

Expose `timeInBedSeconds`, `minimumTimeInBedSeconds` (25,200), and `minimumTotalSleepSeconds` (21,600) in Coach RECOVERY context. Use the existing RECOVERY minimum fields in GPT instructions and require per-date raw-second comparisons (supplied seconds for pre-save drafts and immediate post-save feedback without a prerequisite lookup; dated RECOVERY retrieval for later interpretation), separate from period averages and trend scores, while acknowledging improvement when either target remains unmet. The 6h34-asleep/7h35-in-bed example meets both minimums and has no total-sleep deficit. When both minimums are met, ordinary record feedback must not add generic higher-duration warnings, ideal-duration caveats or nudges; explicitly requested broader duration advice and independent efficiency/midpoint findings remain available. Preserve recorded health data and historical reflections; reassess an affected active warning only through its existing dated/latest-version resolve flow, leaving unrelated warnings intact.

After extracting a sleep image, bind total asleep only to the six-hour minimum and time in bed only to the seven-hour minimum. A fresh GPT-6 Instant pre-save probe misread an image showing 6h49 asleep as 11 minutes short of seven hours; the same image at Medium used the correct minima but added a positive goal delta. Recheck the original image at Instant with the exact save request and a separate normal-feedback request, inspect both complete responses, and make no health write. Preserve real shortfalls, unknown values, independent efficiency and midpoint findings, and broader duration advice when expressly requested.

Validate exact thresholds, just-below values that round to the threshold, more than nine hours in bed, missing records, Coach JSON context, and responsive dashboard/history views. Run focused frontend E2E and Coach checks plus the backend context test, then deploy the application and separately publish the private GPT configuration.


## Weekly training balance (#413)

Workouts → Training balance counts each saved TRAINING REPS/SECONDS segment once using the current editable primary muscle classification. Dated planning weeks in Europe/Madrid include every saved session and exclude cardio, warm-ups, stretching, sauna, plans and drafts. Historical views update when classification changes; recorded workout and plan snapshots remain unchanged. This app-only feature adds no Coach domains, context fields, Actions, schema or GPT instructions; weekly summaries, reflection contracts, workload calculations and privacy behavior retain their existing meaning. No private GPT publication is required.

## Reflection save Action import (#415)

The GPT importer requires an explicit object request root and concrete properties in reflection write sections. Expose the daily/weekly property union at the existing `saveReflection` root while retaining its `oneOf` contracts, date/target routing and consequential approval. Make Meals/Workouts write sections concrete and nonnullable with the existing 200/120-character limits; preserve nullable legacy reads, backend validation, ownership, persistence, domains, 30 Actions and privacy.

Validate the importer shapes and contracts through `test:coach`, `check:coach`, lint and the existing reflection Action controller tests, then run the complete release-artifact gate. Verify the candidate in the GPT editor without publishing during pre-release QA; after application deployment, separately publish the schema and verify fresh read-only overview/context/save availability. Save/read-back acceptance requires an exact confirmed proposal under the [live acceptance policy](coach-gpt.md#live-acceptance-policy). See [the importer evidence and acceptance](coach-gpt.md#reflection-save-importer-failure-415).

## Longer general DAILY next action

Allow one DAILY general `nextActions[0]` up to 200 under the DTO `@Size` and imported Action `maxLength`; retain 120-character positive signals, watchouts, plan rationale and Meals/Workouts actions, and keep WEEKLY unchanged. The general action is stored in the existing JSON text column, so no migration is needed. Coach aims for 160 characters and counts the exact final DAILY JSON before proposal and save. A changed proposal requires fresh exact confirmation; rejection never mutates the reflection or sends a success notification. Verify ASCII 200 acceptance/readback, 201 rejection and unchanged adjacent limits in DTO, controller, MariaDB and schema tests, then deploy the shared contract and separately publish and read back the private GPT. A fresh dated Coach probe remains read-only; user-intended live reflection writes follow the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Food nutrients (#304)

Track vitamin D (µg), total omega-3 (mg), magnesium (mg), provenance and estimates on independent food snapshots and references. Coach researches or infers missing values before confirmed writes; existing FOODS/DISHES/NUTRITION and meal Actions expose values and coverage. Keep 30 Actions, existing privacy boundaries and reflection JSON. See [food nutrients and historical migration](../food-nutrients.md). Deploy and backfill before separately publishing and verifying the private GPT configuration.

The later Fiber completion repairs the selected October 24, 2026 current and prior 30-day windows from frozen, owner-scoped catalog, meal and recipe occurrences. A reviewed matching product label or USDA composition supplies each missing reference; uncertain product formulations, ingredient proportions and portions remain explicit estimates. The guarded transaction checks every old row, updates only missing Fiber value/reference/source/estimate fields, preserves known values and unrelated nutrients, and accepts exact replay without rewriting timestamps. Verify fully covered current/prior means from fresh production readback.

Future new or changed confirmed Coach food, meal and reusable-dish writes require sourced consumed and reference values for calories, macros, vitamin D, magnesium, independently researched total omega-3, EPA+DHA, ALA and Fiber. Use matching exact data first, then cited comparable-food, ingredient and portion estimates with uncertainty marked; do not infer subtypes from total omega-3. At the Coach boundary, reject missing values, source or estimate flags, and any submitted value that differs from its authoritative reference scaling. Preserve nullable manual and legacy reads; an exact ordered legacy food list may pass unchanged on a metadata-only update. Full meal replacements require top-level `nutrientSchemaVersion: 2`; recover from a missing-marker rejection by correcting the same confirmed request shape. Publish the matching private GPT schema/instructions after the application release, then verify a fresh no-write proposal for a saved food plus a genuinely missing food, including researched estimates, source and reference arithmetic. The [Fiber delivery record](../food-nutrients.md#fiber-completion--october-25-2026) keeps database, application and GPT evidence separate.


## Actionable reflection validation

Keep compact daily limits and the separate weekly contract. Reflection request validation returns field paths and constraint messages without rejected values; no invalid save reaches persistence or success notifications. Coach checks the complete final payload before confirmation and, after a validation rejection, explains the issue and obtains fresh exact confirmation of a corrected proposal. Preserve historical cutoffs, mandatory Meals/Workouts, legacy reads, all 30 Actions and the 8,000-character instruction ceiling. Deploy the backend before separately publishing the schema/instructions; use the [reflection validation scenarios](coach-gpt.md#reflection-validation-acceptance) and record live acceptance separately from repository tests.

## Guided exercise estimates

Workout forecasts use the catalog estimate per set (1:00 to 3:00 in 30-second increments). Unconfigured stretching defaults to 1:00 and other non-cardio exercises to 2:00. Cardio uses the entered interval duration. Timed holds keep their prescribed countdown. Guided drafts capture the estimate when started and retain it across edits and reloads. Coach continues to receive the actual recorded metrics.


## Personal in-shape duration

The account's configurable body-fat limit and selected-date Home duration are app-only. The authenticated application profile DTO includes the preference; the explicit Coach `ProfileData` mapping, Actions, schema, GPT instructions, reflection contexts and stored snapshots remain unchanged. No private GPT publication is required.

## Weekly workout activity

New immutable weekly snapshots (schema v7) capture nullable strength, cardio and stretching session counts, active cardio seconds and duration coverage for each Saturday–Friday current, previous and matched 364-day period. Each session counts once in every type with non-skipped performed work: TRAINING REPS/SECONDS for strength, TRAINING CARDIO for cardio and STRETCHING (including breath-counted holds) for stretching; categories overlap and multiple exercises of one type still count once; same-date sessions remain separate, warm-up-only and sauna-only records are excluded. Sum actual non-skipped CARDIO durationSeconds once independently of session category; missing duration makes coverage partial, and 90 seconds displays as 1.5 minutes. Plans, strength time, breaths, rest and phase clocks never supply cardio time.

The saved-detail three-period layout groups Workout activity with current values primary, dated comparisons, explicit units and partial coverage beside cardio time. Its total-session headline is removed; distance, workout energy and strength volume remain in the app. The compact email instead shows a single table with total sessions, independent strength/cardio/stretching counts and active cardio minutes. Mobile values stack with their period labels through 760px. Legacy missing fields stay Not available without history reconstruction or zero substitution; newly captured empty periods represent zero recorded activity. Existing Coach weekly context/schema/instructions expose these fields through the same 30 Actions. Deploy before publishing the private GPT update; verify reopened published configuration and fresh read-only scenarios in [Coach acceptance](coach-gpt.md#weekly-workout-activity-acceptance). This source change does not establish production or publication acceptance.

Schema v7 changes category semantics without changing API fields, cardio duration or other workout metrics. Existing snapshots retain their saved counts; only the explicitly authorized summary ending October 23, 2026 is eligible for the targeted administrative repair described in the project guide. Its reflection, unrelated evidence, timestamps and delivery state remain unchanged.

## Coach reusable dish writes

Route saved reusable dishes through the existing typed health-entry Actions with `DISH_RECIPE`. The editable read lists only the authenticated user's recipe IDs, names, serving yields and complete ordered ingredient snapshots without a date range. The other seven entry types retain required bounded date ranges. Creation and full replacement use `DishRecipeService` validation, owner checks and exact confirmation, return the saved recipe, and link success notifications to Nutrition → Dishes. Ordinary DISHES context remains identifier-free, and the Action count remains 30.

Consumed foods use the existing meal Actions. Coach must read a saved recipe or meal before replacing it, preserve all unchanged ingredients or meal items and metadata, show the complete proposed record for immediate exact confirmation, then read back the saved result. Recipe edits do not change historic meal snapshots. Deploy the application before publishing the matching private GPT schema/instructions; use candidate confirmed-write tests and read-only published-GPT routing probes when production push side effects cannot be reversed.

## App Actions and frozen weekly nutrition

Manual Action attempts stay separate from Coach plans, routines and reflection storage; no Coach operation or ACTIVE_PLAN field is added. One semantic mapper supplies app/HTML/plain-text recommendations and owned opaque activation links. See [Actions](../actions.md) for date, history and identity rules.

New weekly summaries freeze all three periods of nutrient intake, eligibility, coverage/estimates, current targets and exact dated allocations. Targets describe settings captured when saved, not historical goals. Legacy snapshots remain unchanged. Deploy backend support before publishing the optional WEEKLY schema, then compare live configuration hashes and verify fresh read-only context.

## Proportionate feedback for isolated poor nights

With fully covered healthy seven-day sleep results and an existing healthy longer-term trend through the selected date, briefly acknowledge an isolated nightly miss without a plan-score penalty or concern escalation solely for that night. Apply the rule to the title, summary, score rationale, watchouts and next actions; keep the actual nightly result, repeated/worsening evidence and other supported concerns accurate. Missing broader evidence stays unknown. Preserve nightly minima, server-derived warning goals and separately dated current warning evidence; no historical reflection rewriting. Verify the [fresh published scenarios](coach-gpt.md#isolated-poor-nights) and exact saved private GPT configuration.

## Improving trends with unmet goals

Acknowledge supported improvement in reflection summaries and plan-progress rationales even while goals remain unmet. Compare equivalent dated metrics and coverage; calorie direction compares the raw, fully covered seven-day mean with the seven-day window ending one day earlier, under the same goal. Put the direction and remaining gap in `metricsReview.shortStatus` itself (aim for 100 characters; at most 120), for example: “Calorie average is improving but remains above goal.” Stable and worsening evidence receive accurate wording; missing or incomparable evidence supports no invented trend or score. Prefer keeping numeric evidence in Current/Goal and using the short sentence for direction and the remaining unmet goal; any included figures must still fit the 120-character cap. Improvement never overrides server-derived `NOT_MET`. Preserve the compact Current/Goal display, historical reflection cutoffs and separately dated current warning reviews; do not rewrite saved history.

Verify [fresh published scenarios](coach-gpt.md#improving-trends-with-unmet-goals), exact saved private GPT configuration and fixture-backed current/saved warning rendering at mobile and desktop widths. The existing app, API and warning lifecycle need no change.

## Guided review timing corrections

Guided review reuses the manual timing controls for all four phase totals and start/end clocks, deriving session minutes from phases plus sauna rounds. Apply updates the authoritative paused phase timer and saved timing; Cancel, Escape and Close discard the buffer. Unchanged phases retain measured seconds, and exercise/set measurements, content and planned targets remain separate. Corrections survive reload and final Save with the existing Europe/Madrid end-time contract. This is app-only: Coach receives the saved timing through existing TRAINING/assessment fields; Actions, GPT instructions, privacy and reflection contracts are unchanged, so no private GPT publication is required.

## Switching workout recording modes

**Continue manually** carries the active recording into the manual editor. **Return to guided mode** applies manual edits and opens the next unfinished set. A completed workout returns to its saved review. Both editors use the same recording key, exercise and phase times, planned targets, and completed or skipped sets across reloads. During a transfer, the destination editor acquires ownership and stores the draft before the source is retired. The final save uses the existing workout and Coach TRAINING contracts.


## Selected-date dashboard evidence

Daily Sleep values use the exact selected-day record, with Not recorded for missing days. Last Weight, Last Pressure and Latest Lipid Panel use the latest measurement through that date and retain its actual date, even without enough trend evidence. Body trend windows and streak durations use the selected cutoff; loaded body and sleep trends recompute on navigation. The audit retains already-dated mood, back pain, nutrition, routines, actions, workout and Coach summaries; explicit current Coach warnings, all-time records and independently selected Monthly/Year/All history charts keep their separate scopes. This is app-only selection/rendering: no health-record writes, API/schema, GPT instructions, reflection, assessment or privacy change is needed. Application deployment and read-only historical-date acceptance are sufficient.

## Decision history deletion

The app supports confirmed deletion of owned wins and misses. Deletion removes the live DECISIONS entry and recalculates counts, rates and streaks on subsequent reads; it preserves saved reflections and weekly snapshots. Linked 15-minute pauses retain their lifecycle, answers and timestamps with a null decision reference, and completed-action retries never recreate the deleted decision. Coach Actions, schema, instructions and privacy boundaries remain unchanged; no GPT publication is needed.

## Reliable daily reflection saves

Daily plan-progress rationales allow 500 characters in storage and the API; Coach drafts aim for 400. DAILY accepts optional `confirmed:true` and rejects false, while older callers may omit it; WEEKLY still requires true. Keep exact proposal confirmation, paired score/rationale validation, other compact limits and atomic current warning review. Deploy the widened column and backend before publishing the matching 30-Action schema and instructions. Verify 500/501 boundaries, omitted/true/false confirmation, preserved history, mobile/desktop wrapping and an explicitly authorized existing-reflection update through the published Coach with independent readback.

## Complete meal proposals without estimate opt-in

For new or changed meal foods and recipe ingredients, retrieve DISHES and targeted FOODS first, then automatically research missing nutrients and use defensible cited comparable-food estimates. Complete every food’s consumed/reference values, source and estimate flags, reconcile totals and validate the whole body before the exact final save proposal; do not stop to offer research or ask permission to estimate. Bundle only material unresolved identity, quantity, duplicate or conflicting assumptions. Preserve supported zero versus unknown, independent total omega-3/EPA+DHA/ALA, reference scaling, nutrientSchemaVersion 2, confirmation and saved readback; never invent values or silently rewrite history.

Reusing a catalog food in a new meal creates a new food snapshot: preserve known values and research its missing fields. Retain legacy nulls only for unchanged items in an existing meal edit. Total omega-3 needs its own source; an estimated subtype is not evidence of that total.

The instruction block and existing meal Action/schema descriptions carry this preparation workflow. Prefer directly reported whole-food ALA and total omega-3 before proxies; verify cited inputs and scaling, aim for source strings of at most 350 characters within the existing 500-character limit, and repair the complete schema projection before presenting it. Description changes preserve every field, type, requiredness rule, endpoint, consequential flag and all 30 Actions; no application deployment is needed.

Validate the instruction budget, Coach schema checks and parsed schema equality after excluding description fields, then publish the private GPT and independently compare saved/live instructions, schema, privacy and authentication. Test fresh read-only drafts on actual Instant and Thinking Medium settings. Cover the reported nine-food dinner after its product/portion clarifications, saved catalog foods with missing micronutrients, new branded/generic foods and genuinely ambiguous portions; no artificial meal write is required.

The November 7 publication passed configuration verification but not the complete behavioral matrix: Medium passed a two-food proposal; both settings still stopped on the clarified nine-food meal, and Instant retained an unsupported total-omega-3 inference. See the [verification record](coach-gpt.md#proactive-meal-preparation-verification--november-7-2026). A source-backed preparation service is a broader implementation requiring review of provider coverage, nutrient-specific comparable mappings and API integration before a new backend/deployment plan; the current guidance changes do not establish that capability.


## Limited-search meal estimates

The approved instruction-only recovery uses saved foods and recipes first, then at most one external search query per food with missing values. Read useful results and finish with reasonable sourced similar-food estimates when exact values are not readily available; no repeated precision searches, estimate opt-in or partial proposals. Correct arithmetic before the full proposal, keep independent nutrient meanings and existing source/flag/confirmation contracts, and ask only for material unresolved identity, quantity, conflicts or a genuinely unsupported comparison. Catalog Actions do not consume the external-search budget.

Verify two fresh original nine-food requests on each actual Instant and Medium setting, plus catalog gaps, unavailable brands, ambiguity and implausible protein. Check calculations, source attribution, the search budget and exact Action arguments. A temporary historical meal save/readback/delete is authorized with catalog additions disabled; baseline and verify cleanup of data and test notifications, recording any irreversible push delivery. Preserve the original conversation and real meals.

Keep 30 Actions, instructions at most 8,000 characters, operation descriptions at most 300 characters and identical parsed API structure after removing descriptions. Validate Coach checks/tests and diff, commit/push, publish privately and independently compare saved/live hashes. No application deployment or backend service. Allow one evidence-driven follow-up revision; publication alone is not behavioral acceptance.

Version 171 is published and independently verified. Three of four fresh nine-food proposals passed structural/arithmetic audit; one Instant proposal omitted references and had inconsistent totals, and source/subtype handling remains incomplete. The wider edge matrix and temporary write were not attempted after this failure; all meals and foods remained unchanged. See the [verification record](coach-gpt.md#limited-search-meal-estimate-verification--november-7-2026). The user requested DEVELOPED workflow state with the unresolved acceptance findings preserved; no further instruction experiment or backend expansion is implied.

## Readable meal save confirmation

Prepare and validate the complete nutrient payload internally, retaining consumed/reference values, sources, estimate flags and bounded research. Show a concise summary of date/time, foods and portions, estimated calories/macros, any rating and material assumptions or catalog additions, then ask “Save this meal?” Do not ask the user to validate nutrient estimates. Show JSON only when explicitly requested; that request permits display, not a write. Clarify material identity/quantity gaps and require renewed save consent for a materially changed summary. Save the matching complete payload only after consent and read it back before reporting success.

This presentation refinement supersedes the older full-JSON display requirement. Existing nutrient-source acceptance limitations remain recorded; this change does not claim to resolve them. The backend, Actions structure and persistence contract are unchanged. Publish only the private GPT configuration and verify its exact saved/live hashes. Check fresh banana/kiwi and mixed-meal proposals on actual Instant and Medium, a material portion ambiguity and an explicit JSON request; require no write before consent. Read-only acceptance is sufficient for this display change, so do not create artificial health records.

## Indoor and outdoor walking

Walking split: existing workout catalog/search and saved-workout contracts expose Indoor walking and Outdoor walking. The assigned weekly Long outside walk rule uses recorded outdoor intervals over 40 minutes in one session; no new Action or GPT instruction/schema publication is required. Historical workout targets and archived plans remain unchanged.

## Per-exercise planned rest

Workout plan targets expose optional nonnegative whole `restSeconds` through app and Coach reads/writes, independently per exercise occurrence and session. Zero means no rest; absent/null uses zero for warm-ups and stretching or the existing normal preference (initially 60 seconds) for other exercises. Guided overrides stay in the local workout draft and preserve the saved plan and normal preference. Zero advances directly after completion; positive rest keeps the completed exercise’s prepared choice, and Rest now remains available at zero. Publish the additive Action schema; existing full-plan preservation and confirmation instructions remain applicable without changing the instruction block. Completed workout and reflection contracts are unchanged.

## Weekly review navigation and current actions

The saved report uses disclosures for both historical comparison periods and explains absent historical workout targets. It reads current actions for today in Europe/Madrid through the existing Actions API. Review cards are read-only. Home and Actions retain their controls. The layout and email presentation use the saved snapshot and existing Coach contract.

## Meal confirmation continuity

Meal preparation must finish the complete consumed/reference nutrient payload before offering a readable save confirmation. After confirmation, any remaining defensible comparable estimates are completed without another estimate opt-in or exact-brand verification pause, followed by the write and readback in the same turn. Material changes still require a revised summary and renewed confirmation; genuinely unsupported comparisons must name the food, nutrient and missing basis. An unattempted save is "not yet submitted", never an API failure.

Acceptance covers the reported multi-food lunch through clarification, complete proposal, one confirmation and Action/readback, plus new-food gaps, genuine ambiguity and changed-proposal consent. Preserve source honesty, independent omega-3 meanings, ten consumed/reference nutrients, one external search per food with gaps, 30 Actions and private authentication. Verify candidate behavior, saved/live publication and production persistence separately; the earlier limited-search and readable-summary checks do not establish this full journey. Live writes require reversible cleanup of every effect, including push notifications.

The meal estimate policy accepts food-specific model estimates after saved-reference lookup and bounded research, with explicit basis, uncertainty and estimate flags. It supersedes mandatory reported-zero and separate-isomer proof for approximate new/changed food proposals; actual source claims still require a source that was read. Preserve known labels, independent nutrients, matching references, arithmetic and consent. Do not backfill or relabel historical data.

Meal preflight uses enabled Code Interpreter with Decimal/HALF_UP scaling and sums before the readable proposal. Reuse that computed body for inspection and confirmation, preserve known reference values, disclose every catalog addition and keep registration false for uncertain matches. Verify the calculation capability in the saved/live GPT configuration.

## Salt nutrient

Food, recipe and meal contracts add salt grams with independent consumed/reference values, source and estimate flag. Version 3 replacements protect known salt from unaware clients; version 2 remains compatible for older nutrient fields. NUTRITION context and future weekly snapshots expose salt coverage and a WHO default limit strictly below 5 g/day or a personal override; partial below-limit evidence stays unknown and a known subtotal at/above the limit fails. Preserve historical snapshots and other nutrient semantics.

Deploy the additive application migration and complete reviewed owner-wide salt enrichment before publishing the matching private GPT schema and eleven-nutrient instructions. Verify exact saved/live configuration, private authentication and a fresh no-save meal proposal with salt/source/reference scaling. Salt research and unit conversion happen before confirmation; no extra estimate-permission step is introduced.

## Automatic ratings on recording

The backend now calculates each meal’s score and explanation and one goal-alignment and training-demand assessment for each saved workout day. This supersedes the original manual proposal and assessment invalidation workflows above. App and Coach share the recording services. A dated save may replace its earlier assessment. Recorded meals and frozen reflections retain their historical values. Weekly allocation may change affected automatic workout assessments when recorded sessions change. The private GPT reads the stored evidence and the current rules through `getRatingRules`.

See the [meal rating rules](meal-rating-rules.md) and [workout rating rules](workout-rating-rules.md).

## Saturated fat and meal quality

Meal, catalog and reusable-dish writes include saturated-fat grams for consumed and reference portions with provenance and estimate status. Version 4 guards replacement of known values. Coach uses the shared automatic score and explanation. Dated meal preferences govern usual main meals, portion size, saturated fat, spacing and bedtime. See [meal rating rules](meal-rating-rules.md) and [saturated-fat enrichment](../food-nutrients.md#saturated-fat).

## Preparing and confirming a meal in Chat

The private GPT and Chat plugin submit the corrected foods, saved recipe servings and ingredient totals to the same server calculation. Only a successful response supplies the preview ID needed to save. The preview shows the actual portions, local time, estimated calories, significant assumptions and catalog additions. A corrected total replaces the existing ingredient across all recipe servings. One confirmation consumes the fixed preview and reads the saved meal. A lost response can be recovered using its original creation key. Pending private previews expire after 24 hours and can be discarded without logging a meal.

For a standalone catalog food, the server uses its saved nutrient values and sources. A draft can fill missing values with sourced estimates on the same reference basis. If a substitution cannot be expressed as a saved recipe, the validation response explains how to retry with the foods actually eaten and each portion listed once. Ask for a missing food or portion only when the available information cannot identify it.
