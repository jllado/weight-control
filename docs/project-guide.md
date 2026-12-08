# Project Guide

Use this guide to locate implementation areas and validation before broad searches.

## Read path

For a narrow task, read the source-of-truth row and standard command, then the matching task-routing row, cross-cutting flow, and validation entry. Use the targeted searches below before scanning a complete frontend or backend tree.

Before implementing any change, use the task-routing table, targeted searches, imports, and service calls to find similar existing features. Use the closest implementation as the reference and extract a shared component, helper, service, or other suitable abstraction when behavior or UI would otherwise be duplicated.

## Sources of truth

| Concern | Current value | Authoritative source |
| --- | --- | --- |
| Backend language and framework | Java 21; Spring Boot 3.5.0 | `backend/build.gradle` |
| Backend build | Gradle wrapper 9.0 | `backend/gradle/wrapper/gradle-wrapper.properties` |
| Frontend | Vue 3 with Vite and PrimeVue 3 | `package.json`, `vite.config.mjs`, `src/main.js` |
| Frontend package manager | Yarn v1 | `yarn.lock` |
| Browser tests | Playwright | `package.json`, `playwright.config.js` |
| Database | MariaDB 11.8 with Flyway migrations | `docker-compose.yml`, `backend/src/main/resources/db/migration/` |

Use the checked-in Gradle wrapper, not system Gradle. Use Node 24.21.0 from `.nvmrc` (`nvm use`) and Yarn 1.22; `package.json` enforces the Node major/minor.

## Standard commands

Run frontend commands from the repository root. Lint and production builds first validate Coach configuration; run the same check before publishing GPT changes:

```bash
scripts/check.sh frontend install
yarn serve # port 8080; /api proxies to localhost:8081
scripts/check.sh frontend check:coach # schema and GPT instruction limits
scripts/check.sh frontend test:coach # validator regression tests
scripts/check.sh frontend test:coach-plugin # Sites tool contracts and synthetic save/readback (install plugin/site dependencies first)
scripts/check.sh frontend lint
scripts/check.sh frontend build
scripts/check.sh frontend test:e2e
scripts/check.sh frontend test:pwa # rebuilds Vue CLI baseline and tests real worker upgrade
scripts/check.sh frontend playwright test --grep "test name"
```

Standalone checks within one worktree are sequential and use one validation lock. Wait for exit, including cleanup, before starting another run; do not bypass the helper with raw build commands. Stage logs and `timings.tsv` are stored under `tmp/checks/`. For releases, run focused checks before the candidate commit, then build artifacts with the `artifacts` profile unless shared infrastructure, authentication/authorization, shared contracts, dependency/toolchain, build/deployment/PWA work, an explicit plan, or unclear risk requires the complete gate.

The isolated UI-library evaluation has its own dependencies and synthetic server; run its commands through `scripts/check.sh frontend --cwd tools/ui-library-spike <command>`. See the [milestone 3 evidence and decision](frontend-modernization/milestone-3.md); the harness is excluded from production routes, bundles and deployment source sync.

The gate also runs a separate real-service-worker Vue CLI → Vite acceptance test before rebuilding production assets; see [milestone 2](frontend-modernization/milestone-2.md).

The [validated release gate](release-improvements/results.md) runs frontend and backend pipelines concurrently under one lock, with two fully parallel browser workers and zero retries. Operations within each pipeline remain sequential. Pass `sequential` as the artifact helper's second argument for the complete fallback; never launch separate checks concurrently. Cancellation drains active stages before releasing the lock.

For browser tests in separate worktrees, set `WEIGHT_CONTROL_E2E_PORT` to an unused port; the default is 4173. The same override works with the release-artifact helper.

Run backend checks from the repository root (the helper invokes the checked-in Gradle wrapper):

```bash
scripts/check.sh backend bootRun
scripts/check.sh backend test --tests "*RelevantServiceTest"
scripts/check.sh backend test
scripts/check.sh backend build
```

Run `docker compose up --build` only for full-stack or container-specific validation. Follow `AGENTS.md` for deployment and operational authorization.

## Runtime architecture

```text
Browser/PWA -> Caddy -> Vue frontend
                    -> Spring Boot /api -> MariaDB
Push service worker -> notification action URL -> Vue route/query action -> backend API
ChatGPT Chat -> private Coach plugin -> owner-only Sites Worker /mcp -> /api/chatgpt-actions/**
Private Coach GPT -> /api/chatgpt-actions/**
/api/chatgpt-actions/** -> owner bearer authentication -> scoped application services
```

- `src/main.js` registers global Vue and PrimeVue dependencies, `src/router.js` owns routes, and `src/App.vue` owns application navigation and dialogs.
- Owner and invited tester accounts share the deployment and database. `BetaAccessService` binds invitations to verified Google identities and checks membership on session renewal. Tester tracking and export use `/api/beta/`, the dedicated Flyway-managed tester tables and `components/beta/`. See [beta operations and data boundaries](beta-readiness/plan.md).
- Account language is persisted by `/api/account/preferences`. Use the reactive helpers in `src/i18n/` for interface text, preserve user-authored text and use stable codes for actions. The server uses `DeliveryLanguage` for generated notifications and email. The tester's optional ChatGPT handoff previews locally and requires an explicit copy.
- Compact row/card actions use `CompactAction` (required icon and accessible name, optional awaited action); shared `action-group`/`action-group--compact` styles in `App.vue` own spacing and alignment. See [the button audit](button-audit.md).
- Save forms use `SaveFields` with local pending state; standalone mutation buttons use `ActionButton` with an awaited callback. See [save performance and feedback](save-performance.md) for the local audit and validation.
- **Open Coach** uses the build-time `VITE_CHATGPT_COACH_URL`. The plugin destination is its ChatGPT landing page, where **Try in chat** starts a conversation. To roll back the launcher, restore the previous private GPT URL and rebuild and deploy the frontend. See the [Sites build and cutover guide](../plugin/README.md).
- Components call feature helpers in `src/services/`; helpers use `src/services/api.js`, which prefixes `/api` and includes the session cookie.
- Production Caddy routes public assets through an explicit allow-list before the SPA fallback; deployment passes rendered configuration to Caddy reload through stdin so atomic file replacement cannot leave its running bind mount stale.
- Release builds embed their Git source-tree identity in HTML and public read-only `/api/version`; `scripts/verify-deployment.py <base-url> <expected-tree>` verifies both identities and readiness without a browser or login. See the repository release skill for the delivery gate.
- Backend requests follow controller -> DTO/service -> repository/domain; controllers resolve the authenticated user and services own business rules.
- `Home.vue` coordinates dashboard loading and routine, check-in, and measurement route-query actions.
- `WeeklyCaloriePlanService` resolves saved dated targets ahead of weekday profile defaults for the dashboard editor and Coach context. Dashboard projections use each dated calorie record first, including incomplete days and zero, then its saved target or weekday default; meal refreshes recompute the row, weekly average and maximum comparison without changing saved targets. Intake colors use intended targets for the matching recorded dates in both displayed weeks. Pending or failed plan reads leave unlogged projections and target comparisons unknown, with failed reads reported visibly.

Settings → First day of planning week schedules a weekday change for its next occurrence in Madrid. The default is Saturday. `PlanningWeekService.period` and the frontend `PlanningWeek` model resolve the historical date, including a shortened week before a change. Reports freeze the inclusive dates, prior comparisons, and outcome window (closing day through two days later). Date pickers display Monday through Sunday. The planning-week setting controls reporting periods independently of the picker, rolling windows, and scheduled delivery days. Weekly calorie targets stay attached to dates even when their reporting period changes.

The workout plan review is due on its saved Madrid date. The dashboard and outgoing weekly email show the reminder while the active plan is due. Editing the review date keeps its workouts in effect. New weekly snapshots capture the latest earlier reading for each missing follow-up separately. Emails render those values as dated context.

## Task routing

| Product area | Frontend starting points | Backend starting points | Tests and detailed docs |
| --- | --- | --- | --- |
| Application shell and authentication | `src/App.vue`, `src/router.js`, `src/state.js`, `src/services/api.js` | `AuthController`, `AuthService`, `security/` | `tests/e2e/login-and-push.spec.js`, backend auth/security tests |
| Dashboard and daily status | `Home.vue`, `DashboardService.js`, `StatusService.js` | `DashboardController`, `DashboardService`, `DailyStatusSnapshotService` | Dashboard service tests, Home Playwright scenarios |
| Notifications and reminders | `Home.vue`, `PushNotificationPrompt.vue`, notification/routine services | `PushController`, `InAppNotificationController`, push, notification, routine services | Push, notification, routine tests |
| Body, vitals, and progress photos | Weight, blood-pressure, lipid, photo components and services | Matching controllers/services, `PhotoStorageService`, personal-record mutation services | Feature service/controller and history/form tests |
| Mood, sleep, back pain, and sickness | Matching history/form components and services | Matching controllers/services and DTOs | Feature backend and Home/history tests |
| Nutrition and fasting | `CalorieHistory.vue`, routed `MealEditor.vue`, `MealForm.vue`, `DishForm.vue`, recipe components (`DishRecipeEditor.vue`, `DishRecipeList.vue`), `FoodList.vue`, `model/Dish.js`, fasting forms, nutrition services | Calorie, nutrition, meal, fasting controllers/services; `DishNutrition` scaling, `DishRecipeService`, `CatalogFoodService`, and user-owned recipe ingredients | Nutrition migration/service and calorie-area tests |
| Routines | `RoutineList.vue`, `Home.vue` | Routine controllers/services | Routine and reminder tests |
| Daily Actions and weekly recommendations | `Actions.vue`, `ActionCard.vue`, `DashboardActions.vue`, `ActionService.js` | `ActionController`, `ActionService`, `ActionRecommendationService`, `WeeklySummaryPresentationMapper` | `docs/actions.md`, Actions persistence/HTTP and Playwright tests |
| Medications and dose reminders | `MedicationList.vue`, `Home.vue`, medication service/model | `MedicationController`, medication and notification services | Medication service, reminder, and Playwright tests |
| Workouts and assessments | `WorkoutDiary.vue`, routed `GuidedWorkoutPage.vue`, global `GuidedWorkout.vue`, workout models/services | Workout and exercise controllers/services, `WorkoutAssessmentService` | Workout tests and Coach docs |
| Personal records | `PersonalRecords.vue`, `PersonalRecordSummary.vue`, `PersonalRecordService.js` | `PersonalRecordController`, calculator, mutation, query services | `docs/personal-records/`, backend/Playwright tests |
| 15-minute rule | `App.vue`, `UrgePause.vue`, `UrgePauseService.js` | `UrgePauseController`, `UrgePauseService`, `UrgePauseScheduler`, `UrgePauseRepository` | Urge pause service/controller and Playwright tests; Coach BEHAVIOR context |
| Wins and misses | `Home.vue`, `DecisionOutcomeForm.vue`, `DecisionOutcomeHistory.vue`, `DecisionOutcomeService.js` | `DecisionOutcomeController`, `DecisionOutcomeService` | Decision service/controller/migration tests and shortcut/history Playwright scenarios |
| Coach and reflections | `Reflection.vue`, `CoachWarnings.vue`, Coach/reflection services and settings | ChatGPT Action, context, reflection, constraint, plan and `CoachWarningService` services | `docs/coach/`, Coach backend tests |
| Weekly summary archive and detail | `WeeklySummaries.vue`, `WeeklyMetricTable.vue`, `DashboardActions.vue` (read-only current actions), `WeeklySummaryService.js`, `model/Reflection.js` (copied prompt) | `WeeklySummaryController`, `WeeklySummaryService`, `WeeklyReflectionService` | `tests/e2e/weekly-summaries.spec.js`, `docs/coach/plan.md` |
| Configuration and deployment | `.env.example`, `docker-compose.yml`, `infra/ansible/` | Spring configuration and deployment templates | `README.md` |

Follow imports and service calls from these starting points rather than enumerating complete trees.

The app's daily reflection archive reads fixed, newest-first ten-row pages from `GET /api/reflections?page=N` (zero-based), while Home reads the default first page for its latest-reflection advice. The private DAILY Coach overview remains a separate unpaged `getOverview(User)` contract; paging the app does not change its Actions, schema or GPT instructions.

Every new DAILY and WEEKLY reflection save carries `warningReview` with today's Europe/Madrid date, exact active warning IDs/versions and explicit new-warning arrays. The shared warning review service validates raw consecutive-window metrics under the user-row lock before the weekly summary lock; reflection, warning changes, immutable snapshot and success notification commit or roll back together. Historical reflection prose retains its cutoff while current warning evidence is separately dated. The backend derives `MET`/`NOT_MET`/`UNKNOWN`: all required goals met resolves existing warnings, missing values/goals/coverage cannot resolve and new all-met warnings are rejected. New calorie-only warnings also apply the dated first-breach eligibility rule: at most 5% above the goal with a fully completed preceding seven-day window at goal is rejected before persistence, without changing exact goal status or existing episodes. Ordinary reads never mutate lifecycle. Legacy DAILY/WEEKLY snapshots stay null; a completed review without warnings stores empty `items`. See [rolling warning metrics](coach/plan.md#rolling-warning-metrics) for source fields, goals and compact display.

## Cross-cutting flows

### Frontend API changes

1. Start from the route or screen component.
2. Follow its helper in `src/services/` and reuse `src/services/api.js`.
3. Match existing request and response conversions.
4. Locate the matching backend controller and DTO before changing the wire contract.

### Food catalog and nutrition portions

- Nutrition → Foods uses `FoodService.js` and session-authenticated `/api/foods` CRUD; meal and recipe pickers reuse independent catalog snapshots.
- Coach DISHES context exposes current identifier-free recipes; FOODS returns up to 20 active owner foods per targeted `foodQuery` with `query`, `hasMore`, and `preview` metadata. An omitted query returns an incomplete preview, never evidence that a food is absent. Both are independent of consumption dates; meal writes retain confirmation and expand recipe portions into foods.
- `MealService` registers only Coach foods marked `addToCatalog` in the confirmed meal transaction; manual meal saves do not extend the catalog. Coach selects genuinely new foods after targeted FOODS searches; truncated previews and uncertain matches remain meal-only. Deleted or renamed names remain suppressed until explicitly added through Foods.
- `DishForm.vue` optionally scales nutrition; disabling its toggle redefines the portion reference without changing recorded nutrition values.

- Dashboard → New meal offers the latest 14 earlier nutrition days while no meal type is selected, only when the dashboard date has no meals. Day and meal choices show a food summary, source date and kcal. A copied day is an independent editable draft; one session-authenticated `POST /api/meals/copy-day` saves every meal atomically to the fixed dashboard date.
- Day-copy snapshots preserve consumed nutrients, portion references, provenance, unknown values and saved aggregates exactly; ordinary meal writes retain their reference-scaling contract. Intentional draft portion edits use the existing scaling toggle. The batch coordinates ordinary and Coach meal mutations through the user lock, then reconciles fasting, routines and personal records. It does not copy ratings, completion flags or assessments, or add a Coach Action.

- Food snapshots include independent saturated-fat values, reference portions and provenance. See [food nutrients](food-nutrients.md) for scaling, coverage, Coach contracts and historical enrichment.
- Settings → Meal preferences controls the [automatic meal rating](coach/meal-rating-rules.md). The app and Coach use the same saved score and explanation.

### Backend persistence changes

1. Add an append-only Flyway migration and update only the necessary domain and repository persistence concerns.
2. Keep business rules in the service and HTTP mapping in existing DTO files.
3. Add service tests and controller/DTO tests when the external contract changes.

### Overnight heart rate

Dashboard → current warnings combines the active overnight heart-rate reasons in one card. It uses recorded sleep dates, the latest 30 prior valid readings for a rolling median, effective-dated personal alert thresholds, and two 14-day means against the preceding 30-day mean. The warning and Overall progress replay owner-owned positive readings after app or Coach sleep changes. Settings holds the accepted threshold. Overall progress compares elevated/assessable nights across the two 30-day periods, counting overlaps once and preserving both fractions when evidence is sparse.

### Numeric dashboard trends

For rolling 30-day trend averages, the most recent 7 calendar days have weight 15, the preceding 18 have weight 10, and the oldest 5 have weight 5. Each comparison period uses its own end date in Europe/Madrid. The denominator includes only recorded values for that metric. A recorded zero counts. Daily totals, raw counts, point-in-time comparisons and blood-pressure stages retain their own calculations.

Overall progress compares its two adjacent 30-day periods on the original −2 to +2 scale. Each eligible metric contributes its established share of the available metric weight. Details show the contributions used for the displayed score.

Home’s Meal ratings and Nutrition meal lists use the recorded start time, earliest first on the selected day. Equal times follow the original order, and meals with an unknown time appear last.

Daily totals show grams and calorie share for protein, carbs and fat. Each macro opens its recorded food contributions grouped by meal. On open days, reaching the protein minimum or exceeding a fat or carb ceiling sets the row color. Completing the day also assesses totals that were still pending.

The daily saturated-fat color uses the selected date’s effective percentage and the calories logged so far. A complete food total can establish either outcome as meals are logged. A partial total can establish an excess when it already exceeds the current limit. The dialog gives the gram limit and estimate details.

### Dashboard entry warnings

The Calories tab and day-completion button must use the same `is_calorie_entry_missing()` method; any meal recorded for the selected date, including a zero-calorie meal or snack, clears the calorie warning.

### Dashboard notification actions

1. Backend notification DTOs generate action URLs with route-query parameters.
2. `Home.vue` preloads data required to validate the action, opens the modal above dashboard loading, then loads remaining dashboard data.
3. Saving or dismissing clears the relevant parameters and follows the notification-specific dismissal rules.
4. Opening a reminder push preserves its notification ID and pending bell reminder for Record, Snooze, or Dismiss; non-reminder pushes retain their dismiss-and-open behavior. Explicit Dismiss clears the matching notification, and Snooze postpones only that occurrence.

### Recorded workout sessions

- Guided workouts use `/workouts/guided` as a focus view without the global toolbar. Current and next summaries show pictures, names and saved targets; new work without an original target is marked unplanned, and exercise explanations open in Details dialogs with their type. Edit set remains a buffered shortcut, while the top Edit workout action stays available during recording, completion and review and opens the shared `WorkoutEditor.vue` against a local buffer with Apply/Cancel and read-only timing. Review edits return to review, preserve recorded completion/phase times and planned targets, and keep omitted exercises excluded; entered additions have no invented exercise time. Cardio calories and heart rate appear in the review summary. Cancel, Close and Escape discard buffered guided edits and restore header focus; Save disables editing. The authenticated global `GuidedWorkout` coordinator provides account drafts, timers, editor ownership and wake lock across route changes; protected routed views wait for authentication and that provider before mounting once, while Login retains the public fallback. Rest now opens the current exercise’s rest duration. Start rest remembers that voluntary duration for this exercise in this workout and starts the timer. Completing a standalone set with positive rest offers the rest dialog when more sets remain. Within a superset round, the next exercise goes directly to Get ready. Between rounds, Continue and Rest 1 min appear inline. The last set goes straight to completion. Cancel keeps the previous duration and the set in progress. Continue resumes the same set with its active elapsed time preserved, including after dismissal or reload. Skip and Remove appear directly below Complete set and Rest now. Back joins them when a previous set is available. Skip and Remove each ask for confirmation and show the number of unfinished sets affected. In the guided workout editor, Remove superset clears the selected group after confirmation and Apply. Ungroup keeps its individual exercises. Remove all opens a confirmation that names the phase and counts the affected exercises, including their completed sets. Apply removes those exercises from the guided workout. Other phases and the saved training plan keep their exercises. Before starting from today’s plan or the workout editor, the estimate shows the total duration and finish time if you start now. Guided mode pairs time remaining with estimated finish and groups secondary clocks under Timing details. Applying an edit or completing a set recalculates the remaining sets, preparation, applicable rest and sauna rounds. Completion shows zero remaining and the recorded finish time. The workout selector marks planned durations with ~ and shows the recorded minutes for previous workouts. Minimize retains the floating panel and ownership, while Close releases ownership and screen lock without pausing or discarding the draft.
- **Continue manually** in the guided Edit workout dialog carries its valid pending edits and recorded progress into manual entry. **Return to guided mode** reopens the same recording. After reloading, use **Resume workout** to reopen the manual draft. Returning picks the next unfinished set or opens the completed review. **Skip** records the remaining sets of the selected exercise as skipped. **Remove** omits those sets from the recorded workout. Both actions show the exercise name and count before applying.

Planned and recorded sessions may carry a sauna flag with ordered whole-minute rounds. A sauna-only record is valid without exercise lines. Recorded rounds are separate from the immutable planned-round snapshot; their sum contributes once to elapsed session duration alongside any existing warm-up, training, cardio and stretching phases. The four phase timers and training-only exercise workload remain distinct from sauna exposure. Coach plan, TRAINING and assessment responses expose these fields through existing Actions; the private GPT schema/instructions require separate publication after application deployment.

- New manual sessions from the diary or dashboard first open a source confirmation in `WorkoutEditor.vue`; `WorkoutSourcePicker.vue` offers Previous workout and Planned workout choices there. Continue opens scratch or copies the selected source into the editor, where the source pickers are absent; Cancel, Close and Escape restore trigger focus without creating a draft, timer or record. Editing, planning and timer resume bypass confirmation.
- Planned choices include every session of the current Monday–Sunday commitment in source order, identified by plan/day/session independently of the destination date. Previous choices remain the latest 40 sessions through that date. Optional source loading, failure/retry and empty states are independent; cancelled or superseded reads cannot replace current choices. Planned targets and rounds are deeply independent snapshots; recorded exact seconds remain visible and survive Save/reload.
- A date may contain multiple independent workout sessions; dashboard `currentWorkouts`/`previousWeekWorkouts` lists and `/workouts/preload?through=YYYY-MM-DD` include all applicable sessions, with preloads capped at 40.
- Home → Workout → Add sauna immediately copies the latest saved sauna on or before the selected date through `/api/workouts/sauna/latest?through=YYYY-MM-DD`. The owner-scoped query filters sauna before limiting one ID, ordered by date, creation time and ID descending, then loads its details. The copy preserves completed exercises, units, exact durations, rounds and phase totals while clearing clocks, notes, identity and plan provenance; wholly skipped lines are omitted and partial supersets are ungrouped when ordinary validation requires it. It uses the existing workout save path with a new recording key retained across uncertain-response retries; definitive validation rejection reloads the source, date navigation cannot redirect a pending save, and a refresh retry cannot create another session. Lookup remains independent of ordinary entry. The shortcut opens no form or timer, and no eligible history disables it. Coach contracts remain unchanged.
- Diary pagination counts complete training dates, newest first; sessions retain start-time ordering with untimed entries last, then creation order. Daily alignment credits each outstanding plan session once within the owner’s planning week. Demand uses the work on the recorded date. Closed weekly reports freeze the dated matches in `workoutTargets.schedule`. The meal save path rates each meal from its own dated nutrition and preceding intake. Coach reads both rule definitions through getRatingRules. See the [meal](coach/meal-rating-rules.md) and [workout](coach/workout-rating-rules.md) rating rules.
- Dashboard attendance counts distinct dates and sums all session workload; Coach TRAINING groups sessions and one assessment by date. Session duration remains separate from exercise workload; reflection session counts and contracts remain unchanged.
- Diary queries limit dates and preload queries limit session IDs in the database before fetching exercise details; the mobile diary mounts only its card layout. Tabs load on first use and retain their state within the workout screen; Plan shares the exercise catalog and displays independently of its loading.

### Weekly training balance

Workouts → Training balance and the dashboard Workout header action open `/workouts?tab=training-balance&date=YYYY-MM-DD`. Authenticated `/api/workouts/training-balance` queries every session throughout the selected Europe/Madrid planning week and returns exact saved TRAINING REPS/SECONDS segment counts for all eleven primary muscle groups. Exercise editing requires one primary group for strength exercises; historical weeks use current classifications without rewriting records. Cardio, warm-ups, stretching, sauna, plans and drafts do not contribute. Weekly summaries and Coach/reflection contracts remain unchanged; see the [feature plan](training-balance/plan.md).

### Workout phase timers

- `WorkoutTimerService.js` persists one account-scoped timed draft in browser storage; Web Locks serialize editor ownership across tabs. Timestamp differences recover elapsed time after backgrounding or reopening, and stopped gaps are excluded.
- Workout entry supports warm-up, training, cardio and stretching timers, manual stopped corrections, and review before Save. `WorkoutTimerResume.vue` restores the complete draft from the app shell; Close keeps it and Discard removes it. Timers do not synchronize across devices.
- Saved `cardioMinutes` is nullable for older three-phase records; new phase totals include cardio. Phase rounding happens after accumulation, while exercise-duration metrics and reflection contracts remain unchanged.
- Guided workouts start a separate four-phase timer when recording begins, switch phases after each completed set, and preserve running time across Close or reload. One primary Complete set control validates and records exactly one current set, then asks whether to start rest when another guided step remains; the rest timer starts only after Start rest. Completing the set advances the current step immediately; Continue without rest clears the prepared choice. Decide later or dismissing the dialog keeps the completed set and prepared choice saved, so the control becomes Choose rest; after rest starts it becomes View rest timer, and closing the dialog leaves the countdown running. Back cancels a prepared choice or active rest countdown and returns to the prior set for editing, while preserving phase-time accounting. Reopening a prepared or active choice never completes another set. Rest adds time to the current phase and total, stays active past zero until Continue, pauses with the phase timer, survives reloads, and is excluded from exercise time; the final set instead opens the existing completion screen with focus on Review and no rest choice. Older saved final-rest choices remain resumable without creating new ones. Optional per-exercise plan rest seconds override defaults: warm-ups and stretching use zero and other exercises use the existing per-account preference, initially 60 seconds. Guided settings affect only that exercise in the current draft and survive reload; zero skips the rest choice, while positive rest retains the prepared choice for the completed exercise. Rest now remains available at zero, and active rest can be extended by 30 seconds. Review stops timing. Current exercise records appear beside applicable set fields, and the next preview includes saved targets. Older guided drafts remain untimed because their earlier phase durations are unknown; rest, record context and previews are app-only.

When the next step uses a different exercise, **Get ready** shows its name and counts down five seconds. This starts after the rest choice or after you continue from an active rest. **Start now** ends preparation immediately. The upcoming set’s active time starts when preparation ends. The first exercise, successive sets or intervals of the same exercise, and the final review open directly. The countdown retains its deadline when you reload or return to the page.

Workout forecasts use the exercise catalog’s estimated active time per set. The five choices run from 1:00 to 3:00 in 30-second increments. The default is 1:00 for stretching and 2:00 for warm-up and strength. Cardio uses the entered interval duration. A timed hold uses its catalog estimate in the forecast and its entered duration on the countdown. The plan preview and guided session include applicable preparation, rest and sauna time. Completing a set removes it from the remaining forecast. Drafts retain the estimates captured at launch, including drafts from earlier releases. Saved workout metrics use recorded durations. Timing details show the current and upcoming targets or estimates alongside measured exercise time. The current action shows a warning at 80% of its reference time and an overtime cue above 100%. Rest and pauses freeze active elapsed time. The exercise total includes completed and pending sets and excludes skipped or omitted work.

### Weekly workout plans

- Workouts → Plan uses `WorkoutPlan.vue`, its model/service, and `/api/workout-plans`; each non-rest day contains independent sessions edited through the shared `WorkoutEditor.vue`.
- Planned days can copy exercises and targets from the latest 14 completed sessions through today, retaining the day note; edits remain local until the plan is saved.
- Plans snapshot seven weekdays, named session targets, and session notes. Each exercise occurrence stores nullable nonnegative whole `restSeconds`; zero explicitly skips rest, while null uses the guided defaults. The same exercise can carry different rest settings in separate sessions. The existing JSON persistence needs no schema migration. Legacy days map to one unnamed session. New commitments archive predecessors; current edits require an update token, and archives are read-only. Selecting a planned session for recording stores its name and targets as an independent workout snapshot.
- Archive a plan directly in Workouts → Plan. Previous plans restores a complete archived week as a new commitment with its own start and review dates. Restore checks catalog availability and the current plan token before archiving any replacement.
- Goal and plan links a saved coaching goal and its dates to the active workout plan. Confirm the strength milestone there. Dashboard → Progress opens `/plan/progress`; archived plans link to the same page by ID. The progress service uses Madrid dates and historical planning weeks and freezes the result on archive.
- Coach WORKOUT_PLAN reads current intention only; dedicated edit context and confirmed replacement Actions preserve recorded-training and reflection contracts.

### Saved stretching sets

- Workouts → Stretching manages private named sets through `StretchingSetList.vue`, `StretchingSetService.js`, and authenticated `/api/stretching-sets` CRUD.
- `WorkoutForm.vue` copies ordered holds (five-second duration steps or positive whole breath counts) into the local draft, skips existing exercises, and saves through the unchanged workout API; template changes never update workouts.
- Stretching workout lines, saved-set entries and plan targets store `stretchingUnit` independently of the catalog; legacy entries default to SECONDS, and BREATHS holds never contribute time.
- `StretchingSetService` owns validation and persistence; referenced catalog exercises cannot be deleted or change type/mode.

### Exercise pictures

- Exercise catalogs, workout entry, and diary resolve current pictures from the exercise catalog by ID; `ExercisePicture.vue` provides the shared viewer.
- `ExerciseImageService` and `ExerciseImageStorage` serve bundled illustrations and normalized uploads through authenticated `/api/workout-exercises/{id}/image` operations; see [picture storage and contracts](exercises/pictures.md).

### Routine completion settings

Existing assigned routines retain their `automaticTrigger` as a fixed rule; `automaticCompletionEnabled` controls the editor checkbox independently. Custom routines remain manual, and CRUD cannot assign or change rules. Pausing retains check-ins, automatic evidence and streak totals; resuming reconciles eligible sources from the original start date. Migration preserves existing enabled assignments and account history. DAILY remains the default and cadence is immutable after creation. WEEKLY routines follow the user’s dated planning week in Europe/Madrid; Home reuses the daily table in Daily/Weekly tabs, and reminders use unique weekday/time pairs. V119/V120 convert measurement reminders and backfill actual dated weight/BP evidence per owner. Weekly manual evidence survives source deletion; pausing preserves history. Weekly statistics use completed planning periods in the rolling 31-day window and monthly buckets, while daily aggregates and record milestones remain daily-only. Coach typed `ROUTINE` lookup/confirmed completion uses existing Actions; BEHAVIOR/reflections and new schema-8 reports expose separate `weeklyRoutines`, leaving old immutable snapshots unchanged. See `docs/weekly-routines/plan.md` and `docs/coach/coach-gpt.md`.

- A one-time migration assigns and enables the exact existing names SLEEP 7 HOURS, Kiwi, Wake up early, Night stretching and Sitting-Rising only when their trigger is `NONE`; case variants, other names and preassigned rules remain unchanged. IDs, timestamps, history and streaks are preserved; later custom creation remains manual.
- SLEEP 7 HOURS uses at least seven elapsed hours between complete bedtime endpoints; Wake up early uses the bedtime-end instant strictly before 07:00 in Europe/Madrid. Both use `sleepDate`; total asleep duration is independent. Sleep create/update/delete reconciles their evidence.
- An exact, case-insensitive Kiwi name on a saved meal item qualifies for both the Kiwi and Fruit routines after trimming whitespace. Other foods qualify for Fruit through their saved fruit flag. Sitting-Rising credits the workout date when the saved workout includes a performed set of Floor sit-to-stand without hands or Sitting-Rising. The seeded floor exercise keeps its identity after a rename. Exact names also match after trimming, without regard to case. Planned targets and skipped sets provide no credit.
- Night stretching requires a recorded workout start strictly after 19:00 and a stretching line. The start is the recorded Europe/Madrid session clock; exercise-specific times are unavailable. Missing optional clocks do not qualify. Meals use `mealDate`; workouts use `workoutDate`.
- Long outside walk uses more than 2,400 recorded, non-skipped Outdoor walking seconds within one saved workout; indoor/generic walking and separate sessions never combine. Stable catalog identity survives renaming. Save, edit, date changes and delete reconcile eligible evidence from the original start date while preserving manual completions and Saturday–Friday weeks. V122 adds illustrated Indoor walking and Outdoor walking; V123 classifies only the designated owner’s existing Walking records and active-plan entries by weekday (Monday–Friday indoor, Saturday–Sunday outdoor), preserving archived plans and recorded target snapshots. Future choices stay explicit.
- Assigned-rule explanations and the history-preservation message describe the checkbox's native focus control; keep rule selection unavailable.

### Personal-record notifications

1. Record-capable mutations store one persistent in-app notification per achievement with an opaque event key.
2. The notification bell dismisses a personal-record notification when opened and routes to `/records?tab=history&eventKey=...`.
3. Routine check-ins derive exact best-streak records directly and emit history only at 21, 60, 90, 180, 365, and later annual milestones.

### Coach authentication alerts

- The Coach authentication filter logs all rejections; a verified `ChatGPT-User` product match gates Telegram alerts only.
- A private background worker aggregates failures across operations for 15 minutes, independently of reminder scheduling; production reuses deployment Telegram credentials. Configuration and verification are documented in `docs/coach/plan.md`.

## Validation matrix

| Change type | Required starting checks |
| --- | --- |
| Coach Sites plugin | `scripts/check.sh frontend test:coach-plugin` after installing its locked dependencies, then verify the installed plugin in Chat ([publishing and acceptance](../plugin/README.md)) |
| Coach schema/instructions | `scripts/check.sh frontend check:coach`; validator changes also require `scripts/check.sh frontend test:coach`; live GPT acceptance remains separate |
| Documentation only | `git diff --check`; verify paths, commands, and Markdown links |
| Frontend source | `scripts/check.sh frontend lint`; add `scripts/check.sh frontend build` for build/configuration risk |
| Backend source | `scripts/check.sh backend test` (use `--tests` for focused development checks) |
| Flyway or persistence | Backend tests plus relevant migration or MariaDB validation |
| Browser workflow | `scripts/check.sh frontend test:e2e` or focused `scripts/check.sh frontend playwright test --grep "..."` after a current test build |
| Full-stack/container behavior | `docker compose up --build` only when needed |
| Production release | Explicitly invoke `$release-plan`; it enforces a clean commit, runs selected focused checks, builds release artifacts, and records checksums before deployment; high-risk or explicitly broad work also runs the complete gate |

Feature plans and TODO validation requirements take precedence. Older feature documents show raw Yarn/Gradle commands; execute their equivalent through `scripts/check.sh`. Release-script changes also require `scripts/check.sh scripts`.

## Targeted discovery

```bash
rg -n "path:|name:" src/router.js
rg -n "from ['\"]@?/?.*services|Service" src/components src/services
rg -n "@(Get|Post|Put|Delete)Mapping|class .*Controller" backend/src/main/java/com/jllado/weightcontrol/api
rg -n "record .*Request|record .*Response" backend/src/main/java/com/jllado/weightcontrol/api/dto
rg --files backend/src/main/resources/db/migration | sort -V
rg -n "test\(|describe\(" tests/e2e
rg --files backend/src/test | rg "Mood|Routine|Notification"
```

### Recalculate a day’s automatic meal ratings

The date-scoped maintenance command previews and upgrades eligible automatic scores for one owner. It uses the saved targets and all meals on the selected date. See [meal rating rules and command](coach/meal-rating-rules.md#saved-scores).

### Historical weekly-summary backfill

After deploying the current backend and migrations, run the deployed Compose backend with `java -jar /app/app.jar --spring.main.web-application-type=none --spring.flyway.enabled=false --app.weekly-summary.backfill.mode=dry-run --app.coach-auth-alerts.enabled=false`; replace `dry-run` with `apply` only after checking the configured owner, eligible periods and counts. Administrative mode disables all scheduling, authentication-alert delivery and personal-record startup rebuilds, calculates comparison data without persisting daily snapshots, and closes the application context. Each missing immutable weekly summary commits independently; existing summaries, health records, reflections and historical emails remain unchanged.


### Personal in-shape duration

Home → Body → Last Weight shows In shape after the existing Fat Streak. Settings → In-shape body-fat limit (%) is an account-owned personal tracking preference, default 17%, with two-decimal precision and a 0–100 range. The authenticated profile response includes `inShapeBodyFatLimit`; older profile writes that omit it retain the saved preference. Flyway V108 initializes existing and new accounts without modifying measurements or snapshots.

`MeasuresSummaryService.get_in_shape_duration` considers recorded weights only through the selected dashboard day. At or below the limit qualifies; the interval begins at the earliest qualifying reading after the most recent excess, with elapsed calendar days starting at zero. Gaps remain unmeasured, and the displayed start/latest dates identify the evidence. An above-limit latest reading reports zero; no eligible history remains unknown. Changing the preference recomputes the display without altering Fat Streak or body-fat status bands. Coach uses its separate explicit profile mapping; this preference is app-only and requires no GPT publication.

### Targeted weekly session-count correction

Weekly reports compare average weight with the preceding week's average. When that week has no weigh-in, the report uses the most recent measured weight strictly before the start of the report week in Europe/Madrid. The saved comparison includes the date and weight, so reopening the report or rendering its email uses the same evidence. Older reports with insufficient evidence say so. The follow-up weight has its own measurement window.

Weekly snapshot schema v7 counts each workout once per performed category; mixed sessions can contribute to strength, cardio and stretching independently. The normal archive remains immutable. The administrative backfill runner also accepts `--app.weekly-summary.backfill.action=repair-session-counts` with required `--app.weekly-summary.backfill.friday-date=YYYY-MM-DD`; it targets the configured `app.weekly-summary.owner-email` and requires a saved schema v6 snapshot. Supply the intended owner explicitly when invoking the repair.

Use the existing non-web backfill command with `--app.weekly-summary.backfill.mode=dry-run` first, verify the owner/date and all three before/after count groups, then use `apply`. Existing startup exclusions disable scheduling, authentication alerts and record rebuilds. A transaction locks the owner and selected summary, recalculates counts from recorded workouts in its saved period windows and changes only the nine category counts and schema version. It preserves unknown JSON fields, timestamps, email state and reflections; schema v7 reruns are no-ops even if workouts subsequently change. Invalid owners, dates or unsupported versions fail without changes. No email is sent and no general summary-update endpoint is added.

The authorized correction for task 495 is the summary ending **2026-10-23**, including its previous-week and matched-year comparison counts; older summaries are excluded.

### Back pain chart

Home → Charts → Back pain uses the shared Monthly/Year/All range with daily points through today in Europe/Madrid, independently of the dashboard date. `BackPainChart.vue` filters the existing Home-owned check-ins by exact back area and period; `model/BackPainChart.js` averages severity ranks 0–4 equally per matching check-in. Explicit No pain contributes zero for every area; missing observations stay gaps. Legacy missing sides/periods participate only in their respective All filters. Monthly/Year compare matching calendar dates one year earlier, leaving unmatched leap dates empty; All uses the earliest recorded check-in and has no comparison series. No API, Coach, reflection or stored-record contract changes are needed.

Home → Back adds a 30-day overall trend and exact-area trends below its existing summary; only areas with recorded pain in the selected 30 days appear. `BackPainDaily.js` shares daily aggregation with the chart, and `BackPainTrends.js` weights each recorded daily mean by its age within its own 30-day window, then compares the two adjacent windows. Missing observations remain unknown, explicit No pain contributes zero, and legacy unspecified sides affect only the overall trend. `BackPainTrendSummary.vue` displays neutral 0–4 averages with signed deltas and accessible date windows/day counts; lower pain is an improvement. Home owns loading, Retry, selected-date changes and mutation refresh. Focused verification is in `tests/e2e/back-pain-trends.spec.js` and the existing back chart/check-in suites; Coach context, Actions, instructions, privacy and reflection contracts are unchanged.

### Sleep clock offsets

Sleep timestamps retain their actual instants and independently saved start/end UTC offsets. `Sleep` resolves legacy rows without offsets using Europe/Madrid at each instant; `SleepResponse` exposes the resolved offsets and local formatted values. `SleepClock.js` shares clock formatting, chart/trend minutes and editor conversions, while duration calculations continue to use elapsed instants. The existing timestamp write contract carries offsets, including different offsets across daylight-saving changes; editing retains them. `LocalDateTimeInput.vue` keeps the standard date/24-hour pickers on independent reference dates, including typed-time parsing, so browser DST gaps cannot shift a travel clock. Coach RECOVERY receives the same offset-aware timestamps through its existing contract; Actions, instructions, privacy, saved reflections and explicitly Madrid-based routine rules remain unchanged. Known travel entries can be repaired through the owned sleep update endpoint by sending the same instants with their original offsets, preserving dates and all measured values.
