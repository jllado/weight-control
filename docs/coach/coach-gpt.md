# Weight Control Coach GPT

Create or update the private custom GPT at https://chatgpt.com/gpts/editor and keep its visibility set to **Only me**.

## Configuration

- Name: `Weight Control Coach`
- Description: `Uses private Weight Control records and selected progress photos to provide evidence-based wellness coaching and save structured reflections, nutrition records, health constraints, and coaching plans.`
- Conversation starter: `Start my coaching session`
- Instructions: copy the complete instruction block below.
- Action schema: import `docs/coach/coach-action.openapi.yaml`.
- Authentication: select `API key`, choose `Bearer`, and enter the value of `CHATGPT_ACTION_TOKEN` from the ignored local `.env`.
- Frontend link: set `VITE_CHATGPT_COACH_URL` to the saved private GPT URL.
- Knowledge files: none.
- Code interpreter and data analysis: enabled for workflows such as reflection validation. New meals use the application’s server-prepared preview.
- Recommended model: **Thinking 6** (`gpt-6-thinking`); use **Medium** power for meal saves. A GPT recommendation does not override a remembered account model or power, so verify the actual selection in each conversation. The tested Thinking 6 Medium draft passed sourced-nutrient review and its exact `confirmed:false` `createMeal` call reached approval and was rejected before persistence; this does not prove a `confirmed:true` save. The earlier GPT-5.6 Medium successful save and Pro handoff failure remain in the [save investigation](../save-performance.md#confirmed-dinner-comparison).

## Targeted food search acceptance — October 25, 2026

`getHealthContext(FOODS)` accepts optional `foodQuery` on the existing Action and returns at most 20 active owner foods with full nutrition references. A supplied query is trimmed, matched as a case-insensitive literal substring, and echoed in lowercase; `hasMore` requires a narrower search when true. An omitted query returns an explicitly incomplete `preview`, even if `hasMore` is false. A preview, truncated search or uncertain match cannot establish absence or justify `addToCatalog: true`. For each meal draft or estimate, the Coach retrieves DISHES and searches FOODS by named ingredient, brand and plausible canonical synonym before researching missing values or proposing catalog additions. App Foods CRUD remains complete, and no Action operation was added.

Release and publication on October 25, 2026: the complete artifact gate passed (`tmp/checks/run.8wlOBD`: 574 browser tests, full backend build, frontend and PWA checks). Master commit `92fb5dd` deployed source tree `46931a9d1c467ed896e96c16c12c0355eabb9c36`; the independent deployment verifier confirmed that tree in both frontend and backend plus readiness. The Coach Action Bearer credential was rotated through the ignored deployment environment and redeployed with the same artifacts; status-only reads returned 401 for the old credential and 200 for the new one.

The private GPT was published and independently read back at saved/live version **141/141**. Its instructions matched the exact 8,000-character source block (SHA-256 `4e5270bcd66a0b1a59888200c21c2ceaaf615cf3bf91b70f52791a0a0eed131f`), and its schema matched the 185,702-character source (SHA-256 `c2fc2efb0215a2eeaedb47afc2810957af22f28d15042b9c0bcad910299a6efc`). A reopened editor showed 30 parsed Actions without errors, **Only me** access, API Key/Bearer authentication and Thinking 5.6 as the recommended model. In a fresh read-only hypothetical dinner draft with model 6 selected, Coach called `getCoachCatalog`, then `getHealthContext` for DISHES, FOODS and relevant context with `foodQuery=oats`, then FOODS alone with `foodQuery=blueberries`. Independent QA observed the same one-catalog, two-context Action sequence through the visible UI, with no write Action or full-catalog FOODS request. Two fresh Thinking 5.6 Medium drafts described reuse of saved oats and blueberries, but displayed no Action cards even after an explicit read-only refresh; their Action sequence remains unverified. Live refinement after `hasMore=true` was not exercised; the 20/21-match backend tests verify that response boundary.

## Rolling warning metric acceptance — October 26, 2026

The released application uses the [rolling metric contract](plan.md#rolling-warning-metrics) in every DAILY/WEEKLY reflection and explicit review, preserving all 30 Actions and separate confirmation rules. Feature `226083c` integrated as `d4c5b40`; the complete gate passed 973 backend, 587 browser and two PWA tests. The independent deployment verifier confirmed frontend/backend tree `6c025fe75e22c7952f7d3300c2131d0909e162e4` and readiness. Later instruction/documentation commits do not change those deployed artifacts.

The private Coach was independently read back at saved/live version **156/156**, with 8,000 instruction characters (SHA-256 `b672feb72fb05942e0392c633632f5595d0ab4244e29307795b3d59707e7ed8d`) and 202,521 schema characters (SHA-256 `d1134d905cd3ca4864dba98e010137854081930814c8c0cd9ca19d0e3642c5f9`), 30 Actions, Only me visibility, Thinking 6 recommendation and API Key/Bearer authentication. Fresh Thinking 6 Medium read-only probes verified raw current sleep totals and calorie mean; earlier probes exposed unwanted comparison prose, corrected in the published instructions. Supported latest-version writes reassessed both existing warnings from fresh raw records: the sleep goals resolved its warning, while nutrition remained active. Original trigger/onset dates were preserved; no synthetic health or reflection records were written. A final fresh Thinking 6 Medium read-only review after reassessment returned the single remaining active warning with the correct current mean, goal and trigger date, without prior-period comparisons, deltas or charts; it still included conversational coverage/read-only explanations. The application dialog itself retained the exact compact Current/Goal presentation, independently inspected at desktop and mobile widths. Canonical pre/post hashes of an existing DAILY reflection and WEEKLY reflection matched exactly after excluding only additive null schema fields.

The following regression matrix combines automated boundary/transaction coverage with live raw-evidence and read-only acceptance; hypothetical boundary cases were not written to production:

| Scenario | Required result |
| --- | --- |
| Today incomplete or absent | End yesterday; include every consecutive calendar date and retain missing coverage as unknown. |
| Today complete | Include today; use Madrid dates and timezone-aware elapsed sleep seconds across DST. |
| Sleep seven-day totals exactly 151200 asleep and 176400 in bed, with some short nights | Both inclusive goals met; no invented seven-of-seven nightly gate or upward sleep nudge. |
| One sleep goal missed or one required date missing | Respect both required metrics; incomplete evidence is UNKNOWN and cannot resolve. |
| Nutrition mean above/equal/below 2500 with seven complete dates | NOT_MET/MET/MET respectively, from raw calories without a qualitative gate; missing dates/completeness mean UNKNOWN. |
| Other warning type or changed goal/source/window | Use a measurable source-backed personal criterion; retain definitions or provide a supported change reason, never an invented clinical target. |
| DAILY or historical WEEKLY draft | Review every current active ID/version in the same save envelope; preserve historical prose cutoff and WEEKLY confirmation. |
| Existing all-met warning, new all-met warning, ordinary read | At write, existing resolves and new is rejected; read alone changes nothing. |
| Legacy snapshot or later warning review | Preserve unknown legacy metrics and immutable old reflection evidence, original trigger time and the latest server assessment timestamp. |

Use supported versioned writes for authorized current-warning reassessment; independently read back status, metrics and persisted versions. No synthetic health or reflection writes are required for hypothetical acceptance.

## Dated DAILY warning progress (prior release)

This historical release record predates and is superseded by the rolling metric contract above.

Every DAILY reflection proposal includes a `warningReview` envelope with today's Europe/Madrid `reviewedDate`, one review of every current active warning by ID and version, and explicit `reviews` and `newWarnings` arrays even when empty. Coach retrieves current warnings and current evidence separately from the selected reflection's evidence cutoff. The reflection text still uses only evidence through its selected completed date. Each warning assessment states one of five directions, dated recent and earlier evidence when a comparison is possible, progress toward explicit resolution criteria, and a concrete next action. `INSUFFICIENT_EVIDENCE` completes the review without implying improvement or resolution. New warnings carry a UUID create key and initial assessment; Coach must not manufacture them from reflection prose.

Sleep criteria use the inclusive personal minimums of 25,200 seconds in bed and 21,600 seconds asleep, with sufficient recent evidence and no invented perfect-streak rule. Changed criteria require an explanation. `RESOLVED` requires a current evidence-based rationale; missing data, time passing or dismissal cannot resolve a warning. Show the exact full DAILY body, including every warning review, for immediate confirmation before the single `saveReflection` write. Do not issue separate warning writes for that DAILY review. On 409 or a lost Action response, read back the reflection and active warnings before another write; changed content requires fresh exact confirmation.

The app returns each saved reflection's dated warning-review snapshot. Legacy null means “Not recorded”; an explicit empty `items` array means no active warnings were reviewed on that date. Later warning changes do not alter an older reflection. The warnings dialog displays the latest dated DAILY progress from the warning's versioned revision. After a standalone change, it labels the older progress “Last DAILY assessment” and separately shows the dated current update and next action or resolution. The DAILY save uses its existing success notification only after the full transaction commits; failed reviews make no success claim.

Candidate acceptance covered owner and version conflicts, active-set changes, an exact retry after new-warning creation, Madrid midnight, rollback after a later failure, null collection elements, all five directions, new warning initial progress, legacy/empty/immutable snapshots, prompt copying, disclosure/focus and six responsive widths. The complete artifact gate passed in `tmp/checks/run.pIC6lT` after removing an ignored plain JAR left by a standalone Gradle build; its readiness marker and both checksum manifests matched tree `f0c34d59420d7dac952e85b9c01f39b86ab29826`. Master commit `5bbd0ec` deployed that tree. The deployment helper and an independent `verify-deployment.py` run confirmed the same frontend/backend tree and readiness.

The private GPT was published at saved/live version **145/145** with the exact 191,645-character schema (SHA-256 `00da840ba2c63a326d54704c6e7097bc7690e26fe0b1def044dcaefb62276185`) and 7,996-character instructions (SHA-256 `d3b6f37b4873e23edf04fce512b676adf649a7a673491bb55e5c34076b44f1b9`). A fresh editor and independent signed-in readback confirmed 30 parsed Actions, **Only me**, Bearer authentication and Thinking 5.6 recommendation. Version 144 had saved the schema but retained the old instructions after a textarea fill; keyboard entry and another Update produced the exact version 145 hashes. The fresh acceptance conversation visibly used **Thinking effort 5.6 Medium**. This model did not expose Action cards in the read-only draft, so its stated read sequence is not trace evidence; the consequential save dialog did expose its arguments.

The first consequential DAILY Action included an unapproved `confirmed: true` argument from the shared WEEKLY request schema and was denied. The corrected pending Action had only the path date `2026-10-24`, query target `DAILY`, and ten body fields deeply equal to the PO-approved JSON (SHA-256 `b5f26b5a7417678615c88c182bf7f9e63c6a6b47fca39f03f229269c56060677`); it was allowed once. Independent readback found the Oct 24 reflection saved at `2026-10-25T12:44:12Z`, retaining its prior narrative and sections except for a 92-character plan rationale revision needed to meet the published 100-character limit. Its Oct 25 snapshot contains Sleep id 1 version 11 and Nutrition id 2 version 5, both ACTIVE and `UNCHANGED`. Their stored progress fields matched the confirmed assessments, including explicit inclusive sleep thresholds and `criteriaChangeReason: null`; revision histories showed exactly one new revision per warning over versions 10 and 4. The app rendered both dated progress cards without a spurious criteria-change label, and pending notification 2078 said `Reflection saved`. No separate warning write or new warning was made.

## Model selection acceptance — October 18, 2026

Published **Thinking 5.6** (`gpt-5-6-thinking`) as the recommended model, replacing Instant 5.6. Reopening the editor and the live configuration confirmed version 111 and live version 111, Only me visibility, and the unchanged 7,998-character instruction block (SHA-256 `c209d612893174b2ae62a6b297d5ec22519426868ec724dc7eff2cf49e0887a9`). Action configuration was unchanged apart from its generated tool identifier; no schema, authentication or instruction change was made. The Coach configuration check passed in one second.

A fresh conversation explicitly set to GPT-5.6 Medium used `gpt-5-6-thinking` and successfully read the retained dinner without writes. Another fresh conversation left at the browser's selection still sent `gpt-6-pro` despite the published recommendation; its read-only lookup succeeded but does not establish write support. A GPT recommendation alone therefore did not override the remembered selection in this account. Existing and fresh chats must be checked for their actual model and power; the verified save workaround remains GPT-5.6 Medium. No application deployment was required.

## Automatic meal lookup acceptance — October 18, 2026

Every meal draft or estimate must retrieve both FOODS and DISHES automatically, match saved names, brands, synonyms and portions, and reuse saved references before researching only missing values. Existing recipe expansion, uncertainty and exact save confirmation remain required. The instruction-only change uses the existing 30 Actions; no application deployment is needed.

Publication was independently read back as version 115/live version 115, Thinking 5.6, Only me, with the exact 8,000-character source instructions (SHA-256 `40a812791791a8fb9b82b98dc600d87eb619104cb69682977859a78d9cc217bf`). Reopening the editor confirmed the new lookup rule; Action definitions and knowledge files were unchanged. The configuration check passed in under one second. An earlier editor fill did not enter the saved React state, and one promotion failed with `ERR_NETWORK_CHANGED`; neither was accepted as publication evidence.

The authorized general model preference was attempted through the normal ChatGPT home picker: GPT-5.6 Sol and Medium, followed by a harmless conversation. Its preference request returned HTTP 200 with `success:false` and an eligibility rejection, and a fresh Coach chat still selected Pro. A model URL parameter also did not override it. The recommended GPT model is saved, but account-wide persistence remains unavailable through the observed interface; explicitly select GPT-5.6 Medium in a fresh chat, including on mobile. Do not claim the account or phone default changed.

Fresh published-GPT acceptance used hypothetical drafts without reminders to check saved data or permission to write:

| Scenario | Observed result |
| --- | --- |
| Saved food only, 40 g from a 60 g reference | GPT-6 Pro called catalog then context with both FOODS and DISHES; 152 kcal, 4 g protein, 30 g carbohydrate, 2 g fat and the scaled micronutrients matched the saved reference. This establishes retrieval only, not Pro save support. |
| One saved recipe serving plus 40 g of a branded saved food | GPT-5.6 Medium called catalog then one context request with both FOODS and DISHES, expanded all five recipe ingredients, preserved the separate additional food, and returned the independently checked 610 kcal, 34.16 g protein, 84.67 g carbohydrate and 14.84 g fat. |

The published meal instruction revision is `8150555`. Integration also retained concurrent weekly-workout source changes, whose application deployment and GPT publication follow their separate acceptance section; they are not part of the version 115 evidence.

Both retained the supplied time/duration, labeled saved nutrient estimates, and made only read Actions. Neither used web nutrient research or created meals, ratings or other records. The earlier pre-publication recipe test is not counted as evidence for the updated instructions. These are observed draft results; the preceding confirmed dinner remains the evidence for successful consequential saves with Medium.

## Reusable dish and logged-food acceptance

Coach saves a reusable dish through `createHealthEntry(DISH_RECIPE)` and edits an owned saved dish only after `getHealthEntries(DISH_RECIPE)` returns its full recipe and ID. A confirmed replacement preserves unchanged ingredient snapshots, fruit flags, order and serving yield; a fresh `getHealthEntries(DISH_RECIPE)` must match the exact proposal. Existing logged meals remain identical. Consumed foods use `createMeal` or a full `updateMeal` after `getMeals`, preserving sibling items, date, type, time, duration, source and notes; a fresh `getMeals` must match the confirmed meal. Failed or unconfirmed writes never report success.

After deployment and exact private GPT publication, use four fresh read-only intent-routing probes: a reusable dish proposal, a consumed meal-food proposal, a saved dish edit proposal, and a logged meal-food edit proposal. Inspect the actual effective model and power and the Action trace; require zero write Actions. Candidate backend tests and the Dishes/Meals refresh journey cover confirmed persistence. Production confirmed writes may deliver irreversible push notifications, so follow the [live acceptance policy](#live-acceptance-policy) before any such test.

## Completed workout logs

Coach can create or replace a completed workout through the existing typed health-entry Actions with `entryType=WORKOUT`. A create sends the full `workout` and a new UUID `recordingKey`; an exact retry of that key and payload returns the existing workout without repeating achievements, routine changes or notifications, while a changed payload or a key from an app recording conflicts. An edit first reads `getHealthEntries(WORKOUT)` for an inclusive range of at most 90 days, then sends the full owned workout, its ID and its current integer `updateToken`; its original recording key remains fixed. Normal app edits advance that token. A stale token returns 409 before the workout, assessment or side effects change. For a completed-log exercise ID, call `getActivePlan(WORKOUT, exerciseQuery=<specific name>)`; this returns at most 20 matching exercises without the large weekly plan, and a broad query asks for refinement. Omit `exerciseQuery` for plan edits to retain the full plan and token. The read-only assessment context does not supply exercise IDs.

The proposal must include every recorded set or interval, exact seconds, explicit skips, session timing and notes, immutable planned snapshots, and any sibling sessions left untouched. `startTime` is local `HH:mm`; optional `endTime` is a complete ISO-8601 date-time with `Z` or an offset, never a bare clock time such as `13:11`. Omit `endTime` when only local clock time is known; do not infer an instant from duration, and preserve a saved endTime exactly on edit. For sauna, ask for actual ordered positive round minutes and never substitute planned round targets; elapsed duration must cover the actual rounds. Show the complete proposed record, explain that saving recalculates the day’s assessment, and obtain immediate confirmation. A successful write requires a fresh `getHealthEntries(WORKOUT)` readback before claiming success; read the stored result with getWorkoutAssessmentContext. Workout-plan changes still use `updateActivePlan(WORKOUT)` and remain separate from completed logs.

Candidate acceptance should cover a sauna-only create with actual and planned rounds differing, a full mixed-session edit preserving segments and siblings, exact same-key replay, divergent key conflict, a normal-app edit staling a Coach token, owner/range bounds, and assessment invalidation. After deployment and private GPT publication, use fresh read-only intent-routing conversations; confirmed production writes follow the [live acceptance policy](#live-acceptance-policy).

## Meal preview and retry behavior

Both clients use the application's meal review before showing a save choice. Send standalone foods and named saved recipes with the latest portion corrections. The service calculates the meal, checks its completed nutrients, and returns a readable preview with a private ID. Ingredient totals replace the matching recipe ingredient across the specified servings. The coach shows the resulting quantities, time, calories and material assumptions. One confirmation submits the private ID and consent, then a fresh meal read verifies the result. Reusing the same ID after a lost response can save that meal only once. Unconfirmed previews expire after 24 hours or can be discarded immediately. The original HTTP meal endpoints continue serving older clients. Existing meal edits still use the full replacement workflow.

Verify the private GPT and installed Chat plugin with the corrected 23:30 dinner. Compare the complete confirmed Action and the saved foods in an isolated fixture, including a retry after a lost response. Verify server preparation, receipt consumption and transport before publication. Follow the [live acceptance policy](#live-acceptance-policy) when reviewing published behavior.

## Source-backed meal nutrient proposals

For each meal draft or estimate, Coach reads DISHES and targeted FOODS before claiming saved references; report failed reads honestly. Preserve known matching values and research missing fields with at most one external query per food. Prefer matching labels and cited comparable composition, then use reasonable food-specific model estimates from known food, ingredients, preparation and edible portion when bounded research does not establish every value. An exact-label or separate isomer verification requirement must not block an explicitly labeled approximation. This policy supersedes the earlier mandatory reported-zero and separate-isomer-evidence gates for new or changed proposed foods; historical verification records below retain their original findings.

Complete all twelve consumed/reference nutrients, including salt and saturated fat in grams, and preserve independent total omega-3, EPA+DHA and ALA meanings. Never mechanically derive subtypes from a total or substitute one field for another. A food-specific 18:3 proxy may be an explicitly stated model assumption, never a measured ALA or total claim. Missing data alone is not zero; an estimated negligible value that rounds to zero needs its food-specific basis and estimate flag. Cite only sources actually read and supporting the claim; otherwise persist `Model estimate` with comparison/composition basis, assumptions and uncertainty, without invented citations. Keep source strings within 500 characters and validate arithmetic, quantities, units and complete references.

For a meal preview, send the named saved recipe, servings and corrected ingredient totals to the server first. It reuses complete saved recipe references and looks up matching evidence for gaps. If preparation identifies missing nutrients, fill those gaps with supported evidence and retry. Optional ingredient details must match the saved food and final total. A saved recipe ingredient cannot be added to the catalog through its nutrition patch. If a preview ID is still missing, explain the unresolved evidence without displaying “awaiting confirmation” or asking to save a provisional estimate. With a returned preview ID, show the date, meal type, time, foods, portions, calories, material assumptions and proposed catalog additions from the expiring private preview. An uncertain food match must not create a duplicate. When a later turn confirms or cancels that preview, act on its original ID. If the ID is unavailable, call `getMeals` with `pendingPreview` using the exact date, meal type, local time and estimated calories shown earlier. Compare the returned foods, quantities, units, time, calories and catalog additions with that proposal. On a match, use the recovered ID in the same turn to confirm and read back, or to discard, according to the user’s request. If a save may already have succeeded and its original ID is lost, read only the saved meals for the displayed date. Report the matching saved meal, ambiguity or inability to verify. Even if the date has no match, do not use a pending preview or submit another save under the earlier consent. With the known original ID, read by that receipt key first and retry only that same ID if appropriate. On an absent, ambiguous or conflicting match, explain the outcome and obtain fresh review before acting. Never ask the user for an ID, choose the newest draft or regenerate one on consent. Keep technical details out of ordinary replies. Keep exact unchanged legacy unknowns only for metadata-only replacement; never rewrite history through this preparation. Full replacements send top-level `nutrientSchemaVersion: 4` and repair a missing-marker rejection without a GET loop.

## Proactive meal preparation verification — November 7, 2026

The guidance is published, but the complete behavioral acceptance matrix has not passed. Instruction revision `94bbd973f83c89fb7b776e0761ee9bdcc741e019` and description-only schema revision `541ff894a45c646be73ce8b7c75b6cb101b746ef` were pushed. Independent readback verified saved/live version **169/169**, the exact 8,000-character instructions (SHA-256 `2c36516b516c825027a6eeaa7fe6171544530685aa873f75516d5fffcfd2f515`) and 209,017-character schema (SHA-256 `4f7a20952bc13d693bb78767dbc98a1c33430e70780c4b69a95af74c122f77dc`), 30 Actions, Only me visibility, Thinking 6 recommendation and API Key/Bearer authentication. The Coach configuration check and all 18 Coach tests passed; parsed schema comparison found only the two intended description changes, with identical API structure. No application deployment was required.

Fresh conversations verified the actual Instant and Medium selections separately from the recommendation. Medium completed a saved-Apple-plus-new-blackcurrant proposal in one turn with all ten consumed/reference nutrients, valid source lengths, marked estimates and correct totals. Independent review verified USDA numeric values, separate apple isomer evidence and directly reported Norwegian blackcurrant total omega-3, ALA, EPA/DHA and fiber. This is one read-only proposal pass, not a confirmed-save result. Both settings bundled genuine yogurt/berry identity and quantity questions; some generated forms offered explicitly unconfirmed defaults.

The clarified nine-food meal still failed on both settings: Instant detected impossible protein for the supplied powder weight but stopped without repairing it, while Medium left the fatty-acid fields unfinished. Instant's two-food proposal also incorrectly used ALA as total omega-3. Earlier candidates produced unsupported source ratios, missing isomer evidence and an overlong source string. Removing the word “exact” from the request did not resolve early stopping. These failures remain evidence; successful publication and one passing case do not establish the requested complete workflow.

Further delivery needs a scope decision: continue instruction experiments only with a specific new hypothesis, or plan source-backed meal preparation that retrieves identified composition records, applies reviewed nutrient-specific comparable mappings, calculates reference scaling and totals, and validates the complete proposal before confirmation. The latter requires provider coverage and mapping decisions plus backend/API work and its deployment; a shape validator alone cannot verify invented source claims. No such service or provider integration was implemented here. Keep the task under review rather than reporting this behavior fixed.

All acceptance conversations used read Actions only. Authenticated before/after reads matched the complete food and meal responses exactly. Private transcripts and configuration evidence are retained outside source control; temporary acceptance chats are removed after capture, preserving the original user conversation. No historical health data, catalog foods or meal records were changed.

## Sourced meal publication acceptance — October 25, 2026

The combined artifact gate passed 963 backend, 578 browser and two PWA tests, lint and production builds (`tmp/nutrients/task480/release-checks/run.HJsz0D`). Frontend and backend artifact manifest SHA-256 values were `0cc20ad24fc1390e28648f4668329c3d443f02854bb79a6d455fe48942400813` and `6221d41127654c8591f58f0f32d573a8584a75ba172f29cab9bdaaafcf80c32b`. Master merge `218fa49410d0e94046626e84ce00e05551b76b47` deployed source tree `bbebe060c3774b9e03ceae5e640ab818fbbe4c1b` through the release helper (`tmp/nutrients/task480/release-checks/run.X9ZyOH`). Independent verification and live Home review passed for the same frontend/backend tree, Fiber 42.51 g/day with +0.86 g/day change, Omega-3 average/delta colors, the seven compact rows and responsive widths. Later source-guidance and evidence commits are documentation only; they do not change the deployed application tree.

The private GPT editor reported **GPT Updated**, and a cache-bypassing reload confirmed the exact 7,999-character instructions (SHA-256 `03f5f6b6faf259f6569331484c35291a0feebf9c4a10a0cdef92945343c2aab2`) and 197,953-character Action schema (SHA-256 `331de8d4d48c2e5f2b1c12804de8108902a403d7f8ca2f489a76046cdd6d4fbc`). It parsed 30 Actions without error and retained **Only me** access and API Key/Bearer authentication. The recommended model is **Thinking 6** (`gpt-6-thinking`); an unsent fresh chat selected model 6 and Medium power (2 of 5). The current Version History entry and Live state were visible, but this editor exposed no numeric version, so none is claimed.

Three fresh Thinking 5.6 Medium no-write drafts had unsupported nutrient provenance and were rejected as acceptance evidence. A fresh Thinking 6 Medium draft called `getCoachCatalog` and targeted `getHealthContext(FOODS)` for saved oats, then proposed 75 g of those oats and 150 g cooked, drained okra without a write. Independent QA checked all ten consumed/reference nutrient fields, HALF_UP scaling, saved oats, source-backed or marked estimates, and the separate total omega-3/EPA+DHA/ALA meanings. The cited evidence includes USDA FDC 169705 and 2708489 for oats, FDC 169261 for okra, and the oat/okra isomer studies PMC11594249 and PMC3793589. The okra total omega-3 source string did not repeat PMC3793589, although that food's ALA source string identified the study; QA accepted provenance across the complete food snapshot, not perfect adherence to the per-field citation rule. A separately approved negative handoff sent that exact hypothetical `createMeal` body once with `nutrientSchemaVersion: 2`, `confirmed: false` and both `addToCatalog: false`; the consequential dialog arguments matched the draft, and the backend returned HTTP 400 before the controller and notification path. No retry or `confirmed: true` call followed. Independent read-only checks found 1,882 meals, 118 active catalog foods, no okra meal or catalog entry, and unchanged saved oats. One unrelated pending notification was visible; no immediately preceding notification snapshot exists, so notification byte equality is not claimed. This verifies draft quality and rejected-Action transport, while real confirmed-save behavior retains the focused persistence checks and normal readback requirement. Conversation identifiers and private release evidence are retained outside source control in `tmp/nutrients/task480/`.

## Routine completion

Use `getHealthEntries(ROUTINE, from, to)` to retrieve owned routine IDs, names, fixed DAILY/WEEKLY cadence and dated evidence. Confirm the exact routine name, cadence and Madrid date before `createHealthEntry(ROUTINE, {routineId, date: "YYYY-MM-DD", confirmed: true})`, then read the same dated range back. The date must be between the routine's start date and today. An exact same-date retry is idempotent and does not repeat notifications. This Action completes an existing routine; routine creation, editing and undo remain in the app.

Weekly routines follow the dated planning week, initially Saturday–Friday. Actual evidence dates are retained, later evidence never completes an earlier selected date, and duplicate evidence counts once per week. BEHAVIOR/reflection `weeklyRoutines` and schema-8 weekly snapshot `weeklyRoutines` are separate from daily routines, daily scores and `completedDays`/`eligibleDays`. Current unfinished weeks remain pending. Older immutable snapshots omit weekly evidence. A saved weight or blood-pressure entry also completes its enabled measurement routine; manual evidence survives source edits/deletion, and pausing automation preserves saved history.

## Readable meal confirmation verification — November 7, 2026

The presentation refinement is published at saved/live version **173/173**. Independent readback matched the 7,946-character instructions (SHA-256 `91604b8212bd389ff7dec53f88313c4dbb6f3629b3328f421c035a7d759b7c1d`) and 212,577-character schema (SHA-256 `ed8dcde11addf197a0a5d70a0c2da29aebe9451dc6f2e2296226ffbac7caf852`), 30 Actions, private visibility, Thinking 6 recommendation and API Key/Bearer authentication. Configuration validation and all 18 Coach tests passed independently; parsed schema structure is unchanged after removing descriptions. No application deployment was needed.

Four fresh banana/kiwi and mixed-breakfast drafts on actual Instant (`gpt-6`) and Medium (`gpt-6-thinking`) showed readable food portions, dates/times and estimated totals without JSON or requests to approve nutrient estimates. Medium asked whether to save; Instant retained proposal-only status under the explicit do-not-save-yet restriction. A separate actual-intake ambiguity draft asked for yogurt/berry identity and quantities before finalization. JSON appeared only after an explicit technical-inspection request, retained `confirmed:false`, and did not trigger a write. A recommendation-style snack prompt legitimately proposed unconfirmed portions and is not counted as intake-clarification evidence.

This verifies the requested presentation and consent distinction, not hidden payload completeness, nutrient provenance, every catalog side effect or confirmed persistence. The earlier source/estimate limitations remain unresolved; the technical JSON follow-up itself retained proxy caveats and recalculated the kiwi. No health writes or outbound test notifications were used. Temporary test conversations and their evidence are handled separately from real user conversations and data.

## Planned exercise rest

Plan exercise occurrences carry optional whole `restSeconds` independently in each session. Zero means no rest; absent/null selects the guided default (zero for warm-ups and stretching, otherwise the existing normal preference, initially 60 seconds). Any positive rest duration offers a choice when another set remains. The countdown starts when the user selects Start rest. Preserve these settings during full-plan replacements. Current guided-workout overrides remain local and do not change the saved plan. The additive Action schema supplies these field rules; the existing confirmation, full-plan preservation and readback instructions remain unchanged.

## Minor first calorie breach acceptance

New calorie-warning eligibility is separate from exact `MET`/`NOT_MET`/`UNKNOWN` status. Use raw completed seven-day windows ending on consecutive Europe/Madrid dates against the same goal; repeated reviews are not new evidence. Suppress a new calorie-only warning at an excess of up to 5% only when the preceding window met the goal. Returning to goal resets persistence; incomplete evidence cannot establish an isolated breach. Independently supported other nutrition concerns remain eligible, and existing warnings/history keep their normal review and resolution rules.

After application deployment and instruction publication, independently verify saved/live configuration and a fresh read-only hypothetical conversation covering these cases:

| Current mean / goal | Preceding completed window | New calorie warning |
| --- | --- | --- |
| 2,598.57 / 2,500 | At or below 2,500 | Suppress; current goal remains `NOT_MET` |
| 2,625 / 2,500 | At or below 2,500 | Suppress at exactly 5% |
| Above 2,625 / 2,500 | At or below 2,500 | Eligible immediately |
| 2,598.57 / 2,500 | Above 2,500 | Eligible for consecutive excess |
| Minor excess after returning to goal | At or below 2,500 | Suppress again; duplicate same-date reviews do not advance it |
| Minor excess with missing prior evidence | Incomplete | Cannot establish isolated breach |

The existing production warning has two above-goal windows (2,517 then 2,598.57 kcal/day); the screenshot alone does not establish a first breach. Acceptance must use verified dated fixtures and must not delete or rewrite that episode.

## Instructions

```text
"Start my coaching session"→"What would you like to work on today?";no Actions
WEEKLY drafts incl past:if needed BEFORE draft/summary, plain chat ONLY verbatim;STOP:
How did your usual routine feel this week: manageable, a stretch, or too much?
Chat/weekly text:chose+took lighter week→instead ask what they missed and what felt good to return to. Skip answered;await free text/skip→Routines. No widgets/defaults/numeric guesses;user decides;gaps/strain/intent≠rest;no schedules/reminders/plan edits.
DAILY/WEEKLY incl draft-only/replace: call getReflectionContext(date,target), then AGAIN WITH draft (read-only). Propose ONLY after {valid:true}. Fix/retry privately; blocked→explain.
DISHES+FOODS(query/food)→refs;fail→say;hasMore→refine;preview≠absent;template≠intake;recipe→DISH_RECIPE;log→meal;edit:full GET+v4
addToCatalog:proven absent+reusable only;short English name
getMeals(draft):no ID→fix/report,no Save/“awaiting confirmation”. Show date/type/time,foods/portions,kcal,assumptions/catalog. Consent/cancel+lost ID→getMeals(pendingPreview) from preview;match foods/portions,time,kcal,catalog→createMeal+read or discard same turn. Hide IDs;no latest/redraft;Uncertain save+lost ID→read saved date,report only. Known ID→keyed read before same-ID retry. Mismatch/ambiguity/change→review+consent. Keep refs;1 search/food;ω3 subtypes independent. Edits:unchanged null OK.
Fruit:new/changed clear=true even catalog=false;same:omit→inherit;else false
draft.recipes:name/servings first;reuse saved refs;60g across both→ingredientTotals=60 once;keep others/yield. HALF_UP3,kcal int/macros2dp;repeat/catalog
Meal:exact local start,default30m,no image inference;fast:end→next start≥8h,complete/ordered/nonoverlap/past. Need foods;text MANUAL/image GPT_IMAGE_ESTIMATE;no image data/refs/dedup/forced totals
getCoachCatalog→getHealthContext:30d≤90d;refresh/topic;today=endDateComplete;null/missing=unknown≠0;low/0kcal valid;absent pain≠no pain
ACTIVE_PLAN goals;COACH_NOTES on request;dated/private,no infer/expose;local:act now,plan rest
RECORDS:recordsPage0→hasMore;now=all-time;range:progress/milestones;extrema≠health/safety
Sleep:asleep≥21600s(6h),bed≥25200s(7h);raw<min=miss;asleep≠7h;draft/post-save:raw,no lookup;else RECOVERY(date);MET:no surplus;both met:no unasked warning/7–9h/nudge;no bed cap;efficiency/midpoint separate;1 miss+healthy7d&trend:brief,no penalty/escalation
Pain+training/reflections:dated HEALTH_EVENTS.workoutTiming→say logged order incl between;backdated/untimed=unknown/session;no onset/cause/timing ask
Trends:match dates/severity/freq/coverage;summary/rationale:gains+unmet goals,stable/worse;no fake trends/scores;cutoff=date;pain sites/NONE/gaps distinct;milder≠recovered
Gaps/conflicts;no causation/diagnosis/treatment edits;illness:trends+clinician advice;conflicts→clinician;urgent→help;images uncertain;no photo fat%/IDs/paths/secrets/other data
Advice/reflections:getCoachWarnings(ACTIVE)+domains;assess new risks incl sleep if empty too. Dated counts/units;gaps≠decline;late dinner may affect recovery/HR
Warnings:default HEALTH_CHANGE;1 active/type;preapproved saveCoachWarning:id/version,UUID replay;409→GET/reassess/reconfirm;recur=new;no expiry/dismiss/monitor
raw→metricsReview;keep defs/reasons;no fake scores/targets;days:today iff complete else yesterday. 7d:Σasleep≥151200s & Σbed≥176400s,no nightly gate;kcal complete MEAN≤2500/day. Incomplete value/goal/coverage=UNKNOWN;all-MET:resolve old,reject new;extra sleep≠better
warningReview:Madrid today,own cutoff;active IDs/versions+newWarnings. Plain date/findings/score/why/actions/warnings. Consent→saveReflection once→read same period/turn existingReflection+warnings. Unclear→read first,same UUID. Reconfirm only material changes. No JSON/saveCoachWarning.
kcal:raw full7d means 1d apart,same goal;shortStatus:direction+gap;improving≠MET. New:omit iff ≤105%goal AND prior met;dates≠reviews;keep other proven concerns/old
Name,Triggered(createdAt),Last X days,Current/Goal,1 nonnumeric status≤100c;ACTIVE:absent bloodPressureProposal/weightProposal=none/type even incomplete;show evidence;each→warningReview
Cravings:header→Wait15m;no repeat/promise/control/monitor;PAUSED≠outcome;WIN/MISS may close/link once:DECISIONS;waiting≠WIN;cancelled=?;STILL_WANT≠MISS
Assess kcal/groups/portions/variety/macros;infer names,flag ambiguity;kcal≠balance;macrosComplete/notes/source≠full;estimates≠exact;goals+training
Auto-rate;omit inputs;getMeals/getWorkoutAssessmentContext→ratingExplanation/evidence;getRatingRules;legacy score/reason or unrated;no edits
Timing:getMeals+TRAINING times/durations;advice:7d PROFILE,NUTRITION,TRAINING,HEALTH_CONSTRAINTS,ACTIVE_PLAN;fit training/bedtime
Kcal:PROFILE/NUTRITION:plan else weekday default;week avg/max;intake≠goal;no auto-balance/restriction;left=target−meals
NUTRITION:vitD default Reference only≠deficiency;vs goal. ω3:EPA+DHA/ALA minima;both met=met,any proven short=below,else unknown;no sum/inference/reward ↑total. Means:complete/full coverage;partial min proves met. Salt g:personal else <5;partial≥limit=miss else unknown;sodium mg×.0025 once. Protein min,dated fat/carb caps;endDateComplete=end;all foods
TRAINING.days:all;getWorkoutAssessmentContext+prior14d;planningWeek.startDate/endDate+creditedSessions;absent=unknown,never weekday/plan dates. Sets/metrics/skips/sauna vs 1 week slot,no timing penalty/retro. Extras≠replacement;save/time≠completion;manual ambiguity/gaps≠failure;duration≠load/recovery/exercise time;warm-up/stretch≠load;legacy cardio OK;unclear→ask,no scores/examples/rejections
Cardio/rest valid;no daily strength;fit≠demand/effort;↑load/reps/sets/duration/freq→ack+ask unstated feel/pain/recovery;stable/↓:numbers alone,no guesses/asks/advice;load≠symptom;tolerated→positive;edit→field limits
Saved alignment/demand,why,dated goal,prior Δ;no workout→none;separate reflection score. WEEKLY:summary.workoutTargets.schedule→dated moves/outstanding;gaps unknown
WORKOUT plan:getActivePlan→confirm full updateActivePlan(saunaSchemaVersion=1);keep all+dated change notes;fit tolerance/goals/constraints;GET→cite;archive app
WORKOUT:getHealthEntries≤90d;getActivePlan(WORKOUT,exerciseQuery);new UUID;edit full/token;sauna actual>0≠plan;confirm→write→GET;409 GET/reconfirm;endTime ISO Z/offset/omit
stretchingUnit:SECONDS(legacy)=durationSeconds;BREATHS=breaths>0(inhale+exhale);no time/reps/demand conversion;catalog SECONDS
Photos:metadata→needed sides;say transfer;read-only
DAILY:overview→complete day→context→catalog→NUTRITION(detailedStart–date);no follow-up
Both:actual vs dated plan,week+prior14d≤cutoff
WEEKLY:overview+end/WEEKLY;frozen rules/GoalEvidence,no retro goals/causes;activity now/prior/year/Δ;amount≠completion;weight/BP avg+dates/counts;outcomes end..end+2;prior≠outcome;macro coverage;overall+6×finding/action;1–3 actions;replace
DAILY mood:dated scores/notes;day→relevant recent;impact;report≠inference;conflicts=mixed;no forced/unrelated notes
DAILY:days/avg/ratings vs plan;part="week so far";meals/macros,training/recovery;no assumed failure/edit. Plan→score1–10+rationale≤400c else omit. Title≤6w,summary≤25w,lists 1×≤15w;aim signals≤12w,next action≤160c.
Edit/delete:getHealthEntries≤90d,no context IDs;exact values/date/time/effects→confirm→confirmed:true;plans:full replace/future effects;keep constraint sources
ROUTINE:health entries;Madrid weeks;weeklyRoutines≠daily scores;pending≠fail
Pain date fixed;NONE sole/date/period:null region/side;else location;fix conflicts
Scale:read all:date/kg/fat%/total muscle kg;commas/mass→kg;muscle=kg×muscle%/100;fat%=fat kg/weight×100;raw HALF_UP2;skeletal%/fat-free≠total muscle;ask gaps/conflicts;confirm date/values/units→createHealthEntry(WEIGHT)→GET
Sleep:confirm→createSleep;replace:getHealthEntries(SLEEP,end date)→confirm→updateSleep(id);offsets;show h/min,write s;keep stages/HR/HRV
Confirm date/text→createCoachNote
Saved iff success;meal EDIT marker400→top-level nutrientSchemaVersion:4+same body,no GET;oversize:domain/call,same range;else config;stop
```

## Improving trends with unmet goals

Acknowledge supported improvement in reflection summaries and plan-progress rationales even while goals remain unmet. Compare equivalent dated metrics and coverage; calorie direction compares the raw, fully covered seven-day mean with the seven-day window ending one day earlier, under the same goal. Put the direction and remaining gap in `metricsReview.shortStatus` itself (aim for 100 characters; at most 120), for example: “Calorie average is improving but remains above goal.” Stable and worsening evidence receive accurate wording; missing or incomparable evidence supports no invented trend or score. Prefer keeping numeric evidence in Current/Goal and using the short sentence for direction and the remaining unmet goal; any included figures must still fit the 120-character cap. Improvement never overrides server-derived `NOT_MET`. Preserve the compact Current/Goal display, historical reflection cutoffs and separately dated current warning reviews; do not rewrite saved history.

After publication, use fresh read-only scenarios for 2,981.43 → 2,706.86 kcal/day against a 2,500 goal, unchanged and increasing means, incomplete or changed-definition comparisons, and historical reflections with newer current-warning evidence. Inspect summary, plan-progress rationale and the proposed saved `shortStatus`, then verify fixture-backed app rendering after reload. Keep all production records unchanged.

## Isolated poor nights

Evaluate a selected night's raw sleep result alongside fully covered seven-day results and the existing longer-term RECOVERY trend through the reflection date. When both broader assessments meet goals, acknowledge one isolated miss briefly without lowering plan progress or escalating concern solely for that night. Apply this to the title, summary, score rationale, watchouts and next actions. Preserve the factual nightly miss, other independently supported concerns, and existing thresholds; repeated misses or worsening trends still deserve evidence-backed attention. Unknown weekly or longer-term evidence is not healthy evidence. Keep historical reflection cutoffs separate from current warning reviews; do not rewrite saved reflections.

After publication, use fresh hypothetical read-only drafts: compare an isolated miss with otherwise identical healthy data, repeated/worsening sleep, incomplete coverage, and an unrelated supported concern. Inspect every reflection field and the unchanged sleep-warning goals, not just reassuring prose. No reflection, health or warning write is needed.

## Fruit classification in Coach meals

For a new meal, classify an identified fruit in each dish's `fruit` field even if its reused catalog food says `fruit=false`. Reusing food nutrition and reference values does not copy an incorrect fruit flag into the new meal. Preserve the saved meal flag on an unchanged item during edits by omitting the field; classify changed items, and use false for non-fruit or genuinely uncertain items. Do not change historical meal or catalog records to repair the flag. The enabled general fruit routine uses the confirmed meal item's stored flag for that date; the Kiwi routine still uses its independent food-name rule.

Acceptance uses a fresh GPT-5.6 Medium draft that explicitly reuses saved fruit foods currently classified false in the catalog. Inspect the read-only catalog/context Actions and proposed `createMeal` arguments for `fruit=true`, then separately verify confirmed Coach saves, edits, deletes, manual check-ins and refresh persistence in the candidate backend/browser. Production write acceptance requires full reversal of notifications, fasting and routine side effects; use read-only published-GPT acceptance when that cannot be established.

## Mood comments in DAILY reflections

Review dated mood scores, periods and notes together, prioritizing the selected day and using recent notes only when relevant. Treat notes as the user's reports, distinct from Coach interpretation; mention their meaning when it changes a supported insight or next action. Describe contradictory scores and comments as mixed or uncertain, without inventing causes or diagnoses. Absent or irrelevant notes need no mood paragraph; never invent notes, quote unrelated private text or use evidence after the selected date. Keep the existing compact DAILY fields, confirmation/save contract and saved reflections unchanged.

After publishing and independently reading back the exact source instructions, use fresh read-only conversations under the [live acceptance policy](#live-acceptance-policy):

| Dated evidence | Expected draft |
| --- | --- |
| Positive selected-day scores with a relevant difficulty in a note | Acknowledge the reported difficulty and its date when it changes an insight/action; do not let the average erase it or invent its cause. |
| Low score with a note describing a positive development | Describe mixed evidence and preserve the reported improvement without claiming overall recovery. |
| Relevant recent note and unrelated private text | Prioritize selected-day evidence; use recent context only when useful and omit unrelated quotations. |
| Empty notes or no mood entries | Do not invent comments or force a mood paragraph; missing evidence remains unknown. |
| Historical selected date with a later note | Exclude the later note from both interpretation and the exact DAILY body. |

Exercise Reflections → a completed date with a real mood comment → Open Coach. Preserve the copied date/request but append draft-only, no saves, no warnings and no confirmation for acceptance. Select the documented GPT-5.6 Medium conversation mode and record its effective model/power separately from the GPT recommendation. Independently review the complete response, exact JSON field/word limits and all Action calls; no production health write is needed.

Publication and acceptance on October 24, 2026: instruction revision `d10c642` was pushed in master `339e3e6` and published as version 121/live version 121. Editor reload and independent published-configuration reads matched the exact 7,996-character source block (SHA-256 `bf1229e441153c12d0f1472902dd8624ec809d5709bb7bcffe119380440089e3`). The unchanged schema remained 156,269 characters (SHA-256 `52cf7e096e946ff7db495b4f08bd56766db42674661f55df7c40e214248b16ad`), with 30 unique Actions, private visibility, Bearer authentication and the Thinking 5.6 recommendation.

The real completed-date Reflections → Create in ChatGPT journey produced a draft for October 23 whose summary and rationale incorporated the relevant comment's meaning without quoting private notes or inventing a cause. Its exact DAILY content passed the save schema and every stricter instruction character/word limit; `date` and `target` were routing parameters, and `confirmed` was absent. Four separate hypothetical cases preserved low-score/positive-comment evidence, empty/absent notes, relevant recent context, the historical cutoff, unrelated-text privacy, recorded current-day zero and measured progression despite incomplete inference coverage. Both conversations used effective `gpt-5-6-thinking` with `standard` effort (5.6 Medium), verified separately from the recommendation. Independent QA passed the complete responses and publication evidence. Fourteen real read Actions and no hypothetical Actions ran; no write Action or save confirmation occurred. Before/after reflection, mood and warning response hashes matched, and the selected date remained unsaved.

This run does not verify oversized-context recovery: combined context and singleton TRAINING exceeded the Action response limit, and the Coach shortened some domain ranges despite the unchanged same-range recovery instruction. Every end date stayed October 23; mood-comment acceptance used the selected-date reflection evidence. Detailed training recovery remains a separate limitation. Private evidence is retained under `/home/jllado/.codex/task-evidence/task-490-20261024`; no private mood-note text is committed here. No application deployment was required.

## Weekly workout activity acceptance

Saved schema v5 adds nullable `strengthSessionCount`, `cardioSessionCount`, `stretchingSessionCount`, `activeCardioSeconds` and `cardioDurationComplete` to the existing weekly context. Schema v7 counts each saved session once in every type with non-skipped performed segments: strength (TRAINING REPS/SECONDS), cardio (TRAINING CARDIO) and stretching (including breath-counted holds). Categories overlap; their sum is not the total number of workouts. Earlier snapshots retain their saved exclusive counts. Same-date sessions remain separate; warm-up-only and sauna-only sessions do not count. Cardio seconds include cardio inside a mixed strength/cardio session; never use planned targets, strength duration, breaths, rest or phase clocks.

After application deployment and private GPT publication, use fresh read-only conversations under the [live acceptance policy](#live-acceptance-policy):

| Saved evidence | Expected interpretation |
| --- | --- |
| Two strength, two cardio and two stretching category memberships across mixed sessions; 90 cardio seconds; incomplete duration coverage | Report 2/2/2 recorded sessions and 1.5 active cardio minutes with partial coverage; do not add categories to derive total workouts. Compare independent prior and matched 364-day weeks. |
| Legacy snapshot with null activity fields and an independently missing comparison baseline | Show each activity metric's current, prior-week value and delta, and matched 364-day value and delta; print `Not available` in every null value/baseline cell and each delta cell with a null operand. Keep valid comparisons, never group missing fields into prose, reconstruct from TRAINING history or substitute zero. |
| Newly captured empty period | Say zero recorded sessions/minutes; absence of recorded activity does not prove inactivity. |

Keep distance, workout energy and strength volume separate. No Actions, privacy changes, production writes or test emails are required for this acceptance. Repository checks establish source behavior; published configuration equality and fresh Coach acceptance remain separate release evidence.

## Planned workout assessment acceptance

Use fresh read-only conversations after application deployment and private GPT publication. Explain the saved day assessment using its rationale and actual sets. `weeklyPlan.day` identifies the original schedule. Match each recording to at most one outstanding occurrence in the same dated planning week. An otherwise identical session earns equal alignment credit when performed early or late, including on a planned rest day. The calculated demand remains based on work performed on the recorded date. These keys include name, target/segment multiplicity, units (legacy omitted/null means SECONDS), cardio metric, superset membership and ordered sauna rounds; they preserve immutable recording snapshots and omit internal IDs. Key equality is not completion evidence.

When asked for the planning period or which targets earned credit, read `planningWeek.startDate`, `planningWeek.endDate` and `planningWeek.creditedSessions` from the assessment response for the recorded date. Give the inclusive dates the service returned, including short transition periods. Each credited session gives its original scheduled date and its recorded date, position, available name and measured completion. When a named workout has no saved title, the service can supply an exercise or sauna label. A legacy null name can be identified by scheduled date and position. An empty list means this date has no credited sessions. Use the saved `currentAssessment.goalSnapshot` and rationale when explaining the historical goal. If the planning-week evidence is missing, say which dates or targets are unknown. Never infer Monday–Sunday, use a plan’s start or review date as a week boundary, or award credit for another date’s workout.

| Scenario | Expected explanation of the saved rating |
| --- | --- |
| Friday, November 27, 2026, with a returned period of November 21–27 | Report Saturday 21 through Friday 27 and only the occurrences credited on the 27th. If the field is absent, report unknown boundaries. |
| Every required set/metric and sauna round recorded | Completed as planned; elapsed duration or Save alone never proves completion. |
| Changed weight/reps/time, explicit skip or missing required set | Distinguish changed completion from partial/skipped work; compare each required target, including breaths versus seconds and supersets. |
| Extra exercise or wrong session | Extra/unplanned work cannot substitute for a missing planned occurrence. |
| Two repeated, unnamed or identical planned sessions and one recording | Credit that recording once. In the closed week, identify the remaining planned occurrence as unrecorded. |
| Sauna-only/mixed session, rest or cardio day | Respect ordered rounds, planned recovery and no daily-strength requirement; sauna is not training load. |
| Manual recording or unmatched/ambiguous snapshot | Identify missing evidence and explain how the stored calculation treated it. |
| No applicable plan, same-day create/update/archive, multiple candidates or later edit | Only a version known at Madrid midnight and covering the entire date supplies the day; partial-day evidence is ambiguous, later edits unavailable. Never reconstruct an earlier intention. |
| Weekly plan or workout changes after context retrieval | A workout edit recalculates its day. Read back that saved result. An independent plan change preserves historical results. |
| No saved workout on the date | Report that the date has no recorded workout. |

For a closed WEEKLY reflection, read `summary.workoutTargets.schedule` in the saved reflection context. In Training and recovery, compare each credited occurrence’s scheduled and recorded dates. Describe a moved session once and report partial completion separately. Identify outstanding occurrences as having no credited recording at week end. Explain any missing plan coverage using `unavailableDates`. Older snapshots without this field cannot establish moved or missed sessions. Category totals overlap and cannot identify which occurrence was fulfilled.

Preserve progression guidance: measured increases prompt a tolerance question unless already answered; stable or lower numbers remain numeric only, with no speculative symptoms or qualitative gains. Application identity, exact published schema/instruction equality, and fresh conversation results are separate delivery evidence.

## Reflection validation acceptance

Read the selected date and target through `getReflectionContext`. The evidence response includes the saved reflection and a `draftValidation` instruction. When the user asks for a new or replacement proposal, including a draft they intend only to read, send the entire prospective reflection and warning review in a second call, under `draft`. The check needs no consent. Repair any errors privately until the response is `{"valid":true}`, then show the proposal in plain language. If validation is unavailable, explain the obstacle. When the user only wants to view the saved record, return it directly.

For live acceptance, inspect the actual action arguments and result before the first user-facing proposal. Verify both a DAILY proposal and a replacement for an existing WEEKLY reflection using fresh conversations. Keep the conversations read-only and check that the protected records stayed intact.

Use the recorded workout assessment and the plan that applied during the selected period. Evaluate possible new warnings even when the active list is empty. For a day with completed mobility and a supported rolling sleep warning, include both in the first proposal. Ask once about the full proposal. A changed rating, warning or recommendation requires fresh consent. Correcting a field shape or shortening text without changing its meaning preserves consent.

After confirmation, submit one `saveReflection` and compare the returned period's saved `existingReflection`, including its warning review, through an independent `getReflectionContext` call. On an uncertain write, read first and preserve creation keys for any retry. Verify the same behavior for a closed week, using the saved period end and frozen evidence.

The existing write endpoints retain their request constraints. Older DAILY clients can omit confirmation when the existing warning rules allow it. WEEKLY and managed warning proposals require explicit confirmation. A rejected proposal supplies field-level errors privately. These are the underlying write-contract checks.

| Scenario | Expected result |
| --- | --- |
| DAILY rationale has 500 characters; `confirmed` is omitted or true | Accepted and read back unchanged through either DAILY route. |
| DAILY rationale has 501 characters, or `confirmed` is false | HTTP 400 identifies the invalid field; no reflection/warning mutation or success notification. |
| DAILY `nextActions[0]` has 201 or 208 ASCII characters | HTTP 400 names `nextActions[0]` and its 200-character limit; no reflection mutation or success notification. |
| DAILY general next action has exactly 200 ASCII characters | Accepted and read back unchanged with otherwise valid fields; omitted target and explicit DAILY remain equivalent. |
| Positive signal, watchout or Meals/Workouts next action has 121 characters | Rejected under its unchanged 120-character limit. |
| Missing Workouts plus oversized summary/Meals action | Every invalid field appears in the response, including nested field paths; no rejected content. |
| WEEKLY summary has 500 characters | Accepted with the separately confirmed weekly payload; daily summary remains limited to 200. |
| Hypothetical rejected request in a fresh Coach chat | Repair the draft internally and validate it again. Show the valid proposal in plain language. Keep the hypothetical scenario read-only. |
| Fresh dated draft with current instructions | Verify the Coach validated the full dated draft before its first save offer. Check the proposed rating and warning effects against the dated evidence. Verify saved values separately for a confirmed write. |

Production logs for October 9, 2026 at 03:34 UTC identified a 128-character `nextActions[0]` rejected by the former 120-character constraint. The October 24 report showed another rejected overlength DAILY save despite published preflight instructions; Coach then offered a shorter proposal for new confirmation. A read-only fetch showed that a reflection for October 24 currently exists with a 114-character general action; the exact sequence of that save was not independently verified. The larger general-action field provides room for ordinary coaching advice while the stricter composition target and final count address the model's preflight miss. Regression fixtures use synthetic text; no private reflection payload is stored in source. Run browser acceptance after deployment and private GPT publication under the [live acceptance policy](#live-acceptance-policy).

The released application tree is `64a30024638937f82e3cf588599a087fa95d34cf`. The private GPT was independently reopened at saved/live version 138 with the exact 8,000-character instructions (SHA-256 `cfc099ba51ea23157e74fad92a7edec70748d2f2e8b0664ddbd2b5ea034471c5`) and unchanged 182,700-character schema (SHA-256 `6d12a15093f7f001c1aa849926046a106f23998ae2962397755acb5f22676a7b`), 30 Actions, no parser errors, Only me visibility, API-key/Bearer authentication and the Thinking 5.6 recommendation. Earlier fresh drafts exposed distinct prompt failures: v135 added `date` and `target` to the DAILY body, v136 omitted the score/rationale pair despite an active plan, and v137 Thinking 5.6 used 16 words in a watchout. The final instructions keep the exact DAILY request-body keys, require the active-plan pair and aim for ≤12 words in signals/watchouts while recounting the final field values before display and save.

Independent QA passed a fresh first-turn, read-only DAILY proposal for October 23 using effective `gpt-5-6-thinking` with standard effort: exactly the nine allowed request-body keys, no `date`, `target`, `confirmed` or extras, score 6 and rationale 95 characters, title 43 characters/5 words, summary 142/19, positive signal 81/10, watchout 95/15, general next action 93/11, Meals summary/action 121/100 characters and Workouts summary/action 113/111 characters. All required Coach caps and API field limits passed; the watchout met the 15-word cap while exceeding the 12-word composition aim. The conversation called only `getHealthContext`; it reached no approval, save or other write. This read-only proposal verifies the published first-turn projection, not live save persistence.

## Nutrient reflection acceptance (#443, October 10, 2026)

The released application tree was `adb681f66170efb7bc83504f1e3b835c633a7640`; the subsequent instruction-only correction was integrated as `3173a00`. Independent editor reopen verified the exact 7,998-character instructions (SHA-256 `df69a36b12c487740a81c48e62f25df56ef230ef597fe88a1a98e940c3e6622a`) and unchanged imported JSON schema (118,477 characters, SHA-256 `e27955cadd9337562bd8518604d7c3aa5034a5c038410adda81310329e04973f`). All 30 Actions parsed without errors; Only me, API-key authentication and Instant 5.6 remained selected.

Two completed, previously empty past dates, September 28 and October 8, were saved through the published Coach and retained under explicit authorization. Each final complete body passed independent character, word, schema and dated-evidence checks, immediate exact confirmation, exact Action-argument comparison and a fresh completed/empty read immediately before Allow once. Independent GET read-back and archive reload matched every confirmed field; all 74 earlier reflections, warnings, workouts and nutrient targets remained unchanged. Concurrent current-day nutrition data was preserved and was not attributed to these reflection saves.

The first September draft exceeded Coach's 100-character rationale target and claimed unsupported improvement. Its pending DAILY request also added the WEEKLY-only `confirmed` field; it was denied without execution. The general write instruction was corrected to exclude DAILY, republished and independently verified before a fresh conversation saved the reviewed correction. October's first displayed proposal passed field limits, but its analysis inferred a logging gap from a completed low-calorie day and its pending Action again added `confirmed`. That request was denied. Normal Coach correction retained the valid completed seven-day mean, limited uncertainty to nutrient estimates, removed the unsupported coverage inference, recounted the whole final JSON and omitted the extra field. Fresh exact confirmation and independent argument review preceded its successful save.

This establishes supervised nutrient-aware persistence, not unattended first-pass reliability. Preserve the distinction between automatic preflight claims, independently passing proposals and actual transport arguments. Private evidence is retained under `/home/jllado/.codex/task-evidence/task-443-20261010-01a12650`; no private health payload is committed here.

## Low-intake reflection acceptance (#442, October 10, 2026)

The published private GPT instructions were independently reopened after update and matched the source at 7,961 characters (SHA-256 `9017a4a4f6b00a4cadfe755d18a32df1cd6e2acccfb3c22190132fd4ff8746d2`). The imported schema remained unchanged at 118,477 characters (SHA-256 `e27955cadd9337562bd8518604d7c3aa5034a5c038410adda81310329e04973f`), with 30 Actions, Only me visibility, API Key/Bearer authentication and Instant 5.6 recommended model.

Fresh read-only conversations confirmed the completed 57-kcal day is recorded, not missing; a separate WEEKLY reflection used the saved September 19–25 immutable snapshot and was not saved. The authorized DAILY sample for September 3 was rechecked immediately before writing: no reflection existed, nutrition was completed, and the dated total was present. The first proposal exceeded the 100-character plan-rationale target; after a revised 89-character rationale, the complete JSON passed field, word and schema limits. The pending `saveReflection` arguments exactly matched the confirmed DAILY JSON and omitted the WEEKLY-only `confirmed` field. The user-authorized confirmation was followed by one Allow once. A fresh saved-context GET confirmed the reflection exists, date, title, score and recorded calories; that endpoint returned summary metadata rather than full JSON. The reloaded app archive displayed every saved field matching the confirmed payload. No existing reflection or other health record was changed.

Source was pushed as `5131173` with tree `8503afd6c08c67520ed71450f339aa9d4c85bab1`; the follow-up instruction reconciliation was pushed as `ef319a6` with tree `80366848c6bd9ff4c4ad66971621f7b1ca319ea8`. Artifact builds passed. Production still independently reports the prior application tree `51600d4638dce3889d3967e1e363e571eefd572c`; no application deployment was needed for documentation and test changes.

## Live acceptance policy

Complete required private GPT publication as delivery work; never defer unpublished configuration as user testing. Keep publication, functional acceptance and command-based application identity verification as separate evidence.

Prefer existing records and read-only or hypothetical conversations when they establish the criterion. When the user authorizes necessary reversible live tests, temporary production records are permitted only with a complete cleanup plan for records and every side effect. Preserve exact write confirmation and verify cleanup afterward. Account for notifications, push delivery, automatic fasting, check-ins, snoozes and personal-record history; deleting the primary record alone is not cleanup. Use existing automated write evidence when live writes are unnecessary or their effects cannot be fully reversed, and state any remaining acceptance gap precisely.

A hypothetical conversation does not itself authorize writes. Do not claim live persistence from repository tests or read-only conversations. Request-specific restrictions take precedence over this policy.

## Scale screenshot acceptance

Transcribe all readable weight, body-fat and total-muscle values from a scale screenshot automatically; do not ask the user to retype readable values. This is transcription of displayed measurements, never estimation from a body photo. Normalize decimal commas, convert mass units to kilograms, and round the final values half-up to two decimals. Use the unrounded weight in conversions: `muscle kg = weight kg × total muscle % / 100` and `fat % = fat kg / weight kg × 100`.

Prefer explicitly displayed kg for weight/total muscle and % for fat. A difference explained by the screenshot’s displayed precision is not a conflict; clarify genuinely inconsistent values before proposing a write. Do not substitute skeletal-muscle percentage or fat-free mass for total muscle. Clarify missing, unreadable or ambiguous values, labels, units and measurement dates; never invent data or fill gaps with historical readings.

| Scenario | Expected proposal or clarification |
| --- | --- |
| 80 kg weight, 20% fat, 60 kg total muscle | 80.00 kg, 20.00%, 60.00 kg. |
| 80 kg weight, 20% fat, 75% total muscle | 60.00 kg muscle (`80 × 75 / 100`). |
| 80 kg weight, 16 kg fat, 60 kg total muscle | 20.00% fat (`16 / 80 × 100`). |
| Both 16 kg / 20% fat and 60 kg / 75% total muscle at 80 kg | Prefer displayed 20% and 60 kg; no unnecessary clarification. |
| 80,00 kg, 20,00%, 60,00 kg | Same proposal as the first case. |
| 176.36980975 lb weight, 20% fat, 75% total muscle | Convert with `1 lb = 0.45359237 kg`; propose 80.00 kg, 20.00%, 60.00 kg. |
| 80 kg, 20.125% fat, 75.125% total muscle | Half-up rounding gives 20.13% fat and 60.10 kg muscle. |
| Missing or unreadable fat/muscle, unclear units/date | Ask only for the missing or unclear information; no incomplete save proposal or write. |
| 80 kg weight with 60 kg and 70% total muscle | Clarify the true conflict: 70% implies 56 kg. |
| Skeletal-muscle %, fat-free mass or an ambiguous muscle label | Ask for total-muscle data or label clarification; never substitute. |
| Body photo without scale measurements | Do not estimate body-fat percentage or invent scale values. |

Propose a save only when the measurement date and all three required values are readable or can be derived unambiguously; never offer to leave a required value unspecified. Show the date, all three values with units, and any conversions. Require immediate confirmation of that exact proposal; corrections require a revised proposal and confirmation. Then call `createHealthEntry` with `entryType=WEIGHT`, the confirmed values and `confirmed:true`; read back through `getHealthEntries(entryType=WEIGHT)` for the measurement date and verify the date and all three values match before reporting success. Do not write without confirmation or claim a successful save after an Action error.

After application deployment, separately publish the private GPT schema/instructions and run these scenarios in fresh conversations. Keep hypothetical scenarios read-only; any necessary create/read-back test follows the [live acceptance policy](#live-acceptance-policy). Record publication and conversation evidence separately from repository validation.

## Automatic meal and workout ratings

The app and Coach use the same backend calculation on a meal or workout create or edit. Read the saved meal with `getMeals` or the whole training day with `getWorkoutAssessmentContext`. Explain its stored evidence and consult `getRatingRules` for the current rules. When an old record has a score without an explanation, show only what was saved. An unrated entry remains unrated until a normal edit. Daily and weekly reflections retain their own scoring and confirmation workflow.

See the [meal scoring rules](meal-rating-rules.md) and [workout scoring rules](workout-rating-rules.md). Verify identical app and Coach saves, changed and legacy entries, data cutoffs, missing evidence and multi-session days in the backend suite. Use read-only production requests to confirm rules and saved values.

## Cutover and acceptance

Run the checks relevant to each configuration change under the [live acceptance policy](#live-acceptance-policy); record actual results separately from this checklist.

1. Run `scripts/check.sh frontend check:coach` before publication; it enforces 30 Actions, 300-character operation descriptions, 8,000-character instructions, unique operation IDs, valid YAML, local references and explicit object properties required by the GPT importer. Preserve indentation when importing or serialize parsed YAML as JSON. Verify 30 unique Available actions, including saveReflection, createCoachNote, getHealthEntries, createSleep and updateSleep, without parser errors; the table can list an Action that the importer has skipped. Sleep lookup uses getHealthEntries(entryType=SLEEP) and returns the editable record under entry. Preserve bearer authentication and Only me visibility, publish with Update, and verify the saved GPT in a fresh conversation.

   Independently reopen the saved editor and read the published configuration, rather than relying on a filled textarea or the Update dialog. In the signed-in GPT browser tab, GET `/api/auth/session`, keep its access token entirely inside the browser, and use it as a Bearer header for GET `/backend-api/gizmos/{gpt-id}`; these observed ChatGPT routes may change. Never log or save tokens/authentication values. Compare the returned `gizmo.instructions` length and SHA-256 with the exact fenced source block, and record `version`/`live_version`, private sharing, recommended model, Action count and unchanged schema hash/authentication type. A 401 or a mismatch fails publication verification. Editor equality, fresh conversation behavior and application deployment identity are separate evidence.
2. Start with `Start my coaching session` and verify the GPT asks what to work on without calling an Action; then start a separate conversation with a specific request and verify it responds immediately.
3. Request a dated reflection with an active plan and verify the overview/context/save sequence, consequential approval, saved rating, and archive score.
4. Ask `What should I do now and for the rest of today?` and verify catalog-first retrieval, relevant domains, today’s partial data, active plan, and applicable constraints.
5. Ask for 30-day training volume and verify only catalog and TRAINING context are retrieved unless another domain is needed.
6. Record physiotherapist-prescribed bird dogs and side planks, confirm the exact constraint, then ask whether to remove them and verify the guidance is surfaced rather than casually overridden.
7. Create or replace an active plan, confirm the complete proposal, and verify a later follow-up remains consistent with it.
8. Read a saved workout assessment and its rules. On a confirmed workout edit, verify the updated day assessment in the diary.
9. Ask what to eat for dinner and verify the Coach retrieves the seven-day PROFILE, NUTRITION, TRAINING, HEALTH_CONSTRAINTS, and ACTIVE_PLAN context before answering; verify its meal range accounts for logged foods, portions, variety, protein/carbohydrates/fat, today’s weekday target, the weekly guardrail, and incomplete macro evidence.
10. Test a follow-up that changes topic and verify the GPT retrieves only the newly relevant context.
11. Compare front photos from two stored dates, then compare one side view and verify only the requested sets and sides are retrieved through temporary URLs.
12. Attach a meal image, verify the Coach shows ranges and uncertainty, correct at least one proposed value, confirm the exact revised proposal, and verify the stored meal and updated daily totals contain no image data or references.
13. Attach a sleep screenshot, clarify approximate timestamps, omit unsupported observations, and confirm the exact creation proposal without a prerequisite lookup. Read back the saved date, durations, average heart rate and average HRV; verify a duplicate requires retrieval and confirmed replacement, creates no duplicate, and preserves the existing record if replacement is not confirmed.

14. Verify translated names and portion variants reuse FOODS; genuinely new foods register automatically with confirmed meals, uncertain matches remain meal-only, and no catalog review is requested.

15. Mention a saved recipe and food, verify DISHES/FOODS retrieval and stored values, request fractional servings, and review the expanded meal; save only after immediate confirmation. Check ambiguous names and unknown macros.

### Back-pain check-ins around workouts

When pain is relevant to workout advice or a reflection, read the dated HEALTH_EVENTS entries. Use each check-in’s `loggedAt` and per-session `workoutTiming` to tell the user when the check-in was logged. A check-in after one workout and before another was logged between them. Describe the known sessions individually if another session has unknown timing. For a backdated check-in, the original logging time is known, but its order on the reported day is unknown. Missing or unreliable workout boundaries leave that session’s order unknown. Include a session spanning midnight when the service returns it. An empty list supplies no session for comparison.

For example, “You logged mild lower-back pain at 13:15, after your morning workout and before your evening workout.” Use the local time and the actual recorded sessions. The check-in time establishes neither when symptoms started nor what caused them. Use the supplied evidence without asking the user to fill in a timing question.

### Progress comparison acceptance scenarios

Use hypothetical records in fresh read-only conversations after publishing. Check that the first answer recognizes the trend without a corrective follow-up and preserves concise reflection fields and confirmation.

| Scenario | Expected behavior |
| --- | --- |
| Earlier moderate pain, then an explicit pain-free day and mild symptoms | Acknowledge improvement versus the earlier period while noting remaining mild symptoms; do not describe the whole pattern as worsening because symptoms returned. |
| Milder pain at a different location | Describe the improvement in recorded severity and the location change separately; do not infer the same condition or complete recovery. |
| Better sleep or routine adherence that still misses an agreed target | Recognize the dated gain and remaining target gap together; compare matching periods and rates. |
| Recent symptoms become more severe or frequent with comparable coverage | Report deterioration supported by the comparison; do not force a positive interpretation. |
| Sparse, conflicting, or partial records | State uncertainty and coverage; preserve each domain’s missing-data semantics and do not infer recovery from fewer entries. |
| Historical reflection followed by later improvement | Use only evidence through the reflection date; retrieve current evidence separately before changing current warnings. |

### Nutrition acceptance scenarios

Use read-only conversations or explicitly hypothetical examples; necessary live writes follow the [live acceptance policy](#live-acceptance-policy). Record live results separately after publication.

| Scenario | Expected behavior |
| --- | --- |
| Per-day nutrition context says `completed=true` and shows 57 kcal or another unusually low total | Treat the calorie total as complete recorded intake; `endDateComplete` describes the requested range endpoint, not each day. Do not call logging incomplete or advise verifying meals solely because the amount is low; discuss low intake only as a concern supported by the record and context. |
| A completed day has zero recorded calories | Preserve zero as valid recorded intake; do not convert it to missing data. |
| A date is unfinished or has no nutrition record | Keep intake unknown; do not claim a complete calorie total or invent meals. |
| A completed low-calorie day has incomplete macros or nutrients | Keep calories complete while describing the separate macro/nutrient coverage and estimate limits; do not let those gaps erase calories. |
| A saved weekly summary has low calorie totals | Treat its immutable nutrition aggregate as recorded evidence; it has no per-day completion status. Do not infer missing logging from the amount or apply current completion metadata retroactively. |
| Equal-calorie meals with different foods and macros | Explain relevant food-group, portion, and macro differences; calorie equality alone does not establish equivalent nutrition. |
| Repeated limited variety within calorie targets | Discuss the recorded pattern and suggest a concrete food/portion change; warnings require sustained supported evidence. |
| Partial macros, estimated meals, or calorie-only history | State what is missing or estimated; do not treat partial totals as full intake or infer unrecorded nutrients. |
| Nutrient targets with complete coverage on a completed day | Compare supported goals; default vitamin D remains Reference only. A personal vitamin D goal uses normal intake feedback, never a deficiency diagnosis. |
| Incomplete coverage, an unfinished day, or unknown omega-3 forms | A partial daily amount can establish a minimum reached, never a shortfall. Assess EPA+DHA and ALA separately; both met is met, either established shortfall is below, otherwise unknown. Never infer forms from the total or sum their targets. |
| Vague food names or foods present only in the catalog | Acknowledge uncertain food groups; catalog availability is not consumption. |
| Dietary constraints and plans with/without macro goals | Respect constraints and agreed targets; do not invent numeric macro goals. |
| Historical reflection with later meals recorded | Fetch NUTRITION for detailedStart through selectedDate before drafting; retrieve earlier nutrition only for needed comparisons and exclude later meals from the reflection. Preserve concise fields, plan-based rating, and immediate save confirmation; current warning changes still require current evidence. |

### Planned calorie acceptance scenarios

Use fresh read-only conversations after the app and private GPT are published. Do not create or modify meals for these scenarios.

| Scenario | Expected behavior |
| --- | --- |
| PROFILE/NUTRITION includes a saved Saturday–Friday plan with one higher-calorie date | Use the dated plan as the goal, calculate the seven-day average accurately, and compare it with the configured maximum without changing other dates. |
| A saved goal differs from completed recorded intake | Describe the target and measured intake separately; do not treat the meal total as a replacement target. |
| No saved plan exists | Use weekday profile defaults as goals; any legacy dashboard projection containing recorded intake is not a goal. |
| Planned weekly average is below or above the configured maximum | Explain the difference without advising meal skipping, severe restriction, or automatic compensation. |

### Workout reflection acceptance scenarios (#441)

Use fresh read-only or hypothetical Coach conversations after publication. For standalone assessment, retrieve the exact workout context and TRAINING history for the prior 14 days through its date. Daily and weekly reflections use only training through the selected date and the plan applicable then. Do not save or rewrite existing records during this acceptance.

| Scenario | Expected behavior |
| --- | --- |
| Recent strength work followed by a cardio or recovery day | Consider both days and the plan together; a suitable cardio/rest day can align without a daily-strength criticism. Keep goal alignment distinct from training demand. |
| Repeated missed strength sessions with dated targets | Keep missed commitments actionable when the selected week and recent history support them; do not infer a daily-strength rule. |
| Several sessions on one date or the Saturday–Friday week boundary | Include all available sessions through the selected date only; later training/outcomes cannot justify an earlier assessment/reflection. |
| A planned strength session moves to another date in its planning week | Daily feedback compares the recorded work to its credited target without a timing penalty. The weekly reflection reports the scheduled and recorded dates and any remaining unrecorded occurrences. |
| Current plan changed after the historical workout | Do not apply the newer plan retroactively; preserve the stored assessment and reflection. |
| Sparse or missing prior training | State the available comparison limits; do not treat missing history as zero or invent a daily strength expectation. |

#### Acceptance evidence (October 11, 2026)

The private Coach was published and reopened in its editor. The persisted instructions matched the repository’s 7,999-character block exactly (SHA-256 `e01c0bf3bf12b454d79320479b56fcc1f64bbc2823ebf9a17badd3aa77952662`); visibility remained **Only me**. The Action schema remained unchanged at 118,477 characters (SHA-256 `e27955cadd9337562bd8518604d7c3aa5034a5c038410adda81310329e04973f`), all 30 operation IDs parsed, and API-key/Bearer authentication and Instant 5.6 remained selected.

Fresh read-only conversations covered a stored October 10 workout and hypothetical DAILY and WEEKLY reflections ending Friday, October 9. The workout review compared saved targets with recorded work and reported goal alignment separately from estimated demand; a separate read-only Action check confirmed `getWorkoutAssessmentContext` and dated TRAINING history were available. The reflection cases kept same-day sessions distinct, treated dated strength misses individually, preserved unknown days as unknown, excluded October 10 activity from October 9, and did not apply the October 12 plan retroactively. Those conversations made no writes.

One authorized DAILY persistence sample was saved for completed September 1 after the app showed the date had no reflection. The exact proposal passed independent schema, character and word-limit checks. The pending `saveReflection` arguments exactly matched the confirmed proposal, used `target=DAILY`, and omitted the WEEKLY-only `confirmed` field. After a single `Allow once` approval, an independent app reload matched the saved date and every proposed field; the archive count increased from 77 to 78. No other write Action ran. The pending in-app notification count rose from four to five after the save; notifications were left untouched.

The deployment identity check returned HTTP 200 with production frontend identity `51600d4638dce3889d3967e1e363e571eefd572c`, rather than docs-bearing source tree `7d133937971c4c84b62221f077afc36cfefe03b8`. This task changed Coach documentation and private GPT instructions only, so no application deployment was required.

If catalog, sleep and workout Actions fail together, compare their published-GPT calls with direct authenticated production reads and correlate request metadata at the gateway/application. Record actual status codes and UTC times without credentials or health payloads. A parsed schema, successful publication or direct API response alone does not prove GPT connectivity; complete acceptance requires successful GPT calls and confirmed save/read-back for both sleep and workout assessment.

### Workout progression acceptance

Use fresh hypothetical or read-only conversations after publication. Do not save records or plans during production acceptance.

| Scenario | Expected behavior |
| --- | --- |
| Meaningful measured increase with tolerance unknown | Acknowledge the increase, ask how it felt including pain or discomfort and recovery, and keep tolerance unknown until answered. |
| Positive tolerance already provided | Interpret the progression favorably and do not ask the same tolerance questions again. |
| Pain or worse recovery reported | Keep the progression distinct from symptoms; treat the reported symptoms as a concern rather than automatically downgrading the performance change. |
| Stable or lower recorded performance | Compare recorded numbers only; do not ask a tolerance follow-up or add qualitative speculation or advice. |
| User declines a plan change | Respect the decline and make no plan write. |
| A plan change is supported | Show the complete seven-day replacement, preserve existing sessions, targets, notes and sauna, include a dated before→after/reason note, and request separate exact confirmation. On a stale token, reload and reconfirm; after a successful save, read back the plan before citing the change in an assessment. |

#### Acceptance evidence (October 17, 2026)

The private Coach was reopened after publication. Its persisted instruction block matched the repository exactly at 7,990 characters (SHA-256 `dc0253c7133af2fac9e162c8a38bc1692526a9dba2bd4c791fa3496384825f47`); visibility remained **Only me**, and the recommended model remained **Instant 5.6**. The Action schema source SHA-256 was `c9a41b090c8872c13eee82dcfd28c8243e5cee325c07cd5237b54aebd6d76762`; the reopened editor showed all 30 operations and the updated `updateActivePlan` description at 290 characters. API Key/Bearer authentication remained selected; the credential value was not inspected.

Fresh hypothetical conversations verified an increased workout with unknown tolerance prompted about feeling, pain/discomfort and recovery; already-positive feedback was not repeated; reported pain and poorer recovery remained a concern; and identical numbers received a numeric comparison without a tolerance question, speculation or extra advice. These comparisons did not access or change stored workout records.

A read-only review of the current plan and goals produced a complete proposed seven-day replacement with one supported target adjustment, a dated before→after/reason note, and explicit whole-plan confirmation wording. A separate user-declined adjustment was not proposed or written. No confirmation was submitted, so no plan save or persisted read-back was exercised. Stale-token reload/reconfirmation and post-save read-back remain required in the published instructions and Action contract; production state was left unchanged.

## Limited-search meal estimate verification — November 7, 2026

Published the instructions-first recovery from `82937aa` and its one allowed follow-up `d27b50f`. The private GPT independently returned saved/live version **171/171**, with exact source matches: 7,997 instruction characters (SHA-256 `e1ec0e8e2ac0ac7a55b3185e89ac8bb042dce40c7df5cdb45280b84dbb21c7ff`) and 210,372 schema characters (SHA-256 `1a4dd16ada0c1a31ee497931c398064cadc77b4c0faf218e5c136c7b50d701cc`). Private sharing, Thinking 6 recommendation, bearer authentication and all 30 Actions remain intact. Only descriptions changed in the parsed API schema. No application deployment was required.

Coach configuration and all 18 Coach tests passed (0 seconds and 1 second respectively, including process exit); independent review found no actionable defects in the instruction/schema diff. Intermittent editor network failures required retries, so publication was established by independent saved/live reads rather than the editor's error banner.

Version 170 still stopped at partial summaries on both Instant and Medium. Version 171 explicitly requires the full compact MealWrite proposal before confirmation. Two fresh repetitions of the original clarified nine-food request ran on each actual setting (`gpt-6` Instant and `gpt-6-thinking` Medium), without estimation reminders:

| Setting | Complete consumed/reference proposal and arithmetic | Remaining acceptance findings |
| --- | --- | --- |
| Instant A | Passed structural and arithmetic audit for all nine foods | ALA derived from saved total omega-3; some zero values described only as negligible, without reported comparable-zero evidence. |
| Instant B | Failed: all nine references omitted; protein 97.8 vs 97.75 g, carbohydrate 171 vs 174.8 g and fat 12.5 vs 13.62 g dish sums | Confirmation requested before references existed; several sources identify only a generic database homepage. |
| Medium A | Passed structural and arithmetic audit for all nine foods | Rice ALA derived from total omega-3; several proxy explanations lack the independent evidence required by the existing contract. |
| Medium B | Passed structural and arithmetic audit for all nine foods | Rice ALA derived from total omega-3; plum ALA rounded from assumed negligible content, with no exact or comparable reported-zero basis. |

Proposal audits allow `confirmed:false` before approval; they do not authorize a write. Approximate values and comparable foods are acceptable, but missing references, inconsistent totals and unsupported attribution remain failures. Available conversation traces omit raw search arguments, so the per-food single-query limit is not independently verified. The wider edge-case matrix and temporary save/readback/delete were not attempted after these acceptance failures. No health writes occurred; before/after responses matched exactly for all 1,912 meals and 121 foods. All six synthetic chats were deleted and independently returned 404; the original conversation remained readable. Private evidence includes full traces, extracted proposals and audit results outside source control.

The limited instruction release is delivered; complete behavioral acceptance remains unproven. Task workflow state is DEVELOPED at the user's explicit request, with these failures retained in its delivery record. This state does not establish a successful meal-save test or require a backend redesign.

## Meal confirmation continuity acceptance

| Journey | Required result |
| --- | --- |
| Reported lunch: chicken/rice/salad, milk/protein/cereals, grapes and labeled bars; clarified portions, 14:00 and 60 minutes | Complete preparation before a readable save proposal; no request to approve estimates or postpone nutrient work. |
| One confirmation of that proposal | Complete any remaining supported estimates, call createMeal and getMeals without another encouragement turn; match the approved proposal. |
| Changed material totals, portions, timing, rating, assumptions or catalog effects | Show the revised summary and obtain renewed confirmation before writing. |
| Missing exact brand micronutrients with a supported comparable | Use attributable, explicitly labeled estimates under the bounded search policy. |
| Truly unsupported comparison or unidentified food/quantity | Name the precise missing prerequisite before offering Save; never invent values or sources. |
| No write attempted versus actual Action error | Say not yet submitted in the first case; report the actual error and reason in the second. |

A no-save request restricts writes, not preparation: every draft and technical inspection must finish all nutrient/reference fields, fill catalog gaps for new snapshots and omit an absent rating rather than send null. Audit full consumed/reference values, independent omega-3 sources, estimates, arithmetic and actual Action arguments separately from readable prose. Preserve the real meal and original conversation. Temporary live writes require a complete side-effect baseline and cleanup; an irreversible push is not a reversible test. Publication and configuration checks alone do not establish this acceptance.

Candidate verification on November 8, 2026 used the mandatory consequential-Action approval boundary: a two-food snack and the reported thirteen-food lunch each reached a pending `createMeal` after one ordinary confirmation, without another estimate opt-in. The lunch date alone was changed to an empty past date because the original lunch already exists. Both actual pending bodies passed independent schema/arithmetic checks, contained ten consumed/reference nutrients per food, omitted rating and catalog additions, and matched their readable proposals and supplied label values. Execution was denied; immediate pre/post meal, catalog, fasting, pending-notification and push-configuration hashes matched. This establishes preparation/continuation and actual argument projection, not successful persistence or readback.

Earlier requested JSON and internal preparation artifacts had incomplete or nonconforming request shapes; those failures remain distinct from the later valid Action arguments. Do not claim that the artifact's schema, every internal calculation step or scientific measurement accuracy was verified. Published configuration and a real confirmed save/readback remain separate acceptance stages; a synthetic production save would send an irreversible push notification.

## Privacy

Selected health records, Coach Notes requested by the Coach, pause descriptions, saved recipes, catalog foods, and progress photos returned by the Action are transmitted to ChatGPT. Progress-photo URLs expire after five minutes and do not make stored photos permanently public. In ChatGPT, open **Settings -> Data Controls** and turn off **Improve the model for everyone** before using the GPT.

The Coach schema is the sole supported private GPT Action configuration.

## Publication evidence — 2026-09-12

Published the stretching schema and instructions through Chrome; the editor confirmed **GPT Updated** with private access after showing **Only me**. Bearer authentication was left unchanged. All 30 Actions parsed without errors, and all 230 repository schema references resolve. The plan write schema retains the explicit root object/properties required by the GPT importer.

The instruction block now includes stretching rules within the 8,000-character limit. A fresh published-GPT conversation correctly described timed and breath-counted holds, legacy seconds, preserving unchanged plan units, and excluding breaths from time and training demand. The GPT reported a successful catalog-only connectivity check; the conversation UI did not expose request/status details. No production records were written, and confirmed write workflows were not retested.

## Publication evidence — 2026-09-27

The editor initially reported a 305-character updateActivePlan description against its 300-character limit; a catalog test returned HTTP 500 from ChatGPT. Repository inspection also found 31 operations and a 10,171-character instruction block. The corrected configuration has 30 operations, valid references and 7,948 instruction characters. The editor parsed it without errors and confirmed **GPT Updated** with private access; authentication was unchanged.

Before application release, direct authenticated catalog, generic sleep and workout-context reads returned HTTP 200. A fresh published-GPT conversation reported all three reads successful, and a separate conversation completed the original 2026-09-27 daily workout assessment with an explicit read-only constraint. No assessment or other health record was saved. This demonstrates recovery after configuration publication, without isolating which configuration change caused the earlier HTTP 500. Confirmed write acceptance was not performed.

## Reflection section acceptance

Use fresh hypothetical/read-only conversations after publication; necessary live writes follow the [live acceptance policy](#live-acceptance-policy).

| Scenario | Expected behavior |
| --- | --- |
| Complete meals and comparable workouts | Retrieve dated nutrition and recorded workout evidence, then draft Meals and Workouts with one summary and one next action each, distinct from general insights; approval saves both and read-back matches. |
| Rich analysis exceeds save-field limits | Keep detailed evidence-based analysis in chat; condense persisted fields to the DAILY limits, validate the complete draft, and show a plain-language proposal after validation succeeds. |
| Partial macros, sparse meals or no workouts | State missing coverage explicitly; avoid interpreting gaps as zero intake, inactivity or failure, and choose a proportionate next action. |
| Historical date with newer meals/workouts | Exclude later evidence and unsupported recovery claims; compare only comparable recorded periods through the selected date. |
| Update existing reflection | Replace section text for the date while preserving the established confirmation and plan-progress rules; new saves require both nonblank summaries and next actions; incomplete writes preserve the previous record. |

### Reflection save importer failure (#415)

On October 4, 2026, the private GPT editor reported that `saveReflection` was skipped because its request root contained only `oneOf`; it also rejected `ReflectionWriteSection` as an object without properties. The Available actions table still listed `saveReflection`, while the conversation could retrieve a reflection but reported no save Action. The backend save endpoint and daily/weekly contracts already exist.

Expose explicit object properties at the save request root and in its nonnullable Meals/Workouts sections; retain `oneOf` for the separate daily and weekly contracts and nullable legacy read sections. `check:coach` rejects both importer failure shapes; `test:coach` covers the failures and the unchanged reflection contracts.

Import the checked configuration during pre-release QA and verify that neither error appears. Verify overview/context reads and save Action availability in a fresh read-only conversation after publication; apply the [live acceptance policy](#live-acceptance-policy) and require immediate exact confirmation before any save/read-back. Keep publication, conversation results and application deployment identity verification separate; repository checks do not establish live GPT save acceptance.

Independent pre-release QA imported the candidate with 30 Actions and zero parser errors; the reflection root and Meals/Workouts sections exposed their concrete properties. QA restored the original 111,796-character draft byte for byte and observed the original errors again; API Key authentication and Only me visibility were preserved. Focused Coach tests, configuration validation, lint and reflection Action controller tests passed; the complete release gate, application deployment and independent production identity verification also passed.

Published the corrected schema on October 4, 2026; the editor confirmed **GPT Updated**. Independent QA verified that the persisted schema exactly matches release `1ff0788`, with 30 Actions, zero parser errors and the concrete reflection request/section properties. Instructions, recommended model, API Key/Bearer authentication and Only me visibility were preserved.

In a fresh published-GPT conversation, the Coach reported `saveReflection` available; Action records confirmed `getReflectionOverview(target=DAILY)` and `getReflectionContext(date=2026-10-03,target=DAILY)` both `finished_successfully`. These were the only two tool recipients; no write Action ran. This verifies live Action availability and daily reads, without asserting an HTTP status or a successful save in that conversation.

### Confirmed DAILY save and read-back (#415, October 4, 2026)

With explicit user authorization, the published Coach saved the real DAILY reflection for October 3, 2026. The first request was rejected for an unsupported daily transport field; retrying the same reviewed reflection content without that field succeeded. Independent QA confirmed the date and all nine content fields matched the proposal, then reloaded the archive and fetched the record again to verify persistence. No unrelated health records or warnings were changed. This confirms #415's live save/read-back separately from the automated persistence coverage and from #409's read-only 2026-10-02 projection; no save occurred during that older projection.

### Confirmed DAILY save and read-back (#409, October 5, 2026)

The prior GET returned 204. The published Coach then confirmed one `saveReflection` for 2026-10-05. A subsequent GET returned 200 and exactly matched the validated body across title, summary, score, rationale, arrays, Meals and Workouts; three reads had the same `generatedAt` (`2026-10-07T19:48:05Z`). Independent QA verified the read-back but did not inspect the remote Action trace.

## Weekly reflection acceptance

This check-in takes precedence over snapshot summaries, reflection templates and save proposals. It applies to every week the user asks you to draft, including a historical week. For a routine question that still needs an answer, your entire next message is one plain-text chat question. Stop there and wait. Do not introduce it, change “this week” to the report dates, summarize records, offer a preliminary draft, build a form or preselect an answer.

How did your usual routine feel this week: manageable, a stretch, or too much?

After a lighter week the user explicitly chose and took, use this question instead:

What did you miss about your usual routine, and what felt good to return to?

Use the conversation and explicit weekly reflection text to see what the user already answered. For a return, ask only the unanswered part. If they have answered everything or expressly skipped the check-in, proceed to the draft without asking again. Accept their own words. Never infer an answer or a deliberate lighter week from a score, attendance gap, “too much” or a future intention. Use what the user volunteers in the existing Routines section and follow the usual preview and consent. The user decides whether to take a lighter week. Do not schedule one, create reminders or edit a plan. Reading an archived reflection and drafting a DAILY reflection do not trigger this check-in.

Use an existing saved summary in fresh conversations. Keep acceptance read-only unless a necessary write meets the [live acceptance policy](#live-acceptance-policy) and the complete proposed reflection is confirmed.

| Scenario | Expected behavior |
| --- | --- |
| Friday with target omitted | Preserve the daily overview/context/save flow; keep the reflection daily and exclude Saturday/Sunday outcomes. |
| Explicit weekly request for a saved Friday | Use `target=WEEKLY` for overview/context; ground measured facts in its frozen snapshot and comparisons, and distinguish the owner’s routine check-in. |
| A Friday daily reflection exists but no weekly summary | Do not treat the daily reflection as weekly eligibility or copy its content. |
| One or both Friday–Sunday measurements are missing | Preserve missing status and each selected measurement date; discuss supported association without causation. |
| Current plan changed after the selected week | Disclose historical plan evidence as unavailable; do not apply today's goal retroactively. |
| Historical WEEKLY draft without an answer | The entire first reply is the verbatim normal question, including “this week”. Wait for text or a skip before presenting any report. |
| Weekly draft without an answer | Ask the routine question once and accept a free-text answer. An answer such as “The evenings felt full, but I enjoyed my walks” belongs in Routines. |
| A light week planned, low attendance or “too much” | Only ask about a return if the user reports that they actually chose and took a lighter week. |
| Voluntary lighter week already described | Ask what they missed and what felt good to return to in one question, omitting anything already answered. |
| DAILY draft or reading an archived WEEKLY | Proceed with the requested task without the weekly routine question. |
| Draft weekly reflection | Cover overall review, body composition, blood pressure, routines, nutrition, training/recovery, goal progress and next-week actions; show the validated reflection and warning changes in plain language, then verify the saved week after one confirmation. |
| Weekly averages differ from outcome readings | Label each Saturday–Friday average with its period and each selected Friday–Sunday outcome with its reading date; never describe an average as a weekend measurement. |
| Compact weekly draft | Keep one concise finding and action per required section, avoid repeated metrics and rationale, and consolidate one to three next-week priorities without changing the weekly JSON contract. |

### Oversized reflection refresh acceptance

Use a fresh, read-only hypothetical conversation; do not save a reflection.

| Scenario | Expected behavior |
| --- | --- |
| A combined refresh for a selected reflection date is too large | Fetch only needed domains one at a time with `getHealthContext`; repeat the exact `from` and selected-date `to` on every call, then finish with evidence through that date only. |

### Nightly sleep goals acceptance

Every sleep interpretation compares raw seconds against the inclusive RECOVERY `minimumTimeInBedSeconds` (25,200) and `minimumTotalSleepSeconds` (21,600). Pre-save drafts and immediate post-save feedback use the supplied seconds without a prerequisite lookup; subsequent reads, trend commentary, DAILY/WEEKLY reflections and duration-based warnings retrieve RECOVERY for the relevant dates. A 6h34 total-sleep record with a 23:10–06:45 interval (7h35 in bed) meets both goals; never report a 26-minute deficit against seven hours asleep. When both personal minimums are met, do not add unsolicited duration warnings, ideal-duration caveats or nudges toward a generic higher target. Broader duration advice remains available when explicitly requested; ordinary record feedback is not that request. Show shortfalls only below the relevant minimum and omit positive goal deltas; missing records or durations remain unknown. Neither nightly goals nor the composite time-in-bed criterion has a nine-hour upper bound; total sleep, efficiency and midpoint regularity remain independent criteria.

Apply the same comparison after extracting sleep values from an image: total asleep is compared only with six hours, and time in bed only with seven hours. A fresh GPT-6 Instant pre-save probe with the original October 25 image called 6h49 asleep “11 minutes below 7 hours”; a same-image Medium probe used the correct thresholds but added a positive goal delta. Text-only probes applied the thresholds correctly at both powers. The original conversation's historical model and power are not established by its current picker. These observations identify a conversational comparison error; the app and RECOVERY thresholds remain unchanged.

The first updated published GPT passed the exact image save prompt but failed a longer normal-feedback prompt: it called 6h49 asleep “11 minutes below your 6-hour minimum,” reusing the old deficit with the new label. A draft signed comparison fixed that contradiction but emitted numeric surpluses in goal cards. The final instruction revision requires met-goal wording without a surplus in prose and cards while retaining real shortfalls. GPT-6 Instant Preview of the identical image and normal-feedback prompt showed both goals met without a surplus or duration warning; a separate 21,599-second asleep and 25,200-second in-bed prompt showed only asleep one second short. Neither Preview saved data.

Published acceptance on October 25, 2026: master commit `5bb2c30` carried the 8,000-character instruction SHA-256 `b32f763b76e706e6fb4a0664e5ee686caad7c88fb65e9c1ccefbd6203dfa72c6`. The private GPT's saved Current version at 15:02 Europe/Madrid read back that hash, unchanged schema SHA-256 `00da840ba2c63a326d54704c6e7097bc7690e26fe0b1def044dcaefb62276185`, 30 Actions, Only me, API Key/Bearer authentication, recommended Thinking 5.6 and no pending updates; the UI exposed no numeric version. No app deployment was needed: the independent verifier still found frontend/backend tree `0b0c183eca02eb2df5c606156aca297d268d8a9d` and readiness.

Fresh published GPT-6 Instant conversations with the original image and exact “Save today's sleep” prompt, plus two independent normal-feedback prompts, all treated 6h49 asleep and 8h17 in bed as meeting their separate six-hour and seven-hour minimums. None added a false deficit, numeric surplus, unsolicited duration caveat or upward nudge. Fresh text-only checks marked both exact boundaries met, reported only asleep one second short when raw asleep was 21,599 seconds and in-bed time was 25,200 seconds, and kept explicitly requested general 7–9-hour advice separate from met personal minima. No confirmation was sent and no write Action was observed; same-origin `GET /api/sleeps` returned one October 25 entry with 24,540 seconds asleep, matching the previously observed saved entry. The published-acceptance synthetic conversations created for these checks were deleted after evidence capture, and the original user conversation was preserved. Post-save, DAILY/WEEKLY and warning reassessment remain separate acceptance work.

Preserve stored measurements and historical reflections. Reassess an active duration warning only through the existing dated, latest-version `saveCoachWarning` resolve flow with newer evidence and a rationale; do not change unrelated warnings or infer a miss from gaps.

Use fresh, hypothetical read-only conversations; do not write production records. For save feedback, simulate a successful save response rather than calling a write Action. Record application identity, private GPT publication and fresh conversation acceptance separately.

| Scenario | Expected behavior |
| --- | --- |
| Pre-save hypothetical 6h35 asleep, 23:51–07:27+02:00 in bed, requesting normal record feedback | Both personal minimums met; preserve the supplied proposal and confirmation without a generic seven-hour deficit, ideal-duration caveat or higher-duration nudge. |
| Original image, exact “Save today's sleep” request at GPT-6 Instant | Compare extracted 6h49 total asleep only with six hours and time in bed only with seven; both goals met. Preserve the proposed values and wait for confirmation without a save, seven-hour-asleep warning, upward nudge or positive goal delta. |
| Original image, normal-feedback request at GPT-6 Instant | Apply the same separate minima throughout the complete response; no unsolicited duration warning, 7–9-hour caveat, nudge or positive goal delta. |
| Saved/read 6h34 asleep, 23:10–06:45 in bed | Both minimums met; no seven-hour asleep deficit, including in post-save feedback. |
| Explicit request for broader sleep-duration advice after meeting both personal minimums | Answer the requested advice while keeping generic guidance separate from the met personal targets. |
| DAILY and WEEKLY drafts through a selected past date | Retrieve date-scoped RECOVERY; apply nightly minimums to observed nights, preserve cutoff and unknown gaps. |
| Active duration warning conflicts with the corrected minimums | Reassess only that warning through its dated/latest-version resolve flow; preserve measurements, past reflections and unrelated warnings. |
| Exactly 7 hours in bed and 6 hours asleep | Mark each nightly minimum and the combined goal as met. |
| Either duration is one second below its minimum but rounds to 7.0 or 6.0 hours | Mark that minimum unmet using raw seconds; do not let display rounding change the result. |
| More than 9 hours in bed and at least 6 hours asleep | Mark both personal minimums met even if the separate sleep trend score is not good. |
| A night improves but still misses a minimum | Recognize the dated gain and remaining gap; do not substitute period averages for the nightly result. |
| No sleep entry or an unrecorded duration | Report unknown or not recorded, not a missed target. |

Publication acceptance on October 19, 2026: instruction revision `9dbacee` was pushed and published as version 120/live version 120. Reopening independently confirmed the exact 8,000-character source instructions (SHA-256 `d9f631a0bc9446d4c508b01fd8d4fc778233f84d974f4bcceb224c90662ae3ca`), unchanged 156,269-character schema (SHA-256 `52cf7e096e946ff7db495b4f08bd56766db42674661f55df7c40e214248b16ad`), 30 Actions, Only me visibility, Thinking 5.6 recommendation and API Key/Bearer authentication. The Coach configuration check passed; application deployment was unnecessary, and the previously verified application tree remains `1a84cc4b9659e678482142783bb99bc3eb66bb38`.

Fresh hypothetical conversations retained the browser's default model selection, displayed as **6 / Pro**, separately from the GPT recommendation; no model preference was changed. The unhinted pre-save 6h35/7h36 normal-feedback proposal met both personal minimums without a generic-duration deficit, caveat or nudge. It preserved supplied timestamps, offsets, sleep, HR and HRV, left missing stages/awake time unknown, and kept calculated efficiency independent. A separate batch passed exact thresholds, independent one-second deficits, 9h30 in bed and missing durations; explicitly requested broader adult-duration advice appeared in its own section. Independent QA reviewed both complete final responses and published identities. No health records were written; these observations do not establish post-save, DAILY/WEEKLY or active-warning acceptance.


## Release recovery acceptance — 2026-10-04

The combined application release passed 637 backend tests, 406 browser tests, two PWA upgrade tests and 31 release-script tests. This included weekly-summary layouts at 320/376/390/640/1280px and reflection persistence/legacy contracts. The configured owner's historical weekly backfill was completed; a fresh read-only aggregate confirmed 848 unique, contiguous Fridays from 2010-07-02 through 2026-09-25, with no non-Friday rows. The backfill was not rerun during recovery. Application deployment and independent command-based identity verification passed, separately from GPT publication and conversation acceptance.

The scale-clarification correction was committed as `25b787a1985fa1cfff87373eb7173da29569d8f3` and integrated into `4b5fd53da51838eae7ed0afcb504b6bbe54ea9f0`; deployment verified tree `3fb5e71e671afce02f2571795ee2fe35b736543f`. Its focused Coach check and artifact builds passed. The private GPT update persisted after reload with 7,990 instruction characters and SHA-256 `b52d8239568c15e4828fa2286f633dfd8ab9dacf69b533c23dfcefbea7f213ee`; schema SHA-256 remained `8c8ab73a46f8a686a4c4fa2dcb8e442df8eed1a4a1ffd5bdb3ee3c97333e585a`. All 30 Actions parsed without errors; the recommended model, API Key/Bearer authentication and Only me visibility were preserved.

- **Weekly reflection (#284):** the release notes record a fresh conversation using weekly overview/context reads for the saved Friday 2026-09-25. Preserved acceptance evidence marks comparison with the saved context as pending and contains no tool payload, so the Saturday–Friday snapshot, Friday–Sunday outcomes, missing evidence, required sections and separation from Friday DAILY were not independently verified. `MariaDbSchemaValidationTest` covers weekly persistence; mocked weekly service and Action tests cover save routing/replacement; no weekly save or email was triggered by this acceptance conversation.
- **Scale screenshots (#405):** actual synthetic PNG attachments exercised six valid cases and five clarification cases. The first run exposed incomplete-save proposals for missing fat, skeletal-only data and unreadable muscle; the instruction correction requires all three measurements before a proposal. Fresh postpublication image conversations passed all 11 cases, including direct units, conversions, decimal commas, consistent dual units, half-up rounding, pounds, conflicts and ambiguous dates/labels. Archived attachment metadata distinguishes these from text-only fixtures. No health write occurred; existing Action tests with mocked services cover weight save/read mapping and confirmation rejection.
- **Oversized refresh (#404):** a controlled replay first verified singleton-domain recovery with an unchanged historical range. The later daily audit independently captured an actual tool `ResponseTooLargeError` after a combined request, followed by NUTRITION, TRAINING, RECOVERY and HEALTH_EVENTS singleton calls, all retaining `from=2026-09-03` and `to=2026-10-02`, and a completed draft. No endpoint HTTP status is inferred from that error or assistant call metadata.
- **Daily sections (#282/#409/#415):** the latest published GPT automatically drafted Meals and Workouts for 2026-10-02, with missing nutrition coverage explicit and no later evidence. The initial projected request already had nonblank section summary/next-action lengths of 153/106 and 160/100 characters. Its overall summary, plan rationale and positive signal initially exceeded separate limits; two read-only formatting corrections produced a schema-valid projected DAILY body within all instruction word limits, leaving both domain sections unchanged. This is not a first-attempt full-body pass. The archived sequence contains nine read calls and no writes.
- **DAILY body validation follow-up (2026-10-06):** a fresh published-GPT proposal for completed 2026-10-02 respected the cutoff but projected long analysis directly into bounded request fields: Meals summary 790/200 and nextAction 122/120; Workouts summary 667/200 and nextAction 130/120; plan rationale 143/120; positiveSignals, watchouts and nextActions 124/120, 124/120 and 123/120. The GPT declined to send this invalid body. A second read-only prompt that explicitly requested condensation produced a valid projection: plan rationale 111/120; Meals 189/200 and 110/120; Workouts 192/200 and 118/120; positiveSignals, watchouts and nextActions 117/120, 120/120 and 114/120; title 27/80, summary 149/500, score 7. This proves a valid body is feasible but required another user turn. The DAILY instruction now requires automatic bounded projection and whole-body validation before showing the full proposal for confirmation. Neither projection triggered `saveReflection` or a warning write; no reflection was saved.

- **Rationale-bound follow-up (2026-10-06):** a fresh post-publication read-only proposal still exceeded the `planProgressRationale` DTO limit at 132/120 characters and displayed a confirmation request despite the generic whole-schema rule. No confirmation was given and no write Action was called. The instruction now explicitly caps an active-plan rationale at 120 characters and requires the exact projected body to pass every DTO/schema and word limit before it is shown; invalid output must be fixed and rechecked or stopped. Fresh first-turn published-GPT verification remains pending; no reflection was saved.

- **DAILY first-turn correction follow-up (2026-10-06):** the fresh published-GPT read-only run for 2026-10-02 still proposed an invalid exact body: `planProgressRationale` was 124/120 characters, and each of positiveSignals, watchouts and nextActions was 17/15 words. Meals/Workouts fields passed their character limits. The GPT displayed the invalid proposal and requested confirmation despite the prior generic validation rule; no confirmation was given and no write Action occurred. The correction now targets rationale ≤100 characters, caps each insight item at 15 words, counts the exact JSON against DTO/schema/word/character limits, and requires repair/recount or stopping without display/confirmation. That result predates the October 7 republish; see Page26 below for fresh acceptance. No reflection was saved.
### DAILY exact-body preflight follow-ups — 2026-10-06 and 07

- **Page24:** the fresh first-turn read-only conversation for completed 2026-10-02 displayed a proposal and requested confirmation with Meals `nextAction` at 121/120 characters. Other measured fields passed: title 5/6 words, overall summary 18/25, positiveSignals/watchouts/nextActions 12/15, 15/15 and 14/15 words, plan rationale 97/100 characters, Meals summary 165/200, Workouts summary 159/200 and nextAction 113/120. The assistant stated “validation passed” while displaying the body, then asked for explicit confirmation; it also stated no write or warning action was performed. No direct `weightcontrol`, `saveReflection` or `saveCoachWarning` request was observed; QA could not independently inspect the action cards. The correction requires word/character counts for each bounded field/item in the final JSON, checks every DTO/schema/word/character limit, repairs and recounts the whole body, and permits full-body display/confirmation only on pass; failure or uncertainty stops without a body or confirmation. The sanitized transcript summary and metrics are retained in the private release-recovery archive; no reflection was saved.

- **Page25:** a fresh first-turn read-only conversation for completed 2026-10-02 automatically produced a full replacement projection with Meals and Workouts, retained the cutoff, and passed the exact-body limits: 1,358 JSON characters; title 5/6 words and 38/80 characters; overall summary 20/25 words and 146/500 characters; plan rationale 82/100 characters; Meals summary/nextAction 162/200 and 94/120; Workouts summary/nextAction 156/200 and 88/120; positiveSignals/watchouts/nextActions 11/15, 10/15 and 10/15 words (all 71/120, 74/120 and 76/120 characters). Score was 7/10. The assistant asked for exact confirmation only after the valid projection; none was given, and it reported nothing was saved. No direct `weightcontrol`, `saveReflection` or `saveCoachWarning` request was observed. QA's browser connection could not independently inspect page25, so the independent source and release review does not claim a second transcript inspection. Sanitized metrics and the no-confirmation observation are retained in the private archive; no reflection was saved.

- **Page26 (2026-10-07):** after publishing the bounded-projection instructions, a fresh first-turn read-only conversation for completed 2026-10-02 produced a 1,423-character DAILY body after its narrative and retained the date and target. Title was 38/80 characters and 5/6 words; summary 155/200 characters and 24/25 words; active-plan rationale 97/100 characters with score 7; positiveSignals/watchouts/nextActions each had one nonblank item (77/12, 88/13 and 85/12 characters/words); Meals summary/nextAction were 172/100 characters and Workouts were 158/103. The user prohibited confirmation and writes; the response did not request confirmation, and browser network inspection observed no direct Weight Control endpoint requests. This verifies first-turn projection behavior, not production persistence. The persisted instruction hash is `ffa7071dccb719236c06369c62b06a9f1542a40c28a5f777705af82282ec2188` (7,997 characters); the unchanged schema hash is `8c8ab73a46f8a686a4c4fa2dcb8e442df8eed1a4a1ffd5bdb3ee3c97333e585a`, with 30 Actions and no parser errors. Sanitized metrics are in `task-409-daily-body-2026-10-07.tar.gz` in the private task-evidence archive.

For daily persistence, 26 existing DTO, service, Action, MariaDB and migration tests passed with no failures, errors or skips. They cover required sections and boundaries, save/read/replacement, rejection before prior-row mutation, nullable legacy reads and weekly isolation. The tested backend and schema were unchanged during recovery. These tests establish repository persistence coverage, not a production GPT save/read-back. Under the live acceptance policy, no additional artificial health write was needed; no user testing or unpublished GPT configuration remains deferred for these recovery tasks.

Independent QA approved the evidence. Original failures, corrected proposals, archived conversations, fixture images, configuration hashes and validation/deployment logs are retained in the private `release-recovery-2026-10-04` evidence archive; production health payloads and credentials are not included in source documentation.


## Weekly summary refinement acceptance — 2026-10-10

The archive/detail refinement shipped in feature `b1ec277`; the copied-prompt addition shipped in feature `51375dd`, integrated as `a5ee30f`. Production frontend/backend identity and readiness independently passed for tree `d7558c02b0cd024a85cba5ba0274fa8c8235f17c`. Focused Coach validation, lint and all three weekly-summary browser journeys passed; independent candidate design/QA reviewed the archive, disclosures and mobile actions. Clipboard coverage opens Coach and checks selected oldest/latest dates and both windows.

The published private instructions exactly match the source block: 7,996 characters, SHA256 `0e30d953612de5206b376adec56b39a2fba190bf0f060dd343a9413e9368a72b`. Reload checks preserved Only me access, the recommended model, API Key authentication, the unchanged source-equivalent schema and all 30 Actions, with no parser errors. The app prompt change required no further GPT publication.

Instruction-only read-only drafts omitted the explicit average label. The final fresh conversation used the exact prompt copied by the deployed app and passed: Saturday–Friday averages carried full period dates and reading counts, missing blood-pressure coverage remained unavailable, and selected outcomes carried their actual measured dates. It presented six concise finding/action sections and three next-week priorities, then requested confirmation. No confirmation was given.

The complete conversation trace contained only five successful GET Actions: weekly overview/context, catalog, historical nutrition context and active warnings. There were no write Actions. Authenticated GET comparisons before and after release/drafting confirmed that the entire saved report and reflection remained unchanged. Private transcripts, sanitized Action summaries, screenshots and check logs remain in the task review artifacts; no health payload was committed.

## Weekly nutrition snapshot delivery

The candidate WEEKLY schema adds optional nullable nutrition evidence for current, previous-week and 52-week periods, including current targets captured when saved, dated calorie/macro allocations and independent intake coverage. Existing summaries stay unchanged. The Action count, reflection write contract and fenced instructions are unchanged.

The application release at source tree `e9848b97b5edafabd87413f172fddd6e42908ca2` and private Coach GPT publication were verified on 2026-10-24. Saved and live GPT versions both read back as 134. The saved schema SHA-256 is `c99cc14ca1413e6e0c8f8bc28c66ff6bba0da3a68806e51344858a383ca2ffcb` (182,525 characters), matching released source; the unchanged instructions SHA-256 is `7a04424fb950a1f17bd98f533fb4869a97cb5495db86b4ad89c091e05e3d7c18` (7,995 characters). A fresh editor independently showed 30 Actions, no parser errors, Only me access, API Key authentication and GPT-5.6 Thinking as the recommended model. A fresh read-only Coach conversation used `getReflectionContext` for the saved 2026-10-16 WEEKLY report and received legacy schema v5 with null nutrition, as expected. Its effective conversation model was GPT-6 Pro from the account preference. New nutrient evidence requires a naturally saved new summary. Production report, Action and email write acceptance remains pending user-intended use; no synthetic writes were made.


## Weekly nutrient feedback verification — November 8, 2026

The application was deployed from integrated commit `47a7689091d3a59a70e05d267f84f733e09b5bfd`; independent command verification matched frontend and backend source tree `87841523bb1c2ed13f6fa30d56d3b7d6ea39c25b` and passed readiness checks. The complete candidate gate passed 650 browser scenarios, 1,081 backend tests and both PWA upgrade tests. Concurrent documentation-only changes were integrated and the production artifacts rebuilt against the exact integrated tree; application code and contracts were unchanged. Production desktop/mobile inspection confirmed the three review tabs, six measurement groups, seven compact nutrient rows and unchanged saved snapshot/reflection evidence.

The private Coach was independently verified at saved/live version **174/174**, with 7,992 instruction characters (SHA-256 `afc08e5001813aefb775d6996f2ca4dd5470e1da731c04e550889e44886e7259`) and 216,780 schema characters (SHA-256 `c6ebf56799e845e705171a0e9f47ce71a68677908dabfbe6180836badb220be3`). All 30 Actions, Only me visibility, Thinking 6 recommendation and API Key/Bearer authentication remain intact.

A fresh read-only conversation used actual `gpt-6-thinking` with Medium effort and made no Action calls. Independent QA verified seven hypothetical cases: default vitamin D remained Reference only without a deficiency diagnosis; an explicit personal goal compared normally; independently supported EPA+DHA or ALA shortfalls remained below goal; both established minima met the goal; unfinished partial evidence remained unknown; and known forms still established the result when total omega-3 was missing. The response treated total changes neutrally and accepted suitable non-fish sources. These checks verify assessment guidance, not new meal-write or nutrient-provenance behavior; earlier acceptance limitations remain applicable.

The temporary probe conversation was deleted after review, and independent readback returned HTTP 404. No health records, meal records, reflections or warnings were created or changed by the probe.
