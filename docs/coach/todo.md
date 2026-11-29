# Weight Control Coach TODO

Planning-week configuration applies to PROFILE/NUTRITION, routine evidence, TRAINING comparisons and reflections. Use the returned periods and report closing date, including short transitions. Dated calorie goals, rolling warning windows and saved reports retain their own dates.


This checklist implements [the Weight Control Coach architecture](plan.md) in dependency order.

Complete and validate one group before starting the next, and keep the existing reflection workflow operational after every group.

## 1. Shared health-data context

Dependencies: none.

- [x] Capture regression tests for the current reflection context, including detailed and baseline windows, year comparison, missing data, recorded zero calories, summarized workout data, and private-field exclusion.
- [x] Extract repository queries and response mapping shared by reflections and coaching into a focused `HealthDataContextService`.
- [x] Keep reflection eligibility, comparison calculations, persistence, and response JSON unchanged.
- [x] Keep photo paths and internal identifiers outside the shared health-data result.
- [x] Run the backend tests.

Definition of done: `DashboardReflectionService` uses the shared context layer, all reflection tests pass unchanged, and a generated reflection context remains contract-compatible.

Validation:

```bash
cd backend && ./gradlew test
```

## 2. Coach catalog and scoped context

Dependencies: group 1.

- [x] Define the catalog domain enum and DTOs for availability metadata.
- [x] Implement record counts and date coverage for every existing domain and `REFLECTIONS`.
- [x] Include blood pressure and lipid panels in `VITALS` availability and scoped context.
- [x] Add `GET /api/chatgpt-actions/coach/catalog` as `getCoachCatalog`.
- [x] Add `GET /api/chatgpt-actions/coach/context` as `getHealthContext` with required `from`, `to`, and `domains` parameters.
- [x] Limit scoped detailed retrieval to 90 inclusive days.
- [x] Include timezone, current local time, last completed date, completion state, and data semantics in the response envelope.
- [x] Include today’s recorded data in general coaching context without changing reflection completion rules.
- [x] Return only requested domains and exclude email, storage paths, authentication values, and unrelated records.
- [x] Add controller and service tests for catalog metadata, domain selection, range validation, today’s partial data, and empty domains.
- [x] Add the read operations and schemas to a new `docs/coach/coach-action.openapi.yaml` while keeping the existing reflection operations.

Definition of done: the private Action token can discover available data and retrieve a minimal domain-scoped context while the reflection endpoints still pass their regression suite.

Validation:

```bash
cd backend && ./gradlew test
```

## 3. Health constraints

Dependencies: group 2.

- [x] Add Flyway migration `V30__add_health_constraints.sql` with user ownership, type, title, details, source, dates, active state, timestamps, and useful user/date indexes.
- [x] Add the health-constraint domain model, repository, DTOs, and service.
- [x] Add normal authenticated list, create, update, and delete endpoints.
- [x] Add read, create, and update Coach Actions; require `confirmed: true` for writes.
- [x] Add `HEALTH_CONSTRAINTS` to the catalog and scoped context.
- [x] Add a Settings section for listing, creating, editing, deactivating, and deleting constraints.
- [x] Preserve source distinctions between self-reported information and clinician guidance.
- [x] Add GPT instructions to retrieve active constraints before potentially affected recommendations.
- [x] Add tests for ownership, active/date filtering, validation, confirmed writes, and response privacy.
- [x] Add an acceptance prompt where physiotherapist-prescribed exercises are not casually removed from the plan.
- [x] Run backend tests and frontend lint/build.

Definition of done: constraints can be maintained in the app or through confirmed Actions and consistently influence safety-sensitive coaching.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
```

## 4. Active coaching plan

Dependencies: group 3.

- [x] Add Flyway migration `V31__add_coaching_plans.sql` with one optional row per user.
- [x] Store the goal, JSON string lists for principles/priorities/actions, start date, review date, notes, and timestamps.
- [x] Add the domain model, repository, DTOs, and service for complete-plan reads and replacements.
- [x] Add normal authenticated read and update endpoints.
- [x] Add `getActivePlan` and `updateActivePlan` Actions; require `confirmed: true` and replace the complete plan atomically.
- [x] Add `ACTIVE_PLAN` to the catalog and scoped context.
- [x] Add a Settings editor that shows the complete plan before saving changes.
- [x] Include the active plan in reflection input and compare relevant actions without letting reflections modify it.
- [x] Add tests for the one-plan invariant, ownership, atomic replacement, confirmed writes, and reflection integration.
- [x] Run backend tests and frontend lint/build.

Definition of done: goals and agreed actions persist across conversations, can be edited in either surface, and are considered by advice and reflections.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
```

## 5. Meals, macros, and fasting

Dependencies: the meal-tracking foundation is independent; Coach integration depends on group 4.

- [x] Add Flyway migration `V27__add_meal_nutrition.sql`.
- [x] Evolve historical calorie rows into fixed Lunch and Dinner meals without changing daily totals.
- [x] Store meal calories and optional protein, carbohydrate, and fat values.
- [x] Support optional named dishes, derived meal totals, and reuse of prior dishes and meals.
- [x] Support one Breakfast, Lunch, and Dinner plus multiple numbered Snacks per date.
- [x] Add `fasting_periods` with start, end, and notes.
- [x] Add optional meal time, notes, and source fields for Coach-created entries.
- [x] Calculate daily meal calorie totals in the calorie compatibility service.
- [x] Preserve `GET /api/calories` reads as a compatibility facade for existing dashboard code.
- [x] Refactor reflection nutrition reads to use aggregated daily totals.
- [x] Add normal authenticated meal CRUD endpoints.
- [x] Classify clear fruit explicitly on new or changed Coach meal items even when their saved catalog food has fruit=false; retain an unchanged meal item's classification on update and reconcile the enabled fruit routine without historical backfill.
- [x] Preserve `/calories` and add fixed meal editing with per-meal macros.
- [x] Add fasting-period management and macro-completeness summaries.
- [x] Add `NUTRITION` catalog coverage for nutrition days, meals, macros, and fasting periods.
- [x] Add migration, ownership, aggregation, compatibility, and zero-calorie tests.
- [x] Add fasting, Coach write-confirmation, and macro-completeness tests.
- [x] Add meal duration, a 30-minute historical backfill, end-based automatic fasting, and matching Coach contracts.
- [x] Run MariaDB schema validation, backend tests, frontend lint/build, and relevant end-to-end tests.

Definition of done: historical daily totals remain unchanged, users can record fixed meals and optional macros, and the coach can answer meal, macro, and fasting questions from structured data.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 6. General Coach integration

Dependencies: groups 2–5.

- [x] Create `docs/coach/coach-gpt.md` with the complete coach configuration and instructions.
- [x] Complete `docs/coach/coach-action.openapi.yaml` with catalog, context, constraints, active-plan, nutrition, and existing reflection operations.
- [x] Give every operation a distinct, intent-revealing operation ID and concise description so the GPT can select it correctly.
- [x] Configure adaptive opening behavior for generic starters and immediate handling of specific requests.
- [x] Configure progressive retrieval: catalog first, then relevant domains, default 30 days, maximum 90 days.
- [x] Require immediate explicit confirmation before every write Action.
- [x] Add wellness, missing-data, image uncertainty, clinician-guidance, and no-diagnosis rules.
- [x] Rename `VUE_APP_CHATGPT_REFLECTION_URL` to `VUE_APP_CHATGPT_COACH_URL` in frontend, Docker, `.env.example`, and Ansible deployment variables/templates.
- [x] Add a global authenticated `Open Coach` action that opens the GPT in a new tab.
- [x] Preserve the Reflections route, archive, and date-specific create/update buttons.
- [x] Replace the long advice prompt with a short natural request and remove embedded reflection data from copied prompts.
- [x] Import the schema into the private Weight Control Coach GPT and keep bearer API-key authentication.
- [x] Verify reflection, advice, training-volume, constraint, active-plan, nutrition, and follow-up conversations manually.
- [x] Mark the old reflection GPT documentation and schema as superseded only after the coach schema works end to end.
- [x] Run backend tests, frontend lint/build, and relevant end-to-end tests.

Definition of done: the private Weight Control Coach handles reflections and flexible data-backed conversations without copied health summaries.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 7. Coach workout assessments

- [x] Expose recorded warm-ups to Coach workout context while excluding them from training metrics, personal records, and assessment demand.

Dependencies: groups 4 and 6.

- [x] Add a Flyway migration for one optional `workout_assessments` row per workout, with cascading deletion and a unique workout constraint.
- [x] Store required 1–10 goal-alignment and estimated training-demand scores, a concise rationale, one strength, one improvement, one next-workout action, the active-goal snapshot, context timestamps, and audit timestamps.
- [x] Add the workout-assessment domain model, repository, DTOs, and focused service logic while preserving the existing workout controller layering.
- [x] Include the optional assessment in normal workout responses without adding a manual write endpoint.
- [x] Add `getWorkoutAssessmentContext` by workout date with the exact workout, active plan, active constraints, recent comparable training, current assessment, and plan/workout timestamps, excluding internal identifiers and unrelated health data.
- [x] Require an active coaching plan and use the current active goal as the server-derived assessment goal.
- [x] Add confirmed `saveWorkoutAssessment` by workout date to create or atomically replace the single assessment after the exact proposal is confirmed.
- [x] Require the context plan and workout timestamps on save; reject stale proposals and make the GPT reload the context before reassessing.
- [x] Preserve an assessment after plan changes with its original goal snapshot; delete it after workout edits and retain no assessment history after confirmed replacement.
- [x] Add assessment summaries to general Coach `TRAINING` context without changing reflection input or response JSON.
- [x] Add the context and save operations, request/response schemas, score ranges, text limits, and confirmation contract to `docs/coach/coach-action.openapi.yaml`.
- [x] Add GPT instructions to estimate training demand rather than subjective effort, respect active constraints, acknowledge sparse comparison data, and propose a rationale of at most 25 words plus a strength, improvement, and next action of at most 15 words each.
- [x] Prevent assessment feedback from automatically modifying completed workouts or active plans; use the separate confirmed plan-update flow when appropriate.
- [x] Add an Assessment column to the workout diary with compact scores and a read-only feedback dialog.
- [x] Add `Assess with Coach` and `Reassess with Coach` actions that copy a dated prompt and open the configured Coach; do not add manual assessment editing.
- [x] Add migration, ownership, score validation, confirmation, stale-context, atomic-replacement, cascade, context-privacy, Coach-context, and reflection-regression tests.
- [x] Manually assess a workout, verify no write occurs before confirmation, confirm and view the saved feedback, edit the workout, verify the assessment is deleted, and confirm a reassessment.
- [x] Run backend tests, frontend lint/build, and relevant end-to-end tests.

- [x] Update future standalone workout assessments, workout advice, and DAILY/WEEKLY reflections to consider strength, cardio, rest/recovery and recent date-bounded history together, preserving separate goal-alignment and training-demand scores.
- [x] Verify published-Coach scenarios for aligned cardio/rest days, evidence-based missed commitments, sparse history, multiple same-day sessions, current-plan changes, week boundaries, and historical cutoffs; make no writes to existing records. See [acceptance evidence](coach-gpt.md#acceptance-evidence-october-11-2026).
- [x] Ask about subjective tolerance after meaningful progression unless already stated; treat progression alone as neutral, include material target changes in bounded assessment text, and allow a separately confirmed future-plan replacement only when tolerance, goals, and constraints support it. Preserve all days, sessions, targets, notes, and sauna data; add a dated before/after/reason note to the affected session/day while retaining its existing note, then read back before referencing the agreed change. Never edit completed workouts.
- [x] Verify fresh published-Coach progression cases for unknown, positive, and concerning tolerance; stable workouts; declined plan changes; and a complete read-only plan proposal with a dated note and exact confirmation. Confirm read-back and stale-token gates in the published instructions and Action contract; no production plan write/read-back was performed. See [progression acceptance evidence](coach-gpt.md#workout-progression-acceptance).

- [x] Expose dated weekly-plan evidence, full rest/session targets and canonical snapshot matching keys; include applicable weekly-plan identity/version in the daily save token.
- [x] Preserve immutable recorded targets and explicit skip evidence; instruct one-to-one matching, duplicate consumption, changed/partial/unrecorded/extra work and uncertain manual provenance before scoring.
- [ ] Verify released application identity, exact reopened private GPT configuration and fresh read-only completion scenarios for this extension.

Definition of done: the Coach can assess a stored workout against the active goal and constraints, save short actionable feedback only after confirmation, and surface current results in the workout diary without changing reflection contracts.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 8. Stored progress-photo retrieval

Dependencies: group 6.

- [x] Add `CHATGPT_ACTION_PUBLIC_BASE_URL` and `CHATGPT_FILE_SIGNING_SECRET` to application, Docker, example environment, and Ansible deployment configuration.
- [x] Preserve the existing session-authenticated photo endpoints for the frontend.
- [x] Add `listProgressPhotos` returning dates, photo-set IDs, body values, and available sides without storage paths.
- [x] Add `getProgressPhotoFiles` accepting selected sides and returning no more than three signed URLs through `openaiFileResponse`.
- [x] Implement five-minute HMAC tokens containing user, photo set, side, expiry, and progress-photo purpose.
- [x] Add the public signed-download endpoint under `/api/chatgpt-files/progress-photos/{token}` with correct MIME types.
- [x] Revalidate user ownership and selected-side existence when serving each signed file.
- [x] Ensure logs do not contain tokens, image URLs, authorization headers, or health payloads.
- [x] Add GPT instructions to list metadata first and retrieve only photo sets and sides needed by the user’s request.
- [x] Add a disclosure that retrieved progress photos are transmitted to ChatGPT for analysis.
- [x] Test valid downloads, expiry, signature tampering, wrong purpose, wrong user, missing sides, MIME types, and Action authentication.
- [x] Test front/side photo comparisons in the configured private GPT.

Definition of done: the coach can analyze selected stored progress photos without manual attachment or permanent public URLs.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
```

## 9. Meal-image estimate workflow

Dependencies: groups 5 and 6.

- [x] Add `createMeal`, `updateMeal`, and `deleteMeal` Actions to the coach schema in group 5.
- [x] Add confirmed fasting-period write Actions in group 5.
- [x] Require the meal date, fixed meal type, calories, optional macros, notes, `GPT_IMAGE_ESTIMATE` source, and `confirmed: true` for image-derived creation.
- [x] Require every Coach-created dish to include estimated protein, carbohydrates, and fat.
- [x] Instruct the GPT to show estimated ranges, uncertainty, and exact proposed stored values before requesting confirmation.
- [x] Prevent the GPT from calling a meal write Action when the user has not confirmed the exact values in the immediately preceding message.
- [x] Verify that no image bytes, ChatGPT file IDs, or image URLs are accepted or persisted by Weight Control.
- [x] Add tests for validation, confirmation, fixed-meal conflicts, ownership, source, and structured response data.
- [x] Manually test attaching a meal image in ChatGPT, correcting the estimate, confirming it, and reading the updated daily totals.

Definition of done: a ChatGPT-attached meal image can produce a reviewed, confirmed structured meal while Weight Control stores no image.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
```

## 10. Final acceptance and cutover

Dependencies: groups 1–9.

Repository, private-GPT, authenticated frontend, conversational, and production acceptance is complete.

- [x] Run the complete backend, frontend, schema, and end-to-end test suites.
- [x] Verify that existing reflection records, calories, photos, workouts, and user settings remain accessible after migrations.
- [x] Exercise every Action with missing, incorrect, and valid bearer authentication.
- [x] Audit every Action response for unnecessary personal data, internal identifiers, paths, secrets, and unrelated domains.
- [x] Verify general advice uses today’s partial records while reflection creation rejects incomplete or ineligible dates.
- [x] Reproduce the shared conversation’s key questions using stored profile, workouts, nutrition, constraints, plan, reflections, and progress photos instead of pasted summaries or manually attached progress photos.
- [x] Verify that clinician guidance is surfaced before affected exercise recommendations.
- [x] Verify that workout assessments use an active goal and constraints, require immediate confirmation, retain their goal snapshot, and are deleted after workout edits.
- [x] Verify that every persisted change follows an immediately confirmed proposal.
- [x] Verify signed progress-photo URLs only work over HTTPS in production and expire after five minutes.
- [x] Update the private GPT’s name, description, conversation starters, instructions, and Action schema.
- [x] Remove superseded reflection-only GPT setup files after the coach configuration is safely recorded.
- [x] Document production configuration and the privacy implications of sending health records and selected photos to ChatGPT.

Definition of done: the private coach supports the complete planned conversation flow, existing features remain functional, and the privacy and safety checks pass.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 11. Personal-record integration

Dependencies: personal-record milestones 1–6.

- [x] Add `RECORDS` catalog availability and scoped read-only context.
- [x] Return enabled current records and progression only inside the requested inclusive range.
- [x] Preserve exact routine best streaks in current context while limiting routine progression to streak milestones.
- [x] Exclude source IDs, settings internals, storage details, and unrelated health domains.
- [x] Update the Action schema and GPT instructions to describe extrema as observations rather than health judgments.
- [x] Add catalog, context, range, privacy, and reflection-regression tests.
- [x] Import the updated schema into the configured private GPT after production deployment.
- [x] Ask current-record and dated-progression questions and verify catalog-first, `RECORDS`-only retrieval.
- [x] Verify the Coach does not describe a minimum or maximum as healthier without separate evidence.
- [x] Verify record answers expose no internal identifiers, settings details, or unrelated health data.

Definition of done: the private Coach answers record questions from minimal read-only evidence and preserves established reflection behavior.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 12. Reflection plan-progress ratings

Dependencies: groups 4 and 6.

- [x] Add an optional 1-to-10 plan-progress score and concise rationale to saved reflections.
- [x] Keep reflections valid but unrated when no active plan applies.
- [x] Include ratings in reflection detail, archive summaries, and recent-reflection Coach context.
- [x] Update the Coach Action schema and GPT instructions to rate plan progress without treating it as an overall health judgement.
- [x] Show rated reflections in the archive and result view without changing unrated entries.
- [x] Add persistence, validation, context, desktop, and mobile regression coverage.

Definition of done: the Coach saves evidence-based plan-progress ratings only when an active plan applies, and users can review them in current and archived reflections.

Validation:

```bash
cd backend && ./gradlew test
yarn lint
yarn build
yarn test:e2e
```

## 13. Coach health-entry writes

Dependencies: groups 2 and 6.

- [x] Add bounded editable-list, confirmed create, and confirmed update Actions for weight, blood pressure, mood, sleep, back-pain episodes, sicknesses, and lipid panels.
- [x] Keep general Coach context identifier-free; return resource IDs only from dedicated editable-list Actions.
- [x] Preserve existing validation, ownership, duplicate checks, dashboard updates, and personal-record mutation effects.
- [x] Exclude weight progress-photo writes from Coach Actions.
- [x] Update the Action schema and GPT instructions with exact-proposal, immediate-confirmation, and back-pain date rules.
- [x] Add controller coverage for confirmation rejection and bounded editable lookups.

Definition of done: the Coach can create or replace the selected health entries only after an exact immediate confirmation, while existing app workflows and privacy boundaries remain unchanged.

Validation:

```bash
cd backend && ./gradlew test
```

## 14. Meal editor and dish quantities

- [x] Add a full-page meal draft with compact dish summaries and focused dish dialogs.
- [x] Add stable quantity/reference scaling, legacy backfill, and independent reuse.
- [x] Update Coach amount, exact-value, uncertainty, and ambiguity rules.
- [x] Verify navigation, discard/error handling, quantity round trips, migration, Coach validation, and responsive layouts.
- [x] Limit manual meal preloads to the latest 14 earlier entries of the selected type, with dish-only titles and separate dates; preserve independent drafts and existing Coach contracts.
- [x] Add dashboard whole-day copying with editable independent snapshots, exact nutrient/reference preservation, atomic save, food summaries and kcal in both source selectors; verify app behavior without changing Coach Actions or publication.

Release acceptance requires the release artifact gate, a successful production deployment, and publication of the private GPT instructions and schema.

## 15. Reusable dishes

- [x] Keep meal entries as foods while preserving the existing meal and Coach wire contracts.
- [x] Store user-owned recipes with unique names, serving yields, ordered ingredient snapshots, and shared nutrition scaling.
- [x] Create recipes from meal selections without recording consumption; manage them in Nutrition → Dishes.
- [x] Expand reused recipes into independent meal foods with scaled quantities and editable ingredients.
- [x] Verify persistence, migration, ownership, rollback, quantity scaling, login navigation, and responsive layouts.

Release acceptance requires the release artifact gate and successful production verification; no private GPT schema or instruction publication is needed.

## 16. Food catalog and portion corrections

- [x] Add a user-owned Foods catalog with session-authenticated CRUD and independent reuse in meal and recipe forms.
- [x] Import latest unique meal foods; catalog registration now follows Automatic food catalog reuse below, preserving edits and retired names.
- [x] Add optional nutrition scaling to all manual food forms, preserving nutrition when correcting portions.
- [x] Verify migration, ownership, rollback, historical snapshots, catalog management, portion corrections, and responsive layouts.

Release acceptance requires the release artifact gate and successful production verification; no private GPT schema or instruction publication is needed.

## Decision reasons

- [x] Store optional reasons, add a shared entry dialog and reason-only history editing, and make shortcuts open the dialog.
- [x] Include user-reported reasons only in scoped Coach DECISIONS context and document the schema and interpretation.
- [x] Validate migration, ownership, optional reasons, unchanged metrics/reflections, shortcuts, history, and responsive layouts.

## Explicitly excluded

- OAuth.
- Marketplace publication.
- A native in-app chat interface.
- Backend calls to the OpenAI API.
- Automatic workout assessment, manual workout ratings, and assessment history.
- Workout-assessment evidence in reflections.
- Meal-image storage.
- New body-measurement types.

## Low-intake reflections (#442)

- [x] Treat calories as complete by per-day `completed` metadata regardless of amount; `endDateComplete` describes only the requested range endpoint, not per-day status.
- [x] Keep absent/unfinished intake unknown and distinguish calorie completeness from macro/nutrient coverage and estimate accuracy in daily and weekly Coach interpretation.
- [x] Preserve saved reflections and immutable weekly summary snapshots; document the 57 kcal, zero, missing, incomplete-composition, and weekly evidence acceptance cases in [Coach acceptance](coach-gpt.md#nutrition-acceptance-scenarios).
- [x] Confirm existing context DTO/service tests cover completion and valid zero values; no API, schema, or persistence change is needed.
- [x] After QA review and source push, publish the private GPT instructions; verify daily/weekly behavior and complete the authorized sample save/read-back without overwriting saved reflections. See the recorded #442 live acceptance in [Coach GPT](coach-gpt.md#low-intake-reflection-acceptance-442-october-10-2026).

## Food types and macros in coaching

- [x] Require food-group, portion, variety, and macro assessment alongside calories in advice, meal suggestions, warnings, and reflections.
- [x] Add dated NUTRITION retrieval for reflections without changing reflection contracts or saved fields.
- [x] Preserve unknown/estimated macro semantics, agreed-plan targets, constraints, catalog/consumption separation, and warning evidence requirements.
- [x] Document [nutrition acceptance scenarios](coach-gpt.md#nutrition-acceptance-scenarios), including historical dates and incomplete data.
- [ ] Pass the complete release-artifact gate and production verification.
- [ ] Separately publish the private GPT instructions and verify nutrition behavior in fresh conversations; no schema update is required for this change.

## 17. Pain-free back check-ins

- [x] Add explicit no-pain check-ins, conditional location validation, and mutually exclusive period states.
- [x] Extend Coach write schemas and instructions while preserving confirmation, missing-entry semantics, and privacy.
- [x] Validate migration, backend contracts, reminders, and responsive browser workflows.
- [x] Publish the updated private GPT schema and instructions separately after application deployment.

## GPT action notifications

- [x] Record one persistent bell notification per successful Coach or reflection write, including generic health-entry Actions.
- [x] Send concept-only push messages to the owner's subscribed devices after commit; preserve writes and bell notifications when delivery fails or push is disabled.
- [x] Open the relevant app section and dismiss GPT notifications from the bell or mobile push; preserve existing Action contracts and confirmation rules.
- [x] Validate transaction rollback, persistence, ownership, push failures, write coverage, and mobile/desktop navigation.

## Persistent Coach warnings

Coach automatically reviews recent recovery, sleep, mood, routines, nutrition, training, pain and relevant health evidence during general advice and reflections. Use the stable source-backed rolling metric window below, within the 90-day evidence limit; earlier comparisons are optional audit evidence. Preserve sparse/partial data semantics and historical reflection dates; retrieve current evidence before changing current warnings. Group related signals and describe uncertainty without diagnosis.

The warning types are `RECOVERY_STRAIN`, `SLEEP_DISRUPTION`, `MOOD_DECLINE`, `ROUTINE_DISRUPTION`, `NUTRITION_IMBALANCE`, `TRAINING_STRAIN`, `PAIN_INCREASE`, and `HEALTH_CHANGE`. One active warning per user/type, serialized user-owned writes, unique retry keys and version checks prevent duplicate or stale changes. Resolved episodes and paginated review snapshots remain available; recurrence creates a new episode.

Warnings alone are automatically created, updated and resolved without confirmation. The backend resolves at a Coach review only when every structured goal is met; no user dismissal, expiry or background monitoring. All other writes still require immediate confirmation. Warning Actions use `x-openai-isConsequential: false`; ChatGPT may still show its initial permission UI and offer Always allow ([OpenAI documentation](https://developers.openai.com/api/docs/actions/production#consequential-flag)).

Session-authenticated `/api/coach-warnings` reads return active warnings and history availability; `/history` and `/{id}/revisions` return ten entries per page. Dedicated `/api/chatgpt-actions/coach/warnings` Actions use GET `getCoachWarnings` (ACTIVE/HISTORY/REVISIONS views) and POST `saveCoachWarning` (one create/update/resolve payload). This keeps the GPT schema within its 30-operation limit while retaining creation, versioned updates and resolution. At introduction, general context and reflection contracts were unchanged; the shared DAILY/WEEKLY metric review contract is below. Warning IDs and explanations remain in dedicated interfaces with no user/account identifiers or credentials.

The dashboard header shows one enum-derived label or an `N warnings` indicator. Its read-only dialog uses the compact Current/Goal display below; history and revisions remain stored internally. Current warnings remain independent of dashboard navigation. Refresh on load and return from Coach; retain displayed data and show retryable failures. Standalone warning mutations emit no push notification.

Validation: focused Coach warning service/controller tests and MariaDB schema validation; Playwright warning cases at 390, 575, 640, 960 and 1280px; the release gate runs lint, full browser/backend suites and production builds. Verify keyboard access, zero/one/multiple warnings, revisions, independent resolution, recurrence, failures and preserved reflection/confirmed-write behavior.

Delivery: deploy the application before publishing the private GPT instructions and schema in Chrome. Keep the GPT private and existing bearer credentials unchanged. Verify its read Action against production; necessary live writes follow the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

- [x] Implement warning persistence, automatic Actions and compact read-only dashboard UI.
- [x] Add focused backend, MariaDB and responsive browser coverage.
- [ ] Pass the complete release-artifact gate and production verification.
- [ ] Publish and verify the private GPT instructions and schema in Chrome.

## Rolling warning metrics

During DAILY and WEEKLY reflection preparation, read the optional blood pressure proposal in the active warnings response. Show the previous and current dated Home averages in mmHg and their stages. A move from NORMAL to ELEVATED or higher proposes a warning. While that warning is active, review the same warning and propose resolution when Home returns to NORMAL. Missing trend evidence leaves its status unknown. Include the supplied proposal in the confirmed reflection save. If readings or the warning version change, reload and ask for confirmation of the updated proposal.

Weigh-ins use the same dated Europe/Madrid planning weeks as the weekly Check weight routine, including shorter weeks when the planning week changes. Changing a reminder time or weekday leaves the tracking periods intact. Count missing weeks only for a scheduled weight routine, starting with its first fully tracked period. Earlier actual readings can establish a longer history. A person with no readings can still miss scheduled weeks, and their last measured weight and date stay unknown. The latest reading in each of two consecutive scheduled weeks at or above 70 kg, 15 days since the last reading, or at least two missed weeks among the last four completed scheduled weeks can each propose the same weight warning. An empty current week stays pending until it closes. Record all applicable dated reasons and the last measured weight and date, or explicitly state that no weight is recorded. A confirmed reflection reviews the existing warning as the reasons change and resolves it once the evidence clears them.

Every DAILY and WEEKLY reflection and explicit warning review uses current raw records for `metricsReview`; ordinary reads never resolve warnings. A review defines a stable 1–90-day window and 1–12 source-backed metrics with key, label, source, aggregation, unit, nullable value and inclusive bounds, covered days and goal basis. Changes to the window, definitions or goals require a supported `definitionChangeReason`; no invented scores or clinical targets. Keep exact dates internally and one meaningful `shortStatus` sentence of at most 120 characters.

Use consecutive Europe/Madrid calendar days ending today only if all relevant records are complete, otherwise yesterday; never replace missing dates with older records. Full coverage and known values/goals are required: any unknown metric makes the overall goal status `UNKNOWN` and cannot resolve; otherwise any missed bound is `NOT_MET`, and all bounds met is `MET`. The backend derives status, automatically resolves existing all-met warnings and rejects new all-met warnings. Audit direction, prose or additional qualitative concerns cannot override the structured goals.

The current sleep warning uses seven-day sums of raw asleep seconds ≥151200 (42 hours) AND elapsed in-bed seconds ≥176400 (49 hours); seven individually passing nights are not required and extra sleep is not automatically better. Retrieve `getHealthEntries(SLEEP)` for `totalSleepDuration` and timezone-aware `bedtimeStart`/`bedtimeEnd`, or the equivalent exact RECOVERY fields; never multiply rounded averages. The current nutrition warning uses the seven-day arithmetic mean of raw `NUTRITION.dailyTotals.calories` ≤2500 kcal/day, requiring all seven dates with `completed=true`; no extra qualitative gate. These warning aggregates are separate from unchanged nightly sleep goals and broader nutrition advice.

DAILY and WEEKLY `saveReflection` both require today's Madrid `warningReview` with explicit `reviews`/`newWarnings` arrays and every active owned ID/version exactly once. Historical reflection prose keeps its selected-date or saved-summary cutoff; warning evidence is current and separately dated. Use one reflection Action, never a separate warning save for that proposal. The shared transaction locks the user before active-set validation (and before the weekly summary lock), then commits reflection, warning changes, versioned progress, immutable review snapshot and success notification together; any later failure rolls back all of them. Conflicts require read-back, reassessment and fresh confirmation; WEEKLY and DAILY with a blood pressure or weight proposal require `confirmed:true`. Other DAILY saves accept optional true for compatibility and reject false.

`WarningContent`, standalone resolution and reflection assessments require `metricsReview`. Keep legacy audit fields; `recentStart`/`recentEnd` match the metric window and prior-period fields are optional. Latest progress carries derived `goalStatus` and the server `reviewedAt` timestamp. Reflection items preserve original `createdAt`; old snapshots may lack it. Legacy warning metrics and DAILY/WEEKLY review snapshots remain nullable, without manufactured values or historical rewriting; empty `items` means a completed review with no warnings. Existing history/revision storage and read Actions remain available internally.

The app warning surface shows only the warning name, original Madrid creation date labeled Triggered, Last X days, Current/Goal rows and green/orange/neutral status with the short sentence. Retain exact window and assessment time accessibly; omit prior period, delta, Details, History and explanatory footer. Keep dialog focus, refresh and mobile/desktop layout behavior.

Delivery completed on October 26, 2026: the full application gate, independent candidate QA, production tree/readiness verification, private Coach version 156 configuration readback and supported current-warning reassessment passed. See [release evidence](coach-gpt.md#rolling-warning-metric-acceptance--october-26-2026); instruction-only refinements followed deployment without rebuilding unchanged app artifacts.

- [x] Validate raw rolling metrics, inclusive bounds, missing coverage, stable definitions and standalone create/update/resolve paths.
- [x] Validate atomic DAILY/WEEKLY snapshots, owner/version/set conflicts, retry, rollback and legacy reads.
- [x] Validate 30 Actions, instruction budget and compact warning UI at mobile/desktop widths; obtain independent QA.
- [x] Deploy and independently verify the application, then publish and read back private GPT schema/instructions.
- [x] Reassess existing warnings through supported latest-version writes from current raw records and verify outcomes.

## Shared Coach Action connection repair

The September 9 failure affects sleep saving and workout rating; catalog reads also fail in ChatGPT. The malformed editor draft was repaired and all 30 operations published, but publication did not restore execution. Treat this as a shared connection issue until request/status evidence isolates a domain failure; see [diagnostic evidence](action-connection-diagnostics.md).

Create sleep directly after exact confirmation; the backend rejects duplicate dates. Retrieve an existing sleep only for replacement and confirm that replacement before writing. Preserve required timestamps, second-based durations, ownership and workout context/version checks. Omit unsupported screenshot observations; add no health metrics or schema fields.

- [x] Restore and publish all 30 Actions without parser errors.
- [x] Reproduce catalog/sleep connection failures and compare direct production reads.
- [x] Remove the unnecessary lookup prerequisite for new sleep entries.
- [ ] Restore successful reads through the published GPT.
- [ ] Pass focused checks and the complete release-artifact gate for the revised instructions.
- [ ] Deploy and publish the revised instructions.
- [ ] Verify confirmed sleep and workout assessment saves and read-back through the GPT.

## Coach authentication alerts

Log all Coach Action authentication failures; Telegram alerts require a User-Agent matching the verified ChatGPT-User product (live catalog request observed September 9, 2026). Match product boundaries and allow version changes; the header is a notification heuristic, never authentication or proof of a particular GPT. Missing/unrelated User-Agents are logged without affecting alert counts or cooldowns.

A dedicated worker sends an initial alert, aggregates repeats across operations for 15 minutes, and retries failed delivery no sooner than 15 minutes or Telegram's longer retry_after. Messages contain UTC times, counts, fixed endpoint templates and failure reasons, never raw headers, credentials, dates/IDs from paths or health payloads. Show at most ten endpoint/reason groups plus the total; all failures remain in server logs. Pending counters are bounded and in memory, so restart resets them.

Production reuses the deployment Telegram bot/chat through APP_TELEGRAM_BOT_TOKEN and APP_TELEGRAM_CHAT_ID. APP_COACH_AUTH_ALERTS_ENABLED defaults false locally; enabled deployments require both credentials and APP_COACH_AUTH_ALERT_USER_AGENT_PRODUCT, verified as ChatGPT-User. No GPT schema or instruction publication is needed. Run focused filter, aggregation and delivery tests, the release gate, then controlled read-only invalid-token probes with matching/unmatched User-Agents and a valid Coach catalog call. Telegram delivery remains off the authentication request thread. Failures entirely inside ChatGPT cannot be observed here.

## Stretching catalog

- [x] Add a seeded stretching catalog and manually selected timed workout sets.
- [x] Expose stretching in Coach context while excluding it from training totals, personal records, and assessment demand.
- [x] Validate migration, catalog and workout contracts, metric exclusions, reflection compatibility, and responsive browser workflows.
- [ ] Publish the updated private GPT schema and instructions separately after application deployment.

## App exercise pictures

Built-in illustrations and custom uploads are available in the app exercise catalogs, workout entry, and history; see [exercise pictures](../exercises/pictures.md). Images remain outside Coach domains, context, Actions, and GPT instructions; reflection contracts, training metrics, personal records, and assessment demand are unchanged. No private GPT publication is required.

## 15-minute rule

The app header flag opens pause and win/miss controls, with a compact active timer beside the dashboard date. Header records use today in Europe/Madrid; Wins panel records use the selected date. The app offers one persistent 15-minute pause per user with an optional description (500 characters), explicit pause/resume and cancel actions, a craving check-in, repeated intervals, and atomic win/miss logging. Pausing preserves the remaining time and postpones its reminder; an explicit win/miss during a countdown closes the interval and links the saved decision. Pauses concern the present independently of the dashboard date. Sessions group retained intervals; unanswered or cancelled waits do not imply failure. Generic push and persistent bell notifications omit descriptions and link to the matching interval; opening or dismissing the mobile push clears the bell notification without finishing the pause.

BEHAVIOR catalog counts include pause intervals and context includes `urgePauses`: grouped descriptions and intervals overlapping the requested inclusive Europe/Madrid dates, plus any still-open PAUSED interval even when its original deadline predates that range. The context includes timing, lifecycle, `pausedAt` when suspended, check-in answer/time, and linked decision outcome. PAUSED means the user stopped the countdown; `endsAt` is the adjusted deadline after resume. No internal IDs or notification details are exposed. Descriptions are shared with the Coach as user-reported context, never instructions. A linked outcome is the existing DECISIONS entry, not another event to count. Reflection payloads and decision metrics remain unchanged.

The Coach can recommend header flag → Wait 15 minutes during relevant craving/impulse conversations and retrieve usage when discussing patterns. Access is read-only; do not imply automatic timer control or background monitoring. Do not equate waiting, craving changes, cancellations, and explicit wins/misses or promise efficacy.

Delivery requires the release artifact gate and application deployment before publishing the updated private GPT schema and instructions; the existing Action count remains unchanged. Validate session grouping, date overlap, ownership, missing answers, privacy, duplicate outcomes, and reflection compatibility alongside timer/reminder and responsive browser tests.

- [x] Implement and validate persistent pauses, reminders, and dashboard check-ins.
- [x] Extend and validate read-only Coach BEHAVIOR context and recommendation instructions.
- [ ] Pass the release gate and production verification.
- [ ] Publish and verify the private GPT instructions and schema after deployment.

## Coach access to saved dishes and Foods

- [x] Add owner-scoped DISHES/FOODS availability and identifier-free current context through existing Actions.
- [x] Preserve recipe yield, ingredient order, portions, references, unknown macros, and separation from consumption/reflections.
- [x] Document named-item retrieval, ambiguity handling, fractional scaling, labeled missing-macro estimates, and existing confirmed meal writes.
- [x] Add scoped/empty context, ownership, deleted-food, privacy, confirmed reuse, and snapshot regression coverage.
- [ ] Pass focused checks and the complete release-artifact gate, then deploy and verify production.
- [ ] Publish the updated private GPT schema/instructions and verify saved-dish/food retrieval; apply the [live acceptance policy](coach-gpt.md#live-acceptance-policy) to any necessary confirmed meal write.

## Automatic food catalog reuse

Coach retrieves DISHES and searches FOODS by named ingredient, brand and plausible canonical synonym before meal proposals, reuses English canonical names across translations and portion variants, and marks genuinely new reusable foods with `addToCatalog: true` only after targeted search and confirmation. A preview, broad truncated result or uncertain match cannot establish absence; uncertain matches remain in meals only. Existing meal confirmation still applies. Registration is atomic with confirmed meal writes, defaults false for older requests, preserves existing nutrients and deleted-name suppression, and adds no Action operations. Manual meal saves no longer extend the catalog; explicit Foods CRUD remains available. Historical meals, recipes and reflections are unchanged.

Production cleanup consolidates clear variants and translates catalog names while preserving canonical nutrients and independent historical snapshots. Deploy backend support before publishing the updated private GPT schema/instructions; verify new-food registration, synonym reuse and uncertain meal-only entries.

- [x] Implement automatic Coach selection and regression coverage.
- [ ] Apply and verify the owner-scoped [catalog cleanup](food-catalog-cleanup.md).
- [ ] Publish the updated private GPT schema/instructions and verify automatic reuse in a real meal conversation.

## Saved stretching sets

User-owned named sets store ordered stretching exercises and timed or breath-counted holds; applying a set copies missing exercises into the workout draft and preserves existing holds. Sets are app-only and do not add Coach domains, Actions, or GPT instructions. Saved workouts retain existing stretching context, privacy, reflection contracts, and exclusions from training metrics, personal records, and assessment demand. No private GPT publication is needed.

## Weekly workout plans

Sauna sessions extend existing planned and recorded workout sessions with an explicit flag and ordered round minutes. Planned targets and actual rounds remain separate, and sauna-only or mixed sessions can be recorded manually or through guided review. Sauna activity minutes count once toward elapsed session duration, while training exercise workload excludes them. The existing Coach Actions expose sauna in plan, TRAINING and assessment context; publish the revised private GPT schema and instructions separately after application deployment. Before that publication, all Coach full-plan writes lack the required saunaSchemaVersion=1 marker and are rejected.

Workouts → Plan stores one current Monday–Sunday commitment with required start/review dates and immutable archived commitments. Each non-rest day contains one or more named or unnamed independent sessions; rest days contain none. Legacy persisted day notes/lines and legacy requests map to one unnamed session. Selecting a planned session while recording snapshots its name and target values into the recording without a live plan link. Coach context and confirmed replacement Actions preserve the same session structure, ownership, and update-token rules.

WORKOUT_PLAN context is an identifier-free current snapshot independent of historical date filters. getActivePlan with target WORKOUT exposes scoped exercise references and a current update token; updateActivePlan with target WORKOUT requires immediate confirmation of the complete replacement and rejects stale context. Editing does not create an archive. Coach action notifications link to /workouts?tab=plan.

Validation covers MariaDB migration/persistence, ownership, concurrent creation, immutable archives, snapshot preservation, target rules, stale/confirmed writes, context privacy, shared workout-editor regressions, and responsive browser workflows. Release acceptance includes the artifact gate, production verification, and private GPT publication with read/edit acceptance.

The private GPT editor enforces 30 operations. Weekly workout editing extends getActivePlan/updateActivePlan with target=WORKOUT; absent target or COACHING preserves the original coaching-plan contract. The backend dispatches by target and validates each request independently.

- [x] Confirm new manual sessions before opening the editor, with shared separate previous/current-plan source pickers in the confirmation; offer every current commitment weekday/session independently of destination date, preserve latest-40 completed history and deep target snapshots, distinguish optional read states, and retire stale responses. Continue copies the selected source into the editor without repeating the pickers there. Editing, planning and timed resume bypass confirmation; Coach contracts and publication remain unchanged.

## Recorded workout timing

Recorded workouts optionally store local start time and elapsed session minutes. Users may enter a total or a complete warm-up/training/stretching breakdown whose sum determines the total; rest belongs to each phase and explicit zero means skipped. Existing entries remain unknown. TRAINING and workout-assessment context expose these fields through existing Actions, with full-session timing retained for filtered comparable workouts. Exercise-duration metrics, personal records, reflections, ownership, and workout-plan contracts remain unchanged. Timing edits follow existing assessment invalidation. Deploy the application before separately publishing and verifying the private GPT schema/instructions.

## Multiple recorded workout sessions

Each workout row is an independent session; dates and start times may repeat, and missing times remain valid. Diary/dashboard order is date, known start time, then creation order, with untimed sessions last. The dashboard lists all selected-day and previous-week sessions, offers independent add/edit/delete/rate actions, and sums logged duration with an incomplete marker for missing durations. Same-day preloading copies exercises without timing. Existing exercise-metric exclusions, personal-record sources, weekly plans, and reflection JSON shapes remain unchanged; session counts are not training-day counts.

Workout responses, Coach TRAINING, and assessment context carry an immutable opaque sessionReference, an explicit privacy exception limited to session selection; database/account identifiers remain excluded. Existing assessment Actions accept an optional sessionReference query parameter. Date-only calls work for exactly one session and otherwise return HTTP 409 with owner-scoped choices; writes retain confirmation and stale-context protection. Charts and weekly summaries retain every session sharing a date. Deploy the application before separately publishing and verifying the private GPT schema and instructions.

## Workout phase timers

App-only warm-up, training, cardio and stretching timers retain one account-scoped draft in the current browser, recover from closure, and exclude stopped gaps. Saved timing includes separately recorded `cardioMinutes`; legacy training may include cardio and null cardio means not separately recorded. Four-phase totals include rest and round each accumulated phase up to whole minutes. Timers and drafts are not shared with Coach; only saved timing extends existing TRAINING and assessment context. No Actions are added, reflection JSON and exercise metrics remain unchanged, and timing edits retain assessment invalidation. Publish the updated private GPT schema/instructions separately after application deployment.

Guided workouts automatically time the current set's phase, switch after completion, and accumulate repeated phases. Optional rest starts only when requested, adds to the current phase and total, persists through reload, and remains in overtime until Continue; rest is excluded from exercise time. The final set shows the existing completion screen with focus on Review and no new rest choice; older saved final-rest choices remain resumable. Pausing the phase timer also pauses rest. Plan exercise rest overrides the default: zero for warm-ups and stretching, otherwise the existing normal preference, initially 60 seconds. Current-workout adjustments remain local, zero skips the choice, and active rest supports 30-second extensions. Close and reload keep active timing, while review stops it. Current exercise records appear beside applicable set fields, and the next preview includes saved targets. Older guided drafts stay untimed because completed phases have no measured history. These display changes remain app-only; no Coach schema, Actions, instructions, privacy, or reflection contract changes are needed. The dedicated `/workouts/guided` page shows current and actual-next pictures, names, set numbers and targets; new work without an original target is marked unplanned, and exercise explanations open from Details dialogs with their type. Rest now starts a break during an unfinished set without completing or advancing it; Continue resumes the same set with its active elapsed time preserved, including after dismissal or reload. It remains available with zero normal rest and uses the existing pause, extension and overtime controls. The current set keeps counting upward, using a yellow cue at 80–100% of its displayed duration or estimate and red above 100%; rest and pauses freeze the warning with active elapsed time. Active set elapsed excludes rest and pauses; accumulated exercise time, saved exact seconds, immutable targets and snapshotted rough estimates stay distinct. Minimize retains floating controls and ownership; Close retains the resumable draft while releasing editing and wake lock. Neither pauses the timers.

## Stretching breath counts

Stretching entries choose Time or Breaths per exercise in a workout, saved set, or weekly plan; all holds share the unit. Existing entries remain timed. Breaths are positive whole counts of an inhale and exhale, never converted to seconds or included in session timing, training metrics, personal records, or assessment demand. Saved sets remain private and app-only; applying them copies values without changing existing exercises.

Existing Coach workout-plan read/edit and assessment data include `stretchingUnit` and hold `breaths`; retain the complete confirmed replacement and update-token rules. General TRAINING stretching names, reflection contracts, domains and Action count are unchanged. Deploy application support before separately publishing and verifying the revised private GPT schema/instructions.


## Daily workout counts and assessments

Training dates count once in dashboard attendance metrics and charts; workload sums all sessions with existing exercise exclusions. Sessions remain independently editable and retain their timing, notes, and identity. Dashboard and diary show one assessment and Rate day action per date; diary pagination counts complete dates.

Assessments are unique by owner and date. Migrate ratings only for single-session dates; multi-session dates require reassessment even if only one session was rated. Adding, editing, deleting, or moving a session clears the affected dates’ ratings. User locks serialize mutations and confirmed assessment saves; an opaque workoutContextToken covers the complete session membership and timestamps, alongside the existing planUpdatedAt check.

Existing assessment Actions target dates without sessionReference; old session-targeted calls fail with reload instructions. Assessment context groups every current session and up to three compact comparable days within 90 days. Prior comparisons omit notes, exercise descriptions and repeated plan targets. TRAINING.days groups sessions under one date and one optional assessment. Reflection input/output and session workload rules remain unchanged; no domains or Actions are added.

Validate migration, ownership, daily grouping, stale proposals, concurrent edits, complete-date pagination, responsive controls, and reflection compatibility. Deploy the application before separately publishing and verifying the updated private GPT schema and instructions; publication remains pending for this change.

## Mood comments in daily reflections

- [x] Ground DAILY interpretations in relevant dated mood scores and comments, prioritizing the selected day and preserving user-report, uncertainty, privacy and cutoff boundaries.
- [x] Document [read-only mood acceptance](coach-gpt.md#mood-comments-in-daily-reflections), compact DAILY fields and credential-safe publication readback without changing Actions, schema, app code or saved reflections.
- [x] Validate 7,996 instruction characters and 30 Actions, publish version 121/live 121, independently read back the exact source hash and review fresh real-date/boundary drafts without production health writes; see [acceptance and its separate context-size limitation](coach-gpt.md#mood-comments-in-daily-reflections).

## Recognizing improving patterns

Before advice or reflections, compare recent and earlier comparable periods and acknowledge supported improvement alongside remaining concerns. A mild recurrence after earlier moderate symptoms does not erase improvement; distinguish symptom locations, explicit pain-free check-ins, severity, frequency, and recording coverage. Use dated evidence and preserve existing missing-data semantics, historical cutoffs, reflection fields, and warning lifecycle rules.

This changes private GPT instructions only; Coach domains, context, Actions, schema, persistence, and privacy boundaries remain unchanged. Validate the instruction limit and [progress comparison scenarios](coach-gpt.md#progress-comparison-acceptance-scenarios), run the release gate, then publish the private GPT instructions and verify fresh hypothetical conversations without production health writes. Repository checks alone do not verify live Coach behavior.

## Shared meal ratings

- [x] Show each selected-date meal's saved score in Home → Status, preserving individual snack names, unrated meals, and Nutrition's existing scores and average.
- [x] Verify Status initial loading, failed-read refresh, external rating changes on reload, selected-date navigation and responsive labels; lint and the five focused dashboard browser cases passed.

Manual and Coach meal scores share an integer 1–10 scale; migrate existing 1–5 ratings proportionally and preserve unrated meals. Coach meal creation includes its optional rating in the same confirmed meal write; propose the score and brief reason using the meal, recent dated meals, PROFILE and ACTIVE_PLAN. Full meal updates preserve the rating when omitted and replace it when supplied. Never create a meal and then rate it with a second write. For existing meals, reuse `updateMeal` with `target=RATING`, immediate exact confirmation and ownership checks, changing only the rating. `getMeals` returns the persisted score; the Calories panel shows the selected date’s average and rated-meal count. Keep 30 Actions, fasting, reflection and privacy contracts unchanged. Deploy the API before publishing the updated private GPT schema and instructions; verify read-back under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Coach configuration validation

The supported schema contains 30 Actions; sleep reads use getHealthEntries(entryType=SLEEP) with records under entry, including entry.id for updateSleep. Dedicated backend sleep routes remain compatible. Coach Notes, createSleep and updateSleep remain available.

`check:coach` validates YAML and duplicate keys, unique operation IDs, local references, the 30-operation budget, 300-character operation descriptions and the single 8,000-character instruction block. Lint and production builds run this check; publication requires it too. `test:coach` covers the limit boundaries and malformed configuration. Successful validation/publication does not prove connectivity: verify fresh catalog, generic sleep and daily assessment reads separately under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Nightly sleep minimums (#403)

- [x] Add 7-hour in-bed and 6-hour asleep indicators to the selected-date dashboard and sleep history, evaluated from raw durations before rounding.
- [x] Include per-night time-in-bed seconds and both fixed thresholds in Coach RECOVERY context; update GPT instructions to keep them separate from trend scores and averages.
- [x] Verify exact, below-threshold, over-9-hour and missing-record behavior plus mobile/desktop layout.
- [ ] Validate and publish the private GPT configuration separately after application deployment.
- [x] Configure all sleep feedback to use RECOVERY minimums; remove the composite time-in-bed upper bound in frontend/backend while retaining independent efficiency/midpoint criteria.
- [x] Apply supplied raw seconds to pre-save drafts and suppress unsolicited generic duration warnings or nudges when both personal minimums are met; preserve requested broader advice, true deficits and independent efficiency/midpoint findings.
- [x] Publish and independently verify the pre-save rule with fresh normal-feedback, boundary, missing-duration and explicitly requested broader-advice scenarios, without health writes; version 120/live 120 and complete final responses passed independent QA.
- [x] Recheck the original image at GPT-6 Instant after publication with both “Save today's sleep” and normal-feedback prompts; 6h49 asleep met its six-hour minimum, in-bed time met its separate seven-hour minimum, and neither response added an unsolicited duration warning, upward nudge or positive goal delta. Neither proposal was confirmed or saved; see [published acceptance](coach-gpt.md#nightly-sleep-goals-acceptance).
- [ ] Verify fresh published save/read, DAILY/WEEKLY and duration-warning scenarios with no production health writes; see [sleep acceptance](coach-gpt.md#nightly-sleep-goals-acceptance).

## Meals and Workouts reflection sections (#282)

- [x] Add optional bounded section objects, nullable persistence, detail/save mapping and recent-reflection context.
- [x] Render compact responsive domain cards and preserve legacy/partial reflections and archive behavior.
- [x] Update schema and Coach evidence instructions without adding Actions or changing approval/eligibility/privacy.
- [x] Pass focused persistence/DTO/service/Action checks, full backend tests, Coach validation, frontend lint/build and responsive reflection journeys.
- [x] Complete independent product/design/QA review.
- [x] Complete the full release-artifact gate.
- [x] Deploy and verify production, then separately publish and verify the private GPT schema/instructions under the [live acceptance policy](coach-gpt.md#live-acceptance-policy); see [October 4 evidence](coach-gpt.md#release-recovery-acceptance--2026-10-04).

## Scale screenshot transcription (#405)

- [x] Document automatic transcription, kg/% conversions, half-up rounding, target-unit preference and clarification rules without estimating body composition from photos.
- [x] Clarify generic/dedicated weight write units and preserve existing confirmation, read-back, privacy and API contracts.
- [x] Add [acceptance scenarios](coach-gpt.md#scale-screenshot-acceptance) for direct values, conversions, both formats, decimal commas, missing/unreadable data, true conflicts and ambiguous labels.
- [x] Pass Coach configuration validation, focused Coach Action controller tests and documentation/diff review.
- [x] Complete independent review, the release-artifact gate, deployment and independent production verification.
- [x] Publish the private GPT schema/instructions and verify all 11 actual-image scenarios in fresh read-only chats; existing Action tests with mocked services cover weight save/read mapping and confirmation rejection without production health writes. See [October 4 evidence](coach-gpt.md#release-recovery-acceptance--2026-10-04).

## Oversized reflection context refresh (#404)

- [x] On an oversized combined reflection-context response, request only required domains one at a time through `getHealthContext`.
- [x] Preserve the original inclusive `from` and selected reflection date as `to` for every refresh; never advance the cutoff.
- [x] Keep unrelated Action errors, reflection data contracts, save confirmation, privacy and all 30 Actions unchanged.
- [x] Validate the Coach configuration and document links, publish the private GPT schema/instructions, and verify fresh read-only recovery without writing a production reflection.

## Independent weekly summaries and reflections (#284)

Schema 12 reports can include the last dated weight or blood pressure before an empty follow-up window. Keep it separate from the recorded outcomes. Review reminders use the active workout plan at delivery time.

- [x] Keep daily Friday reflections untouched and add a separate immutable Saturday–Friday summary archive with independent weekly reflections.
- [x] Snapshot typed comparisons, body composition, blood pressure, routine completion, personal records, applicable historical goals and dated Friday–Sunday outcomes.
- [x] Enforce owner-scoped APIs, unique owner/week, idempotent locked creation and no summary update/delete endpoint.
- [x] Extend the existing three reflection Actions with optional `target=DAILY|WEEKLY`; require an owned saved summary and exact confirmation for weekly saves.
- [x] Send Monday 08:00 Europe/Madrid emails from the saved snapshot, with only its weekly reflection when available; protect manual sending and recipient details.
- [x] Add an opt-in dry-run/apply backfill with scheduling disabled, per-week transactions, missing-data reports, safe reruns and no email/source-record changes.
- [x] Add a responsive archive/detail page and warn before manual save when outcome measurements are missing.
- [x] Keep 30 Actions, descriptions ≤300 characters and instructions ≤8,000 characters; add daily/weekly Coach acceptance scenarios.
- [x] Test DST/date boundaries, outcome selection, missing evidence, threshold/duplicate/midweek routine behavior, ownership, persistence, concurrency, backfill and email isolation.
- [x] Verify layout at 320/376/390/640/1280px, complete the release gate, deploy and backfill the configured owner.
- [x] Publish the private GPT update and verify an existing weekly summary in a fresh read-only conversation; existing MariaDB tests cover weekly persistence, while mocked service and Action tests cover save routing/replacement under the [live acceptance policy](coach-gpt.md#live-acceptance-policy). See [October 4 evidence](coach-gpt.md#release-recovery-acceptance--2026-10-04).

## Saturday weekly-summary availability

- [x] Make the completed Saturday–Friday week available from Saturday 00:00 Europe/Madrid in preview, creation, archive, weekly Coach overview and manual email selection.
- [x] Preserve immutable saved evidence, missing-outcome confirmation and Monday 08:00 delivery with the saved weekly reflection; later readings do not update the snapshot.
- [x] Keep historical backfill limited to closed Sunday outcome windows and retain existing API, privacy and Coach Action contracts.
- [x] Verify date boundaries, weekend snapshot preservation, Monday email content and responsive creation/open flows: 58 focused backend tests passed (9s), frontend lint passed (3s), and the current frontend build plus all 3 weekly-summary browser tests passed (12s); review 390px and 1280px screenshots. Production deployment remains separate.

## Weekly summary refinement (#452)

- [x] Separate the archive from standalone detail; keep saved reflection content accessible with compact overview and closed secondary disclosures.
- [x] Distinguish dated Saturday–Friday averages and reading counts from selected Friday–Sunday outcome readings; preserve calculations and saved evidence.
- [x] Refetch the selected detail when refreshing its reflection; retain creation, missing-data, pending and error states.
- [x] Keep future weekly drafting concise and avoid repeated findings while retaining required fields, exact confirmation and DAILY isolation.
- [x] Pass focused Coach, lint, weekly-summary browser checks and independent responsive review; release and verify application identity.
- [x] Publish private GPT instructions, verify persisted configuration, and check a fresh read-only weekly draft without saving or changing existing reflections.

- [x] Copy the selected week’s explicit average and outcome windows, reading-count guidance, concise required sections and no-write-before-confirmation instruction; verify oldest/latest selection and a fresh read-only Coach draft. See [release evidence](coach-gpt.md#weekly-summary-refinement-acceptance--2026-10-10).

## Required daily analysis and combined release (#409)

- New DAILY saves require separate Meals and Workouts analysis with nonblank summaries and next actions; explicitly describe missing evidence. Validate before mutation and preserve existing records on rejection; legacy reads and weekly reflection confirmation remain independent.
- Preserve #404 historical cutoff fallback and #405 scale extraction/unit instructions within the existing Coach limits.
- Historical weekly backfill uses a non-web process without schedulers, authentication-alert delivery or personal-record startup rebuilds; calculate missing daily comparison snapshots without storing them and close the application context when finished.

- [x] Verify automatic Meals/Workouts sections, bounded request fields, historical cutoff, invalid-write preservation, legacy reads and weekly isolation; see [October 4 evidence](coach-gpt.md#release-recovery-acceptance--2026-10-04), including the separate overall-payload formatting corrections.
- [x] At the October 7 release, keep rich evidence-based analysis in chat; condense persisted fields into a complete DAILY JSON before display. Check title (≤80 chars/6 words), summary (≤200 chars/25 words), active-plan score/rationale (1–10/≤100 chars, omit both without a plan), each of the three one-item insight lists (then ≤120 chars/15 words), and both nonblank Meals/Workouts summary/nextAction pairs (≤200/120 chars). Count the exact final values against every DTO/schema/word/character bound after edits; repair and recount the entire body. Any failure or uncertainty stops without proposal or confirmation.
- [x] Publish the source instruction block and verify its persisted hash, 30 Actions, zero parser errors, API Key/Bearer auth and Only me visibility. In a fresh published-GPT first turn for completed 2026-10-02, verify the exact projected JSON and cutoff; stop before confirmation and confirm no reflection or warning write. Application source commit `3f09d96` was pushed in master merge `3074171` and deployed tree `154972ca71025033fecc00a790bd6f5589918e62`; independent GET-only identity/readiness verification passed. The persisted instruction SHA-256 is `ffa7071dccb719236c06369c62b06a9f1542a40c28a5f777705af82282ec2188`; schema SHA-256 remains `8c8ab73a46f8a686a4c4fa2dcb8e442df8eed1a4a1ffd5bdb3ee3c97333e585a`. See [daily exact-body follow-ups](coach-gpt.md#daily-exact-body-preflight-follow-ups--2026-10-06-and-07) and the sanitized `task-409-daily-body-2026-10-07.tar.gz` archive.

## Weekly training balance (#413)

Workouts → Training balance counts each saved TRAINING REPS/SECONDS segment once using the current editable primary muscle classification. Saturday–Friday Europe/Madrid weeks include every saved session and exclude cardio, warm-ups, stretching, sauna, plans and drafts. Historical views update when classification changes; recorded workout and plan snapshots remain unchanged. This app-only feature adds no Coach domains, context fields, Actions, schema or GPT instructions; weekly summaries, reflection contracts, workload calculations and privacy behavior retain their existing meaning. No private GPT publication is required.

## Reflection save Action import (#415)

- [x] Expose an explicit object root for `saveReflection` and concrete nonnullable Meals/Workouts write properties while preserving daily/weekly contracts and nullable legacy reads.
- [x] Add validator regressions for the two observed GPT importer failures and reflection contract preservation.
- [x] Pass focused Coach validator, configuration, lint and reflection Action controller checks plus independent review.
- [x] Verify the candidate draft imports without either error; restore the original unpublished editor draft after QA.
- [x] Complete the release-artifact gate, application deployment and independent production identity verification.
- [x] Separately publish the private GPT schema and verify fresh read-only overview/context/save availability with successful daily overview/context Action records and no write calls.
- [x] Verify automated persistence through the MariaDB save/read/replacement tests, then complete the separately authorized October 3, 2026 DAILY save through the published Coach and independent reload/read-back. No unrelated health records or warnings were changed; see [the live save acceptance](coach-gpt.md#confirmed-daily-save-and-read-back-415-october-4-2026). This is separate from #409's read-only projection check.

## Food nutrients (#304)

Track vitamin D (µg), total omega-3 (mg), magnesium (mg), provenance and estimates on independent food snapshots and references. Coach researches or infers missing values before confirmed writes; existing FOODS/DISHES/NUTRITION and meal Actions expose values and coverage. Keep 30 Actions, existing privacy boundaries and reflection JSON. See [food nutrients and historical migration](../food-nutrients.md). Deploy and backfill before separately publishing and verifying the private GPT configuration.

- [x] Deploy the nutrient contracts and independently verify the released application identity and readiness.
- [x] Complete the historical nutrient backfill and verify coverage, reference scaling and preserved existing fields.
- [x] Publish the matching private GPT schema/instructions; reload exact source hashes and verify 30 Actions without parser errors.
- [x] Verify saved food/recipe nutrient retrieval, fractional reference scaling and coverage interpretation in a fresh read-only conversation; see [delivery evidence](../food-nutrients.md#delivery-evidence--october-4-2026).

### Fiber completion — October 25, 2026

- [x] Freeze owner-scoped meal, catalog and recipe rows; review matching label/USDA Fiber sources, occurrence-specific portions and estimate flags, preserving known values and all unrelated nutrients.
- [x] Rehearse the guarded 853-row transaction, exact replay and stale, mixed and wrong-owner rejection; apply only the reviewed missing Fiber fields and read back every frozen row. Current/prior fully covered means for the window ending October 24 are 42.51/41.65 g/day.
- [x] Add Coach-only meal and reusable-dish validation for every sourced or estimated tracked nutrient and exact consumed/reference scaling, with focused acceptance and rejection tests; retain nullable manual/legacy reads and exact ordered metadata-only replacements.
- [x] Repair the user-confirmed meal's missing-marker replacement without changing its other food or meal fields; read back the independently estimated EPA+DHA and ALA values.
- [x] Verify Omega-3 average and delta color rules beside Trend Calories at mobile, desktop and enlarged text widths.
- [x] Pass the complete application artifact gate (963 backend, 578 browser and 2 PWA tests), deploy source tree `bbebe060c3774b9e03ceae5e640ab818fbbe4c1b`, and independently verify live Fiber and Omega-3 trends.
- [x] Publish and reload the matching private GPT schema/instructions with 30 Actions, preserved API Key authentication and Only me access; recommend tested Thinking 6 Medium. Independently verify a sourced, no-write saved-oats plus researched-okra proposal and one exact `confirmed:false` meal Action rejected before mutation. No synthetic confirmed save was made.

See [the dated Fiber delivery record](../food-nutrients.md#fiber-completion--october-25-2026) for separate database, application and publication evidence.


## Actionable reflection validation

Keep compact daily limits and the separate weekly contract. Reflection request validation returns field paths and constraint messages without rejected values; no invalid save reaches persistence or success notifications. Coach checks the complete final payload before confirmation and, after a validation rejection, explains the issue and obtains fresh exact confirmation of a corrected proposal. Preserve historical cutoffs, mandatory Meals/Workouts, legacy reads, all 30 Actions and the 8,000-character instruction ceiling. Deploy the backend before separately publishing the schema/instructions; use the [reflection validation scenarios](coach-gpt.md#reflection-validation-acceptance) and record live acceptance separately from repository tests.

## Nutrient status and trends (#443)

- [x] Add account-owned targets, supported adult EFSA Adequate Intakes and optional total omega-3 targets; preserve composition and provenance.
- [x] Expose targets once in NUTRITION context and completion per day; keep calorie evidence valid independently of nutrient coverage.
- [x] Add compact daily comparisons and collapsed 7/30-day charts with covered-day averages, estimates, missing-data explanations and accessible descriptions.
- [x] Pass focused API, persistence, context, reflection, Coach, frontend and responsive browser checks, then independent design/QA review.
- [x] Complete the shared-contract release gate, deploy and independently verify the released application identity/readiness.
- [x] Publish and reload exact private GPT schema/instructions; verify 30 Actions and preserved WEEKLY/DAILY contracts.
- [x] Save a small representative sample of accurate nutrient-aware reflections on eligible completed past empty dates, with immediate exact confirmation and independent read-back/archive reload; KEEP successful saves, never overwrite existing reflections.

See [feature behavior and delivery evidence](../nutrient-status.md#delivery-evidence--october-10-2026) and [supervised live acceptance](coach-gpt.md#nutrient-reflection-acceptance-443-october-10-2026); the saved sample required corrections and does not establish unattended first-pass reliability.

## Configurable weekly email delivery

- [x] Keep the owner-only delivery preference in Settings, with Monday 08:00 Europe/Madrid defaults and unchanged Saturday–Friday report/Friday–Sunday outcome windows.
- [x] Preserve immutable snapshots, separate weekly reflections, explicit manual resends, disabled/backfill isolation, and once-per-summary automatic delivery.
- [x] Pass 69 focused backend tests, lint, and 14 browser cases; independent QA passed 49 backend tests and three schedule journeys, and design review passed at 1280/390/376px. Application release and the owner's production Tuesday 08:30 save/read-back are recorded separately in task delivery evidence. Coach Actions and GPT configuration are unchanged; no publication is required.

## Guided exercise estimates

Optional catalog seconds per set or interval and fixed active-time estimates are app-only. Guided drafts snapshot estimates separately from targets and measurements, retain them across pause, minimization, closure and reload, and exclude skipped or omitted work from the exercise total. Explicit overrides apply to breath-counted holds; without an override, these use 45 seconds without converting breaths into measured duration. Saved workout metrics, personal records, Coach domains, Actions, schemas, instructions and reflection contracts remain unchanged; no GPT publication is required.

## Routine completion settings

Automatic-completion checkboxes toggle existing fixed assignments without changing routine names, types or Coach contracts. Pausing preserves check-in history and evidence until reconciliation resumes; existing enabled assignments remain enabled after migration. BEHAVIOR, reflection, Actions, schema, instructions and privacy boundaries remain unchanged; no GPT publication is required.


## Personal in-shape duration

- [x] Keep the configurable body-fat limit and selected-date duration in the app profile/Home flow; preserve the separate Coach PROFILE mapping, Actions, schema, instructions and reflection contracts.

## Dated weekly calorie plans

- [x] Replace the dashboard Typical Calories row with a buffered seven-day Planned calories editor and keep measured intake separate.
- [x] Save immutable account-owned Saturday–Friday target weeks with revision checks; use weekday profile values when no saved week exists.
- [x] Expose effective dated targets in PROFILE and NUTRITION context and state the goal-versus-intake distinction in the private Coach instructions.
- [x] Preserve saved reflection and weekly-summary snapshots; new target comparisons use the requested dates only.

## Weekly workout activity

New immutable weekly snapshots (schema v7) capture nullable strength, cardio and stretching session counts, active cardio seconds and duration coverage for each Saturday–Friday current, previous and matched 364-day period. Each session counts once in every type with non-skipped performed work: TRAINING REPS/SECONDS for strength, TRAINING CARDIO for cardio and STRETCHING (including breath-counted holds) for stretching; categories overlap and repeated exercises of one type still count once; same-date sessions remain separate, warm-up-only and sauna-only records are excluded. Sum actual non-skipped CARDIO durationSeconds once independently of session category; missing duration makes coverage partial, and 90 seconds displays as 1.5 minutes. Plans, strength time, breaths, rest and phase clocks never supply cardio time.

The saved-detail three-period layout and paired email cards group Workout activity with current values primary, dated comparisons, explicit units and partial coverage beside cardio time. The total-session headline is removed; distance, workout energy and strength volume remain. Mobile values stack with their period labels through 760px. Legacy missing fields stay Not available without history reconstruction or zero substitution; newly captured empty periods represent zero recorded activity. Existing Coach weekly context/schema/instructions expose these fields through the same 30 Actions. Deploy before publishing the private GPT update; verify reopened published configuration and fresh read-only scenarios in [Coach acceptance](coach-gpt.md#weekly-workout-activity-acceptance). This source change does not establish production or publication acceptance.

## Automatic meal lookup — October 18, 2026

- [x] Require both FOODS and DISHES before every meal draft or estimate, reuse saved references, and research only missing nutrients.
- [x] Validate and publish the instructions, then verify fresh food-only and recipe-plus-food drafts without lookup reminders or writes.
- [x] Verify GPT-5.6 Medium in a fresh Coach conversation; document that ChatGPT rejected account-wide preference persistence and fresh defaults still use Pro.

## Targeted Coach food search — October 25, 2026

- [x] Bound existing `getHealthContext(FOODS)` to 20 owner-scoped active foods per literal, case-insensitive `foodQuery`; expose normalized `query`, `hasMore` and explicit no-query `preview` metadata.
- [x] Preserve complete app Foods CRUD, DISHES and unrelated context domains, and the existing 30 Action operations; cover 20/21 matches, SQL wildcard literals, ownership, deletion and invalid queries in focused backend tests.
- [x] Update the Action schema and GPT meal instructions to require targeted search and refinement before absence or `addToCatalog` conclusions while staying within the 8,000-character instruction limit.
- [x] Pass the complete release gate, deploy the app, and verify the expected source tree and readiness independently.
- [x] Publish the exact private GPT schema/instructions after deployment; read back version, live version, hashes, visibility, authentication and model, then run fresh read-only food lookup acceptance.

## Coach reusable dish writes

- [x] Extend typed Coach health-entry Actions with owner-scoped `DISH_RECIPE` read, confirmed create and full replacement, saved recipe responses and Dishes notifications; preserve all seven dated entry range rules and 30 Actions.
- [x] Cover confirmation, validation, duplicate names, cross-owner denial, ingredient order/fruit/nutrients and unchanged complete historic meal snapshots in focused backend tests.
- [ ] Pass the complete application checks and candidate Dishes/Meals refresh journey; publish the exact private GPT schema/instructions after deployment and independently read back the saved/live configuration.
- [ ] Probe fresh published-GPT dish versus consumed-meal routing and editable read-before-replacement with zero writes. Record any unverified live confirmed-save behavior under the [live acceptance policy](coach-gpt.md#live-acceptance-policy).

## Weekly recommendation and nutrition delivery

- [x] Keep manual app Actions outside Coach operations and ACTIVE_PLAN.
- [x] Share recommendation semantics across app, HTML and plain text.
- [x] Add optional frozen three-period nutrition evidence to new snapshots and WEEKLY schema.
- [x] Publish the released schema and independently verify saved live hashes.
- [x] Verify fresh read-only weekly context; record user-intended irreversible write acceptance separately.

## Longer general DAILY next action

- [x] Widen only the general DAILY next action to 200 characters and keep other reflection limits unchanged.
- [x] Give Coach a 160-character composition target and an exact final-body count before proposal and save.
- [x] Validate the shared contract, deploy it, publish the private GPT and independently verify source/live identities and a read-only DAILY proposal; see [reflection validation acceptance](coach-gpt.md#reflection-validation-acceptance).

## Daily reflection archive pagination

The app lists saved daily reflections ten at a time, newest first, with an announced range and responsive controls. Page changes focus the first new card; selecting a saved day opens and focuses its detail without resetting the archive page. Refresh retains the current page, and a fresh load starts at page zero even when a dated detail link opens. Loading errors stay within the archive with Retry. The private DAILY Coach overview remains complete and unpaged, so the Coach Action schema and GPT instructions need no publication.

## Independent weekly session counts (#495)

Schema v7 counts each performed category independently once per workout; a single non-skipped qualifying segment is sufficient, and mixed sessions contribute to multiple categories. Preserve same-day sessions, cardio seconds/coverage, other workload metrics and legacy saved values. Update the existing Coach schema descriptions without adding Actions or changing reflection writes. The authorized October 23, 2026 summary repair changes only its nine category counts and version; preserve older snapshots and every reflection. Deploy and apply the targeted repair before publishing the updated private schema; distinguish automated coverage from production readback and fresh Coach acceptance.

## Proportionate feedback for isolated poor nights

With fully covered healthy seven-day sleep results and an existing healthy longer-term trend through the selected date, briefly acknowledge an isolated nightly miss without a plan-score penalty or concern escalation solely for that night. Apply the rule to the title, summary, score rationale, watchouts and next actions; keep the actual nightly result, repeated/worsening evidence and other supported concerns accurate. Missing broader evidence stays unknown. Preserve nightly minima, server-derived warning goals and separately dated current warning evidence; no historical reflection rewriting. Verify the [fresh published scenarios](coach-gpt.md#isolated-poor-nights) and exact saved private GPT configuration.

## Improving trends with unmet goals

Acknowledge supported improvement in reflection summaries and plan-progress rationales even while goals remain unmet. Compare equivalent dated metrics and coverage; calorie direction compares the raw, fully covered seven-day mean with the seven-day window ending one day earlier, under the same goal. Put the direction and remaining gap in `metricsReview.shortStatus` itself (aim for 100 characters; at most 120), for example: “Calorie average is improving but remains above goal.” Stable and worsening evidence receive accurate wording; missing or incomparable evidence supports no invented trend or score. Prefer keeping numeric evidence in Current/Goal and using the short sentence for direction and the remaining unmet goal; any included figures must still fit the 120-character cap. Improvement never overrides server-derived `NOT_MET`. Preserve the compact Current/Goal display, historical reflection cutoffs and separately dated current warning reviews; do not rewrite saved history.

Verify [fresh published scenarios](coach-gpt.md#improving-trends-with-unmet-goals), exact saved private GPT configuration and fixture-backed current/saved warning rendering at mobile and desktop widths. The existing app, API and warning lifecycle need no change.

## Guided review timing corrections

Guided review reuses the manual timing controls for all four phase totals and start/end clocks, deriving session minutes from phases plus sauna rounds. Apply updates the authoritative paused phase timer and saved timing; Cancel, Escape and Close discard the buffer. Unchanged phases retain measured seconds, and exercise/set measurements, content and planned targets remain separate. Corrections survive reload and final Save with the existing Europe/Madrid end-time contract. This is app-only: Coach receives the saved timing through existing TRAINING/assessment fields; Actions, GPT instructions, privacy and reflection contracts are unchanged, so no private GPT publication is required.

## Guided-to-manual continuation

Continue manually transfers the same guided recording into the existing account-scoped manual draft, capturing elapsed phase and active-exercise time and retaining skipped sets, remaining planned entries, notes and immutable targets. Unfinished entries remain labeled for review; transfer itself writes no workout. The destination editor lock and durable draft must succeed before guided ownership is released. Close/reload resumes the paused manual draft, and its original recording key makes Save retries idempotent. Pending navigation/account changes retire the handoff; an existing manual draft or a storage/load failure leaves both prior drafts intact. Saved TRAINING and assessment fields use the existing contract, so Actions, GPT instructions, reflection schemas and privacy remain unchanged; application deployment is sufficient.


## Selected-date dashboard evidence

Daily Sleep values use the exact selected-day record, with Not recorded for missing days. Last Weight, Last Pressure and Latest Lipid Panel use the latest measurement through that date and retain its actual date, even without enough trend evidence. Body trend windows and streak durations use the selected cutoff; loaded body and sleep trends recompute on navigation. The audit retains already-dated mood, back pain, nutrition, routines, actions, workout and Coach summaries; explicit current Coach warnings, all-time records and independently selected Monthly/Year/All history charts keep their separate scopes. This is app-only selection/rendering: no health-record writes, API/schema, GPT instructions, reflection, assessment or privacy change is needed. Application deployment and read-only historical-date acceptance are sufficient.

## Decision history deletion

The app supports confirmed deletion of owned wins and misses. Deletion removes the live DECISIONS entry and recalculates counts, rates and streaks on subsequent reads; it preserves saved reflections and weekly snapshots. Linked 15-minute pauses retain their lifecycle, answers and timestamps with a null decision reference, and completed-action retries never recreate the deleted decision. Coach Actions, schema, instructions and privacy boundaries remain unchanged; no GPT publication is needed.

## Reliable daily reflection saves

Daily plan-progress rationales allow 500 characters in storage and the API; Coach drafts aim for 400. DAILY accepts optional `confirmed:true` and rejects false, while older callers may omit it; WEEKLY still requires true. Keep exact proposal confirmation, paired score/rationale validation, other compact limits and atomic current warning review. Deploy the widened column and backend before publishing the matching 30-Action schema and instructions. Verify 500/501 boundaries, omitted/true/false confirmation, preserved history, mobile/desktop wrapping and an explicitly authorized existing-reflection update through the published Coach with independent readback.

## Complete meal proposals without estimate opt-in

- [x] Require automatic research and defensible comparable-food estimates before a complete, validated meal proposal; preserve source, reference, confirmation and nutrient contracts.
- [x] Keep the instruction change within 8,000 characters and the existing 30 Actions; update the matching plan and acceptance criteria.
- [x] Validate readable meal Action/schema preparation descriptions, preserving schema structure and all 30 Actions; publish and independently verify exact saved/live instructions and schema with unchanged privacy and authentication.
- [ ] Verify fresh read-only Instant and Medium drafts for the clarified reported dinner, catalog nutrient gaps (including Apple EPA+DHA/ALA in a new meal), new foods and genuine portion ambiguity; require an independent source for total omega-3 and record evidence separately from persistence coverage.

Acceptance remains failed after version 169: Medium's two-food draft and both ambiguity gates passed, but the nine-food drafts remained incomplete and Instant substituted ALA for total omega-3. Review the scope for source-backed preparation and validated nutrient mappings before claiming delivery; see the [verification record](coach-gpt.md#proactive-meal-preparation-verification--november-7-2026).


## Limited-search meal estimates

The approved instruction-only recovery uses saved foods and recipes first, then at most one external search query per food with missing values. Read useful results and finish with reasonable sourced similar-food estimates when exact values are not readily available; no repeated precision searches, estimate opt-in or partial proposals. Correct arithmetic before the full proposal, keep independent nutrient meanings and existing source/flag/confirmation contracts, and ask only for material unresolved identity, quantity, conflicts or a genuinely unsupported comparison. Catalog Actions do not consume the external-search budget.

Verify two fresh original nine-food requests on each actual Instant and Medium setting, plus catalog gaps, unavailable brands, ambiguity and implausible protein. Check calculations, source attribution, the search budget and exact Action arguments. A temporary historical meal save/readback/delete is authorized with catalog additions disabled; baseline and verify cleanup of data and test notifications, recording any irreversible push delivery. Preserve the original conversation and real meals.

- [x] Publish and independently verify the limited-search guidance and one evidence-driven full-proposal follow-up; retain all 30 Actions and the unchanged API structure.
- [x] Run two fresh nine-food requests on each actual Instant and Medium setting and audit their proposals; preserve before/after meals and foods.
- [ ] Pass the full behavioral matrix: one Instant proposal still omitted references and miscalculated totals; source/subtype evidence remains inconsistent, and the raw per-food search count is unavailable.
- [ ] After acceptable proposals, verify the wider edge cases and authorized temporary save/readback/delete; these were not attempted after the final candidate failed acceptance.

Version 171 is live with 7,997 instruction characters; Coach configuration and all 18 tests passed. Workflow state is DEVELOPED at the user's explicit request, with unresolved acceptance findings retained. See the [verification record](coach-gpt.md#limited-search-meal-estimate-verification--november-7-2026). No further revision or backend expansion is implied.

## Readable meal save confirmation

Prepare and validate the complete nutrient payload internally, retaining consumed/reference values, sources, estimate flags and bounded research. Show a concise summary of date/time, foods and portions, estimated calories/macros, any rating and material assumptions or catalog additions, then ask “Save this meal?” Do not ask the user to validate nutrient estimates. Show JSON only when explicitly requested; that request permits display, not a write. Clarify material identity/quantity gaps and require renewed save consent for a materially changed summary. Save the matching complete payload only after consent and read it back before reporting success.

This presentation refinement supersedes the older full-JSON display requirement. Existing nutrient-source acceptance limitations remain recorded; this change does not claim to resolve them. The backend, Actions structure and persistence contract are unchanged. Publish only the private GPT configuration and verify its exact saved/live hashes. Check fresh banana/kiwi and mixed-meal proposals on actual Instant and Medium, a material portion ambiguity and an explicit JSON request; require no write before consent. Read-only acceptance is sufficient for this display change, so do not create artificial health records.

Published version 173 preserves private access and all 30 Actions; configuration and 18 tests passed independently. Four fresh Instant/Medium food drafts passed readable presentation without JSON or estimate approval; explicit JSON remained read-only and actual-intake ambiguity prompted clarification. This closes the presentation refinement only; the older nutrient-source/persistence acceptance limits above remain applicable. See the [verification record](coach-gpt.md#readable-meal-confirmation-verification--november-7-2026).

## Weekly review and shared nutrient feedback — November 8, 2026

- [x] Add optional frozen workout targets, classification rules and precise nutrient assessment values to the existing weekly context.
- [x] Align the app and future email on reference-only default vitamin D and independently assessed omega-3 forms.
- [x] Keep all 30 Actions and preserve food provenance, historical snapshots and confirmation rules.
- [x] Publish the updated private GPT schema/instructions after deployment and independently verify saved/live configuration and read-only nutrient feedback; see the [verification record](coach-gpt.md#weekly-nutrient-feedback-verification--november-8-2026).

## Indoor and outdoor walking

Walking split: existing workout catalog/search and saved-workout contracts expose Indoor walking and Outdoor walking. The assigned weekly Long outside walk rule uses recorded outdoor intervals over 40 minutes in one session; no new Action or GPT instruction/schema publication is required. Historical workout targets and archived plans remain unchanged.

## Per-exercise planned rest

Workout plan targets expose optional nonnegative whole `restSeconds` through app and Coach reads/writes, independently per exercise occurrence and session. Zero means no rest; absent/null uses zero for warm-ups and stretching or the existing normal preference (initially 60 seconds) for other exercises. Guided overrides stay in the local workout draft and preserve the saved plan and normal preference. Zero advances directly after completion; positive rest keeps the completed exercise’s prepared choice, and Rest now remains available at zero. Publish the additive Action schema; existing full-plan preservation and confirmation instructions remain applicable without changing the instruction block. Completed workout and reflection contracts are unchanged.

## Weekly review navigation and current actions

The app uses scrollable review/measurement tabs, displays both saved comparison periods, explains absent historical workout targets, and reads all current actions for today in Europe/Madrid through the existing Actions API. Review cards are read-only; Home and Actions retain their existing controls. Saved snapshots, recommendation activation, email and Coach contracts remain unchanged; no GPT publication is required.

## Minor first calorie breach

New calorie-only warnings tolerate the first raw seven-day excess of at most 5% only when the preceding completed seven-day window met the same goal. Consecutive excesses and first excesses above 5% remain eligible; repeated reviews of one date never advance persistence, and missing evidence cannot prove a first breach. Keep exact goal status, other supported concerns and existing warning history unchanged. The shared creation check covers standalone and DAILY/WEEKLY writes with atomic reflection rollback. Deploy the application before publishing the matching private GPT instructions; verify the exact published configuration and fresh read-only boundary scenarios.

## Meal confirmation continuity

Meal preparation must finish the complete consumed/reference nutrient payload before offering a readable save confirmation. After confirmation, any remaining defensible comparable estimates are completed without another estimate opt-in or exact-brand verification pause, followed by the write and readback in the same turn. Material changes still require a revised summary and renewed confirmation; genuinely unsupported comparisons must name the food, nutrient and missing basis. An unattempted save is "not yet submitted", never an API failure.

Acceptance covers the reported multi-food lunch through clarification, complete proposal, one confirmation and Action/readback, plus new-food gaps, genuine ambiguity and changed-proposal consent. Preserve source honesty, independent omega-3 meanings, ten consumed/reference nutrients, one external search per food with gaps, 30 Actions and private authentication. Verify candidate behavior, saved/live publication and production persistence separately; the earlier limited-search and readable-summary checks do not establish this full journey. Live writes require reversible cleanup of every effect, including push notifications.

The meal estimate policy accepts food-specific model estimates after saved-reference lookup and bounded research, with explicit basis, uncertainty and estimate flags. It supersedes mandatory reported-zero and separate-isomer proof for approximate new/changed food proposals; actual source claims still require a source that was read. Preserve known labels, independent nutrients, matching references, arithmetic and consent. Do not backfill or relabel historical data.

The earlier client-calculated preflight used Code Interpreter with Decimal/HALF_UP scaling. New meal proposals now require a server-prepared preview ID. Reuse that computed body for inspection and confirmation, preserve known reference values, disclose every catalog addition and keep registration false for uncertain matches. Verify the calculation capability in the saved/live GPT configuration.

- Salt delivery: implement grams/coverage/strict personal limit, reviewed all-date owner enrichment, version 3 food replacements and coordinated private GPT publication; verify immutable history, saved/live configuration and a fresh no-save proposal.

## Automatic ratings on recording

Verify meal and workout saves and edits across the app and Coach, including legacy scores, same-day ordering, multi-session days, missing evidence and historical plan boundaries. Deploy the backend rules and private GPT together and verify a read-only rules and stored-evidence request after publication.

- Saturated-fat delivery includes version 4 Coach writes, owner-wide historical estimates, one-time recalculation of earlier automatic meal scores and publication of the matching private GPT configuration.

## Private Coach migration to ordinary Chat

Use the [plugin cutover checklist](../../plugin/README.md#acceptance-before-switching-the-app) for the owner-only ChatGPT Sites connector. Record fixture save/readback, installed-plugin behavior, production read and app-link verification as separate evidence. Keep the original private GPT available through the switch.

### Meal-save acceptance

Replay the 23:30 dinner with four California rolls, miso soup, two-thirds of a plate of chicken yakisoba, and two servings of protein milk with 60 g of cereal overall. Check the corrected quantities and time in the ordinary preview, then verify one matching stored meal after confirmation and a lost-response replay in an isolated account. Check both published coaching interfaces against the same scenario. Keep synthetic writes in the fixture.
