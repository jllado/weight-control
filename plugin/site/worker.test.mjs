import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { mkdtempSync, readFileSync, rmSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { after, before, test } from 'node:test';
import { fileURLToPath, pathToFileURL } from 'node:url';

const api = 'https://weightcontrol.devjllado.com/api/chatgpt-actions';
const site = 'https://weight-control.example';
const email = 'coach-owner@example.test';
const identity = { 'oai-authenticated-user-id': 'fixture-owner', 'oai-authenticated-user-email': email };
const env = { CHATGPT_ACTION_TOKEN: 'fixture-only-token', COACH_OWNER_EMAIL: email };
const date = '2026-05-12';
const from = '2026-05-10';
const range = { from, to: date };
const rangeQuery = '?from=' + from + '&to=' + date;
const note = { date, content: 'Synthetic test note', confirmed: true };
const values = {
    quantity: 100, calories: 103, proteinGrams: 12, carbohydrateGrams: 7, fatGrams: 3,
    omega3Milligrams: 5.10, epaDhaMilligrams: 4, alaMilligrams: 1, magnesiumMilligrams: 20,
    vitaminDMicrograms: 2, fiberGrams: 0.47, saltGrams: 0.07, saturatedFatGrams: 1.2
};
const dish = {
    name: 'Synthetic test food', unit: 'GRAM', ...values, reference: values, addToCatalog: false,
    nutrientSource: 'Test fixture', nutrientsEstimated: true, epaDhaSource: 'Test fixture', epaDhaEstimated: true,
    alaSource: 'Test fixture', alaEstimated: true, fiberSource: 'Test fixture', fiberEstimated: true,
    saltSource: 'Test fixture', saltEstimated: true, saturatedFatSource: 'Test fixture', saturatedFatEstimated: true
};
const meal = {
    date, mealType: 'LUNCH', mealTime: '13:45:00', calories: 103, source: 'MANUAL',
    dishes: [dish], nutrientSchemaVersion: 4, confirmed: true
};
const previewId = '9ec35980-90f8-4124-bd81-ad0e5ef65605';
const draft = { date, mealType: 'DINNER', mealTime: '23:30', source: 'MANUAL',
    recipes: [{ name: 'Yogurt bowl', servings: 2, ingredientTotals: [{ ingredientName: 'Cereal', quantity: 60 }] }] };
const preview = { previewId, date, mealType: 'DINNER', mealTime: '23:30:00', durationMinutes: 30,
    foods: [{ name: 'Cereal', quantity: 60, unit: 'GRAM' }], estimatedCalories: 225, assumptions: [], catalogAdditions: [] };
const pendingPreview = { date, mealType: 'DINNER', mealTime: '23:30', estimatedCalories: 225 };
const recoveredPreview = { previewId, ...pendingPreview, mealTime: '23:30:00', durationMinutes: 30, foods: preview.foods, catalogAdditions: [] };
const fasting = { startTime: '2026-05-11T20:30:00+02:00', endTime: '2026-05-12T08:30:00+02:00', confirmed: true };
const constraint = { type: 'OTHER', title: 'Fixture', details: 'Acceptance test', source: 'SELF_REPORTED', startDate: date, active: false, endDate: null, confirmed: true };
const plan = { goal: 'Fixture goal', principles: ['Principle'], priorities: ['Priority'], actions: ['Action'], startDate: date, reviewDate: null, notes: null, confirmed: true };
const weight = { date, weight: 72.5, fatPercentage: 15, muscle: 51, confirmed: true };
const sleep = {
    sleepDate: date, bedtimeStart: '2026-05-11T23:00:00+02:00', bedtimeEnd: '2026-05-12T07:00:00+02:00',
    totalSleepDuration: 27000, deepSleepDuration: 5400, remSleepDuration: 5400, lightSleepDuration: 16200,
    awakeTime: 1800, averageHeartRate: 52, averageHrv: 70, confirmed: true
};
const section = { summary: 'Synthetic observation', nextAction: 'Synthetic action' };
const draftValidation = { status: 'REQUIRED_BEFORE_PROPOSAL', instruction: 'Call getReflectionContext again with the complete draft before showing a proposal.' };
const review = { reviewedDate: date, reviews: [], newWarnings: [] };
const daily = {
    title: 'Fixture', summary: 'Synthetic reflection', positiveSignals: ['Signal'], watchouts: ['Watchout'],
    nextActions: ['Action'], meals: section, workouts: section, warningReview: review, confirmed: true
};
const weekly = {
    title: 'Fixture', summary: 'Synthetic weekly reflection', bodyComposition: section, bloodPressure: section,
    routines: section, nutrition: section, trainingRecovery: section, goalProgress: section,
    nextWeekActions: ['Action'], warningReview: review, confirmed: true
};
const warning = {
    id: 42, resolve: {
        version: 2, reviewedDate: date, rationale: 'The synthetic goal is met.',
        metricsReview: {
            windowDays: 7, windowEnd: date, todayComplete: true, shortStatus: 'Target met.',
            metrics: [{ key: 'sleep', label: 'Sleep', source: 'RECOVERY', aggregation: 'SUM',
                unit: 'seconds', value: 160000, minimum: 151200, coveredDays: 7, goalBasis: 'Fixture goal' }]
        }
    }
};

// Keep explicit examples independent of the OpenAPI-to-MCP compiler. The last column is precisely the JSON body.
const operations = [
    ['getCoachCatalog', 'GET', '/coach/catalog'],
    ['getHealthContext', 'GET', '/coach/context' + rangeQuery + '&domains=RECORDS%2CFOODS&recordsPage=0&foodQuery=tea+%26+milk&recordsPageSize=5',
        { ...range, domains: ['RECORDS', 'FOODS'], recordsPage: 0, foodQuery: 'tea & milk', recordsPageSize: 5 }],
    ['listProgressPhotos', 'GET', '/coach/progress-photos'],
    ['getProgressPhotoFiles', 'GET', '/coach/progress-photos/29/files?sides=FRONT%2CLEFT', { photoSetId: 29, sides: ['FRONT', 'LEFT'] }],
    ['createCoachNote', 'POST', '/coach/coach-notes', {}, note],
    ['getMeals', 'POST', '/coach/meals/review', {}, { ...range, requestKey: previewId }],
    ['createMeal', 'POST', '/coach/meals?previewId=' + previewId, { previewId }, { confirmed: true }],
    ['updateMeal', 'PUT', '/coach/meals/11', { id: 11 }, meal],
    ['deleteMeal', 'POST', '/coach/meals/11/delete', { id: 11 }, { confirmed: true }],
    ['getFastingPeriods', 'GET', '/coach/fasting-periods' + rangeQuery, range],
    ['createFastingPeriod', 'POST', '/coach/fasting-periods', {}, fasting],
    ['updateFastingPeriod', 'PUT', '/coach/fasting-periods/5', { id: 5 }, fasting],
    ['deleteFastingPeriod', 'POST', '/coach/fasting-periods/5/delete', { id: 5 }, { confirmed: true }],
    ['getHealthConstraints', 'GET', '/coach/health-constraints'],
    ['createHealthConstraint', 'POST', '/coach/health-constraints', {}, constraint],
    ['updateHealthConstraint', 'PUT', '/coach/health-constraints/5', { id: 5 }, constraint],
    ['getActivePlan', 'GET', '/coach/active-plan?target=WORKOUT&exerciseQuery=chest+press', { target: 'WORKOUT', exerciseQuery: 'chest press' }],
    ['updateActivePlan', 'PUT', '/coach/active-plan?target=COACHING', { target: 'COACHING' }, plan],
    ['getWorkoutAssessmentContext', 'GET', '/coach/workouts/' + date + '/assessment-context', { workoutDate: date }],
    ['getRatingRules', 'GET', '/coach/rating-rules'],
    ['getHealthEntries', 'GET', '/coach/health-entries/WEIGHT' + rangeQuery, { entryType: 'WEIGHT', ...range }],
    ['createHealthEntry', 'POST', '/coach/health-entries/WEIGHT', { entryType: 'WEIGHT' }, weight],
    ['updateHealthEntry', 'PUT', '/coach/health-entries/WEIGHT/9', { entryType: 'WEIGHT', id: 9 }, weight],
    ['createSleep', 'POST', '/coach/sleeps', {}, sleep],
    ['updateSleep', 'PUT', '/coach/sleeps/7', { id: 7 }, sleep],
    ['getReflectionOverview', 'GET', '/reflections/overview?target=WEEKLY', { target: 'WEEKLY' }],
    ['getReflectionContext', 'POST', '/reflections/' + date + '/context?target=DAILY', { date }, {}],
    ['saveReflection', 'POST', '/reflections/' + date + '?target=DAILY', { date, target: 'DAILY' }, daily],
    ['getCoachWarnings', 'GET', '/coach/warnings?view=REVISIONS&id=42&page=0', { view: 'REVISIONS', id: 42, page: 0 }],
    ['saveCoachWarning', 'POST', '/coach/warnings', {}, warning]
];

let directory, worker;
before(async () => {
    directory = mkdtempSync(join(tmpdir(), 'weight-control-coach-test-'));
    const bundle = join(directory, 'worker.mjs');
    execFileSync(process.execPath, [fileURLToPath(new URL('build.mjs', import.meta.url)), '--output', bundle]);
    worker = (await import(pathToFileURL(bundle))).default;
});
after(() => rmSync(directory, { recursive: true, force: true }));

function post(method, params, headers = identity, environment = env) {
    return worker.fetch(new Request(site + '/mcp', {
        method: 'POST', headers: { 'content-type': 'application/json', ...headers },
        body: JSON.stringify({ jsonrpc: '2.0', id: 1, method, params })
    }), environment);
}

async function rpc(method, params) {
    const response = await post(method, params);
    assert.equal(response.status, 200);
    return response.json();
}

async function tool(name, args) {
    const message = await rpc('tools/call', { name, arguments: args });
    assert.ok(message.result, JSON.stringify(message.error));
    return message.result;
}

test('the installed server advertises the coaching instructions and all 30 operations', async () => {
    const { result } = await rpc('server/discover');
    const guide = readFileSync(new URL('../../docs/coach/coach-gpt.md', import.meta.url), 'utf8');
    const canonical = guide.match(/^## Instructions\r?\n\s*```text\r?\n([\s\S]+?)\r?\n```/m)[1];
    assert.ok(result.instructions.includes(canonical), 'The hosted skill must include the current Coach instructions.');
    const routineQuestion = 'How did your usual routine feel this week: manageable, a stretch, or too much?';
    const [starter, weeklyGate, firstReply, weeklyAlternatives] = canonical.split('\n');
    assert.ok(starter.startsWith('"Start my coaching session"'));
    assert.match(weeklyGate, /WEEKLY drafts incl past:if needed BEFORE draft\/summary, plain chat ONLY verbatim;STOP/);
    assert.equal(firstReply, routineQuestion);
    assert.match(weeklyAlternatives, /chose\+took lighter week→instead ask what they missed and what felt good to return to/);
    assert.match(weeklyAlternatives, /Skip answered;await free text\/skip→Routines/);
    assert.match(weeklyAlternatives, /No widgets\/defaults\/numeric guesses;user decides;gaps\/strain\/intent≠rest;no schedules\/reminders\/plan edits/);
    const [opening, hostedGate] = result.instructions.split('\n## ').slice(0, 2);
    assert.ok(opening.endsWith('Respond directly to a specific request.\n'));
    assert.ok(hostedGate.startsWith('Before drafting a WEEKLY reflection'));
    assert.ok(hostedGate.split('\n').includes(routineQuestion));
    assert.ok(hostedGate.split('\n').includes('What did you miss about your usual routine, and what felt good to return to?'));
    assert.match(hostedGate, /your entire next message is one plain-text chat question\. Stop there and wait/);
    assert.match(hostedGate, /build a form or preselect an answer/);
    assert.match(canonical, /^Both:.*dated plan.*week\+prior14d≤cutoff/m);
    assert.match(result.instructions, /Offer to save after validation succeeds/);
    assert.match(result.instructions, /Keep tool arguments, schemas and validation steps private/);
    assert.match(result.instructions, /After one confirmation, call `saveReflection` with the validated values/);
    assert.ok(canonical.includes('edit:full GET+v4'));
    assert.ok(canonical.includes('meal EDIT marker400→top-level nutrientSchemaVersion:4+same body'));
    assert.ok(canonical.includes('confirm full updateActivePlan(saunaSchemaVersion=1)'));
    assert.match(canonical, /Pain\+training\/reflections:dated HEALTH_EVENTS\.workoutTiming→say logged order incl between/);
    assert.match(canonical, /backdated\/untimed=unknown\/session;no onset\/cause\/timing ask/);
    assert.match(result.instructions, /For a backdated check-in, the original logging time is known, but its order on the reported day is unknown/);
    assert.match(canonical, /^Sleep:asleep≥21600s\(6h\),bed≥25200s\(7h\);raw<min=miss;asleep≠7h;draft\/post-save:raw,no lookup;else RECOVERY\(date\);/m);
    const dailyMood = canonical.split('\n').find(line => line.startsWith('DAILY mood:'));
    assert.ok(dailyMood.includes('no forced/unrelated notes'));
    assert.ok(canonical.includes('null/missing=unknown≠0'));
    assert.match(canonical, /Consent\/cancel\+lost ID→getMeals\(pendingPreview\)/);
    assert.match(canonical, /Uncertain save\+lost ID→read saved date,report only/);
    assert.match(canonical, /Known ID→keyed read before same-ID retry/);
    assert.match(result.instructions, /Even if the date has no match, do not use a pending preview or submit another save under the earlier consent/);
    assert.deepEqual(result.capabilities.tools, {});
    const { result: { tools } } = await rpc('tools/list');
    assert.equal(tools.length, 30);
    assert.deepEqual(tools.map(t => t.name).sort(), operations.map(([name]) => name).sort());
    for (const [name, method] of operations) {
        const definition = tools.find(t => t.name === name);
        assert.equal(definition.annotations.readOnlyHint, method === 'GET' || name === 'getReflectionContext', name);
        if (name === 'getMeals') assert.equal(definition.annotations.destructiveHint, true);
        if (name === 'getReflectionContext') assert.equal(definition.annotations.destructiveHint, false);
        assert.equal(definition.inputSchema.type, 'object', name);
        assert.doesNotMatch(JSON.stringify(definition.inputSchema), /#\/components\//, name);
    }
});

for (const [name, method, path, params, body] of operations.filter(([name]) => name !== 'getProgressPhotoFiles')) {
    test(name + ' forwards the contracted method, route, and body', async t => {
        let request;
        const response = { getMeals: [], createMeal: { id: 1 }, getHealthContext: { data: { FOODS: { foods: [] } } } }[name] ?? { fixture: name };
        t.mock.method(globalThis, 'fetch', async (url, init) => {
            request = new Request(url, init);
            return Response.json(response);
        });
        const result = await tool(name, { ...params, ...body });
        assert.equal(result.isError, false, result.content[0].text);
        assert.deepEqual(JSON.parse(result.content[0].text), response);
        const actual = new URL(request.url), expected = new URL(api + path);
        actual.searchParams.sort();
        expected.searchParams.sort();
        assert.equal(actual.href, expected.href);
        assert.equal(request.method, method);
        assert.equal(request.headers.get('authorization'), 'Bearer ' + env.CHATGPT_ACTION_TOKEN);
        assert.equal(request.headers.get('oai-authenticated-user-email'), null);
        assert.equal(request.headers.get('oai-authenticated-user-id'), null);
        assert.equal(request.redirect, 'manual');
        if (body) assert.deepEqual(await request.json(), body);
        else assert.equal(request.body, null);
    });
}

test('the weekly reflection branch strips the routing fields from its saved payload', async t => {
    let body;
    t.mock.method(globalThis, 'fetch', async (url, init) => {
        assert.equal(String(url), api + '/reflections/' + date + '?target=WEEKLY');
        body = JSON.parse(init.body);
        return Response.json({ saved: true });
    });
    const result = await tool('saveReflection', { date, target: 'WEEKLY', ...weekly });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(body, weekly);
});

test('private records require the configured owner, a Sites identity and the backend credential', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({}));
    const params = { name: 'getCoachCatalog', arguments: {} };
    for (const headers of [{}, { ...identity, origin: 'https://unrelated.example' },
        { ...identity, 'oai-authenticated-user-email': 'other@example.test' },
        { 'oai-authenticated-user-email': email }, { 'oai-authenticated-user-id': 'fixture-owner' }]) {
        assert.equal((await post('tools/call', params, headers)).status, 403);
    }
    for (const key of Object.keys(env)) {
        const missing = { ...env };
        delete missing[key];
        const response = await post('tools/call', params, identity, missing);
        if (response.ok) assert.equal((await response.json()).result?.isError, true, key);
    }
    assert.equal(upstream.mock.callCount(), 0);
});

test('meal preparation forwards the corrected aggregate once and saves only the confirmed preview ID', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', async (url, init) => {
        const body = JSON.parse(init.body);
        assert.equal(init.method, 'POST');
        if (String(url).endsWith('/coach/meals/review')) {
            if (body.draft) {
                assert.deepEqual(body, { draft });
                return Response.json(preview);
            }
            if (body.discardPreviewId) {
                assert.deepEqual(body, { discardPreviewId: previewId });
                return Response.json({ discarded: true });
            }
            assert.deepEqual(body, { ...range, requestKey: previewId });
            return Response.json([{ id: 52, date, mealTime: '23:30:00', dishes: preview.foods }]);
        }
        assert.equal(String(url), api + '/coach/meals?previewId=' + previewId);
        assert.deepEqual(body, { confirmed: true });
        return Response.json({ id: 52 });
    });
    const prepared = await tool('getMeals', { draft });
    assert.equal(prepared.isError, false, prepared.content[0].text);
    assert.deepEqual(JSON.parse(prepared.content[0].text), preview);
    assert.equal((await tool('createMeal', { previewId, confirmed: false })).isError, true);
    assert.equal(upstream.mock.callCount(), 1);
    assert.deepEqual(JSON.parse((await tool('createMeal', { previewId, confirmed: true })).content[0].text), { id: 52 });
    const read = await tool('getMeals', { ...range, requestKey: previewId });
    assert.deepEqual(JSON.parse(read.content[0].text)[0].dishes, preview.foods);
    const discarded = await tool('getMeals', { discardPreviewId: previewId });
    assert.deepEqual(JSON.parse(discarded.content[0].text), { discarded: true });
});

test('recovery uses the four displayed values and its returned ID for confirmation, readback or discard', async t => {
    const reviewed = { id: 52, date, mealTime: '23:30:00', dishes: preview.foods };
    const upstream = t.mock.method(globalThis, 'fetch', (url, init) => {
        assert.equal(init.method, 'POST');
        const body = JSON.parse(init.body);
        if (String(url).endsWith('/coach/meals/review')) {
            if (body.pendingPreview) {
                assert.deepEqual(body, { pendingPreview });
                return Response.json(recoveredPreview);
            }
            if (body.discardPreviewId) {
                assert.deepEqual(body, { discardPreviewId: previewId });
                return Response.json({ discarded: true });
            }
            assert.deepEqual(body, { ...range, requestKey: previewId });
            return Response.json([reviewed]);
        }
        assert.equal(String(url), api + '/coach/meals?previewId=' + previewId);
        assert.deepEqual(body, { confirmed: true });
        return Response.json({ id: reviewed.id });
    });
    for (const action of ['confirm', 'discard']) {
        const result = await tool('getMeals', { pendingPreview });
        assert.equal(result.isError, false);
        const found = JSON.parse(result.content[0].text);
        assert.deepEqual(found, recoveredPreview);
        if (action === 'discard') {
            const discarded = await tool('getMeals', { discardPreviewId: found.previewId });
            assert.deepEqual(JSON.parse(discarded.content[0].text), { discarded: true });
        } else {
            const saved = await tool('createMeal', { previewId: found.previewId, confirmed: true });
            assert.deepEqual(JSON.parse(saved.content[0].text), { id: reviewed.id });
            const receipt = await tool('getMeals', { ...range, requestKey: found.previewId });
            assert.deepEqual(JSON.parse(receipt.content[0].text), [reviewed]);
        }
    }
    assert.equal(upstream.mock.callCount(), 5);
});

test('an absent or ambiguous pending preview stops at lookup', async t => {
    const upstream = t.mock.method(globalThis, 'fetch');
    const failures = [
        [404, 'No pending preview matches.'],
        [409, 'Multiple pending meal previews match these details.'],
        [409, 'An indistinguishable meal has already been saved.']
    ];
    for (const [status, message] of failures) {
        upstream.mock.mockImplementation(() => Response.json({ message }, { status }));
        const result = await tool('getMeals', { pendingPreview });
        assert.equal(result.isError, true);
        assert.ok(result.content[0].text.includes(String(status)));
        assert.ok(result.content[0].text.includes(message));
        assert.ok(!result.content[0].text.includes(previewId));
    }
    assert.equal(upstream.mock.callCount(), failures.length);
});

test('recipe nutrition forwards ingredient details for matching against the saved recipe', async t => {
    const nutrition = { name: 'Cereal', catalogName: 'Cereal', unit: 'GRAM', quantity: 60, fruit: false,
        addToCatalog: false, reference: { alaMilligrams: 12 }, alaSource: 'Fixture label', alaEstimated: false };
    const corrected = structuredClone(draft);
    corrected.recipes[0].ingredientTotals[0].nutrition = nutrition;
    const upstream = t.mock.method(globalThis, 'fetch', (_url, init) => {
        assert.deepEqual(JSON.parse(init.body), { draft: corrected });
        return Response.json(preview);
    });
    const result = await tool('getMeals', { draft: corrected });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(JSON.parse(result.content[0].text), preview);

    nutrition.quantity = 40;
    upstream.mock.mockImplementation((_url, init) => {
        assert.deepEqual(JSON.parse(init.body), { draft: corrected });
        return Response.json({ message: 'Cereal: ingredient quantity must match the total across all selected servings' }, { status: 400 });
    });
    const rejected = await tool('getMeals', { draft: corrected });
    assert.equal(rejected.isError, true);
    assert.match(rejected.content[0].text, /400.*Cereal: ingredient quantity must match/);
    assert.equal(upstream.mock.callCount(), 2);
});

test('food lookup identifies only missing reference fields and preserves the original catalog data', async t => {
    const bread = { name: 'Rustic bread', unit: 'GRAM', quantity: 300, reference: { ...values, quantity: 200,
        omega3Milligrams: 126, epaDhaMilligrams: null, alaMilligrams: null, vitaminDMicrograms: 0 } };
    const context = { data: { FOODS: { foods: [bread, dish], query: 'bread', preview: false, hasMore: false } } };
    t.mock.method(globalThis, 'fetch', () => Response.json(context));
    const args = { ...range, domains: ['FOODS'], foodQuery: 'bread' };
    const result = await tool('getHealthContext', args);
    assert.deepEqual(JSON.parse(result.content[0].text), context);
    assert.deepEqual(JSON.parse(result.content[1].text).gaps, [
        { catalogName: 'Rustic bread', unit: 'GRAM', referenceQuantity: 200, missing: ['epaDhaMilligrams', 'alaMilligrams'] }
    ]);
    context.data.FOODS.foods = [dish];
    assert.equal((await tool('getHealthContext', args)).content.length, 1);
});

test('a meal draft can fill a catalog gap after rejection without losing corrected portions or duration', async t => {
    const lunch = { date, mealType: 'LUNCH', mealTime: '13:00', durationMinutes: 120, source: 'MANUAL',
        foods: [{ catalogName: 'Rustic bread', quantity: 300 }] };
    const gap = 'Rustic bread: missing reference.alaMilligrams, alaSource, alaEstimated for 100 GRAM';
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({ message: gap }, { status: 400 }));
    const rejected = await tool('getMeals', { draft: lunch });
    assert.equal(rejected.isError, true);
    assert.ok(rejected.content[0].text.includes(gap));
    const conflict = await tool('getMeals', { pendingPreview });
    assert.equal(conflict.content[0].text, 'Weight Control returned HTTP 400. ' + gap);
    assert.notEqual(rejected.content[0].text, conflict.content[0].text);
    assert.equal(upstream.mock.callCount(), 2);

    const patch = { reference: { alaMilligrams: 35 }, alaEstimated: true,
        alaSource: 'Model estimate based on plain wheat bread per 100 g, approximate, unverified' };
    const corrected = { ...lunch, foods: [{ ...lunch.foods[0], ...patch }] };
    const validated = { ...preview, mealType: 'LUNCH', mealTime: '13:00:00', durationMinutes: 120,
        foods: [{ name: 'Rustic bread', quantity: 300, unit: 'GRAM' }], estimatedCalories: 750 };
    upstream.mock.mockImplementation((url, init) => {
        assert.equal(url.toString(), api + '/coach/meals/review');
        assert.deepEqual(JSON.parse(init.body), { draft: corrected });
        return Response.json(validated);
    });
    const result = await tool('getMeals', { draft: corrected });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(JSON.parse(result.content[0].text), validated);
    assert.equal(upstream.mock.callCount(), 3);
});

test('meal review distinguishes a validated preview, discard acknowledgment, and list', async t => {
    const upstream = t.mock.method(globalThis, 'fetch');
    for (const [request, invalid] of [
        [{ draft }, []], [{ draft }, { ...preview, previewId: 'invented' }],
        [{ pendingPreview }, []], [{ pendingPreview }, preview], [{ pendingPreview }, { ...recoveredPreview, previewId: 'invented' }],
        [{ pendingPreview }, { ...recoveredPreview, foods: [{ name: 'Cereal', quantity: 60 }] }],
        [{ pendingPreview }, { ...recoveredPreview, estimatedCalories: 224 }], [{ pendingPreview }, { ...recoveredPreview, mealTime: '23:30:01' }],
        [{ pendingPreview }, { ...recoveredPreview, date: from }], [{ pendingPreview }, { ...recoveredPreview, mealType: 'LUNCH' }],
        [{ pendingPreview }, { ...recoveredPreview, catalogAdditions: null }], [{ draft }, recoveredPreview],
        [{ draft }, { ...preview, foods: [] }], [{ draft }, { ...preview, foods: [{ name: 'Cereal', quantity: 0, unit: 'GRAM' }] }],
        [{ draft }, { ...preview, estimatedCalories: null }], [{ discardPreviewId: previewId }, { discarded: 'false' }],
        [{ discardPreviewId: previewId }, []], [range, preview], [{ ...range, requestKey: previewId }, { discarded: true }]
    ]) {
        upstream.mock.mockImplementation(() => Response.json(invalid));
        assert.equal((await tool('getMeals', request)).isError, true);
    }
    upstream.mock.mockImplementation(() => Response.json([]));
    assert.equal((await tool('getMeals', range)).isError, false);
    upstream.mock.mockImplementation(() => Response.json({ discarded: false }));
    assert.deepEqual(JSON.parse((await tool('getMeals', { discardPreviewId: previewId })).content[0].text), { discarded: false });
});

test('meal preparation accepts exact catalog foods, supported reference gaps, and complete new foods', async t => {
    const food = { name: 'New fixture food', unit: 'GRAM', quantity: 60, reference: values, fruit: false, addToCatalog: true };
    for (const [key, value] of Object.entries(dish)) {
        if (key.endsWith('Source') || key.endsWith('Estimated')) food[key] = value;
    }
    const foods = [{ catalogName: 'Rice', quantity: 100 }, { catalogName: 'Apple', quantity: 95,
        reference: { fiberGrams: 1.75 }, fiberSource: 'Fruit reference fixture', fiberEstimated: true }, food];
    const prepared = { ...preview, foods: foods.map(({ catalogName, name, quantity }) => ({ name: catalogName ?? name, quantity, unit: 'GRAM' })), catalogAdditions: [food.name] };
    t.mock.method(globalThis, 'fetch', async (url, init) => {
        assert.deepEqual(JSON.parse(init.body).draft.foods, foods);
        return Response.json(prepared);
    });
    const result = await tool('getMeals', { draft: { date, mealType: 'DINNER', mealTime: '23:30', source: 'MANUAL', foods } });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(JSON.parse(result.content[0].text), prepared);
});

test('meal discovery accepts decimal fractions while the Worker enforces their precision', async t => {
    const { result: { tools } } = await rpc('tools/list');
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({}));
    for (const name of ['getMeals', 'updateMeal']) {
        const schema = tools.find(tool => tool.name === name).inputSchema;
        assert.doesNotMatch(JSON.stringify(schema), /"multipleOf":0\./);
    }
    for (const reference of [{ fiberGrams: 0.471 }, { omega3Milligrams: 5.101 }, { quantity: 12.3456 }]) {
        const prepared = await tool('getMeals', { draft: { ...draft, foods: [{ catalogName: 'Rice', quantity: 10, reference }] } });
        assert.equal(prepared.isError, true);
        const changedDish = 'fiberGrams' in reference ? { ...dish, fiberGrams: reference.fiberGrams } : { ...dish, reference: { ...values, ...reference } };
        const edited = await tool('updateMeal', { id: 11, ...meal, dishes: [changedDish] });
        assert.equal(edited.isError, true);
        assert.match(edited.content[0].text, /multipleOf/);
    }
    assert.equal(upstream.mock.callCount(), 0);
});

test('invalid identifiers, obsolete meal payloads and missing consent are rejected before forwarding', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({}));
    for (const [name, args] of [
        ['getProgressPhotoFiles', { photoSetId: 0, sides: ['FRONT'] }],
        ['getHealthEntries', { entryType: 'OTHER_ACCOUNT' }],
        ['createMeal', { confirmed: true }], ['createMeal', { previewId, confirmed: false }], ['createMeal', { previewId, ...meal }],
        ['getMeals', {}], ['getMeals', { from }], ['getMeals', { to: date }], ['getMeals', { requestKey: previewId }],
        ['getMeals', { pendingPreview: { date, mealType: 'DINNER', mealTime: '23:30' } }],
        ['getMeals', { pendingPreview: { ...pendingPreview, newest: true } }], ['getMeals', { pendingPreview: { ...pendingPreview, mealTime: '25:05' } }],
        ['getMeals', { ...range, pendingPreview }], ['getMeals', { requestKey: previewId, pendingPreview }],
        ['getMeals', { draft, pendingPreview }], ['getMeals', { pendingPreview, discardPreviewId: previewId }],
        ['getMeals', { ...range, draft }], ['getMeals', { ...range, discardPreviewId: previewId }],
        ['getMeals', { from, draft }], ['getMeals', { draft, requestKey: previewId }],
        ['getMeals', { draft, discardPreviewId: previewId }], ['getMeals', { requestKey: previewId, discardPreviewId: previewId }],
        ['getMeals', { draft: { ...draft, recipes: [] } }],
        ...[{ addToCatalog: true }, { unknownIngredientField: 'Cereal' }].map(nutrition => ['getMeals', {
            draft: { ...draft, recipes: [{ name: 'Yogurt bowl', servings: 2, ingredientTotals: [{ ingredientName: 'Cereal', nutrition }] }] }
        }]),
        ['getMeals', { draft: { ...draft, foods: [{ name: 'New food', quantity: 50 }] } }],
        ['createMeal', { ...meal, dishes: [{ ...dish, saltGrams: null }] }],
        ['deleteMeal', { id: 5, confirmed: false }],
        ['getReflectionContext', { date, draft: weekly }],
        ['saveReflection', { ...weekly, date }],
        ['saveReflection', { ...daily, date, confirmed: undefined }]
    ]) {
        assert.equal((await tool(name, args)).isError, true, name);
    }
    assert.ok((await rpc('tools/call', { name: '__proto__', arguments: {} })).error);
    assert.equal(upstream.mock.callCount(), 0);
});

test('stale edits and unknown save outcomes return errors without automatic retry', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({ message: 'Stale edit' }, { status: 409 }));
    const stale = await tool('updateHealthEntry', { ...weight, id: 9, entryType: 'WEIGHT' });
    assert.equal(stale.isError, true);
    assert.match(stale.content[0].text, /409/);
    upstream.mock.mockImplementation(() => { throw new Error('connection lost'); });
    assert.equal((await tool('createCoachNote', note)).isError, true);
    assert.equal(upstream.mock.callCount(), 2);
});


test('selected photo sides return labeled image content and keep signed URLs and credentials private', async t => {
    const origin = new URL(api).origin;
    const paths = ['front-fixture-token', 'left-fixture-token'].map(token => '/api/chatgpt-files/progress-photos/' + token);
    const sent = [];
    t.mock.method(globalThis, 'fetch', async (url, init) => {
        const request = new Request(url, init);
        sent.push(request);
        if (sent.length === 1) return Response.json({ openaiFileResponse: paths.map(path => origin + path) });
        const side = paths.indexOf(new URL(request.url).pathname);
        return new Response(new Uint8Array([42, side]), { headers: { 'Content-Type': 'image/jpeg' } });
    });
    const result = await tool('getProgressPhotoFiles', { photoSetId: 29, sides: ['FRONT', 'LEFT'] });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(sent.map(request => request.url), [
        api + '/coach/progress-photos/29/files?sides=FRONT%2CLEFT', ...paths.map(path => origin + path)
    ]);
    assert.equal(sent[0].headers.get('authorization'), 'Bearer ' + env.CHATGPT_ACTION_TOKEN);
    for (const request of sent.slice(1)) {
        assert.equal(request.headers.get('authorization'), null);
        assert.equal(request.redirect, 'manual');
    }
    assert.deepEqual(result.content.filter(block => block.type === 'image').map(({ mimeType, data }) => [mimeType, data]),
        [['image/jpeg', 'KgA='], ['image/jpeg', 'KgE=']]);
    const labels = result.content.filter(block => block.type === 'text').map(block => block.text).join(' ');
    assert.match(labels, /front/i);
    assert.match(labels, /left/i);
    assert.doesNotMatch(JSON.stringify(result), /fixture-token/);
});

test('photo URLs outside the Weight Control signed-file route are never fetched or returned', async t => {
    for (const url of ['https://other.example/api/chatgpt-files/progress-photos/secret', new URL('/elsewhere/secret', api).href]) {
        const upstream = t.mock.method(globalThis, 'fetch', async () => Response.json({ openaiFileResponse: [url] }));
        const result = await tool('getProgressPhotoFiles', { photoSetId: 29, sides: ['FRONT'] });
        assert.equal(result.isError, true);
        assert.doesNotMatch(JSON.stringify(result), /secret/);
        assert.equal(upstream.mock.callCount(), 1);
        upstream.mock.restore();
    }
});

test('an unexpected successful HTML page cannot confirm a save', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => new Response('<html>Login</html>', {
        headers: { 'content-type': 'text/html' }
    }));
    const result = await tool('createCoachNote', note);
    assert.equal(result.isError, true);
    assert.equal(upstream.mock.callCount(), 1);
});

test('an explicitly retried warning creation passes the original request key and content', async t => {
    const create = {
        requestKey: 'dd9cff47-90d8-4179-8fa4-47935cfe035a',
        type: 'RECOVERY_STRAIN',
        content: {
            explanation: 'Synthetic explanation.', evidence: 'Synthetic evidence.', action: 'Synthetic action.',
            reviewedDate: date, metricsReview: warning.resolve.metricsReview
        }
    };
    const requests = [];
    t.mock.method(globalThis, 'fetch', async (url, init) => {
        requests.push(JSON.parse(init.body));
        if (requests.length === 1) throw new Error('response lost');
        return Response.json({ id: 42 });
    });
    assert.equal((await tool('saveCoachWarning', { create })).isError, true);
    const retry = await tool('saveCoachWarning', { create });
    assert.equal(retry.isError, false, retry.content[0].text);
    assert.deepEqual(requests, [{ create }, { create }]);
});

test('an expected empty read can succeed while an empty write result cannot confirm persistence', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => new Response(null, { status: 204 }));
    const emptyPlan = await tool('getActivePlan', { target: 'COACHING' });
    assert.equal(emptyPlan.isError, false);
    assert.equal(JSON.parse(emptyPlan.content[0].text), null);
    for (const status of [200, 204]) {
        upstream.mock.mockImplementation(() => new Response(null, { status }));
        const saved = await tool('createCoachNote', note);
        assert.equal(saved.isError, true, 'HTTP ' + status);
    }
    assert.equal(upstream.mock.callCount(), 3);
});

test('backend validation and conflict messages are actionable and omit server internals', async t => {
    for (const status of [400, 409]) {
        const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({
            message: 'Read the current entry before editing it.', stackTrace: 'Private implementation details'
        }, { status }));
        const result = await tool('updateHealthEntry', { ...weight, id: 9, entryType: 'WEIGHT' });
        assert.equal(result.isError, true);
        assert.match(result.content[0].text, /Read the current entry/);
        assert.doesNotMatch(result.content[0].text, /Private implementation details/);
        upstream.mock.restore();
    }
});

test('HEALTH_EVENTS preserves per-session logging order and unknown comparisons on its read route', async t => {
    const instant = time => date + 'T' + time + ':00Z';
    const session = (sessionReference, startTime, endTime, relation) => ({ sessionReference, startTime, endTime, relation });
    const episodes = [
        { date, loggedAt: instant('13:15'), backdated: false, workoutTiming: [
            session('morning', instant('08:00'), instant('09:00'), 'AFTER'),
            session('afternoon', instant('16:00'), instant('17:00'), 'BEFORE'),
            session('untimed', null, instant('18:00'), 'UNKNOWN')
        ] },
        { date, loggedAt: '2026-05-11T22:10:00Z', backdated: false, workoutTiming: [
            session('overnight', '2026-05-11T21:55:00Z', '2026-05-11T22:20:00Z', 'DURING')
        ] },
        { date, loggedAt: '2026-05-13T11:00:00Z', backdated: true, workoutTiming: [
            session('morning', instant('08:00'), instant('09:00'), 'UNKNOWN')
        ] },
        { date: from, loggedAt: from + 'T11:00:00Z', backdated: false, workoutTiming: [] }
    ];
    const context = { data: { HEALTH_EVENTS: { sicknesses: [], backPainEpisodes: episodes } } };
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json(context));
    const result = await tool('getHealthContext', { ...range, domains: ['HEALTH_EVENTS'] });
    assert.equal(result.isError, false, result.content[0].text);
    assert.deepEqual(JSON.parse(result.content[0].text), context);
    assert.equal(upstream.mock.callCount(), 1);
    const [url, options] = upstream.mock.calls[0].arguments;
    assert.equal(options.method, 'GET');
    assert.equal(url.pathname, '/api/chatgpt-actions/coach/context');
    assert.equal(url.searchParams.get('from'), from);
    assert.equal(url.searchParams.get('to'), date);
    assert.equal(url.searchParams.get('domains'), 'HEALTH_EVENTS');
});

test('daily assessment preserves the owner’s planning dates, credited targets and missing evidence', async t => {
    const workoutDate = '2026-11-27';
    const assessment = { goalAlignmentScore: 10, estimatedTrainingDemandScore: 4, goalSnapshot: 'Recorded goal' };
    const base = { currentAssessment: assessment, weeklyPlan: { startDate: '2026-10-05', reviewDate: '2026-12-07' } };
    const planningWeek = { startDate: '2026-11-21', endDate: workoutDate, creditedSessions: [
        { scheduledDate: '2026-11-23', recordedDate: workoutDate, position: 1, name: 'Walking', completionPercent: 100 }
    ] };
    const upstream = t.mock.method(globalThis, 'fetch');
    for (const context of [{ ...base, planningWeek }, { ...base, planningWeek: { ...planningWeek, creditedSessions: [] } }, base]) {
        upstream.mock.mockImplementation(url => {
            assert.equal(String(url), api + '/coach/workouts/' + workoutDate + '/assessment-context');
            return Response.json(context);
        });
        const result = await tool('getWorkoutAssessmentContext', { workoutDate });
        assert.equal(result.isError, false);
        assert.deepEqual(JSON.parse(result.content[0].text), context);
    }
});

test('a free-text routine check-in uses the existing confirmed weekly reflection and its readback', async t => {
    const routines = { summary: 'The evenings felt full, but I enjoyed my walks.', nextAction: 'Keep the evening walk I look forward to.' };
    const draft = { ...weekly, routines };
    const endpoint = api + '/reflections/' + date;
    const upstream = t.mock.method(globalThis, 'fetch', async (url, init) => {
        if (String(url) === endpoint + '/context?target=WEEKLY') {
            assert.equal(init.method, 'POST');
            assert.deepEqual(JSON.parse(init.body), {});
            return Response.json({ existingReflection: draft });
        }
        assert.equal(init.method, 'POST');
        assert.equal(String(url), endpoint + '?target=WEEKLY');
        assert.deepEqual(JSON.parse(init.body), draft);
        return Response.json({ ...draft, fridayDate: date });
    });
    const args = { ...draft, target: 'WEEKLY', date };
    assert.equal((await tool('saveReflection', { ...args, confirmed: false })).isError, true);
    assert.equal(upstream.mock.callCount(), 0);
    assert.equal((await tool('saveReflection', args)).isError, false);
    const read = await tool('getReflectionContext', { target: 'WEEKLY', date });
    assert.deepEqual(JSON.parse(read.content[0].text).existingReflection.routines, routines);
    assert.equal(upstream.mock.callCount(), 2);
});

test('reflection validation returns actionable errors and requires an explicit success acknowledgment', async t => {
    const upstream = t.mock.method(globalThis, 'fetch', () => Response.json({
        message: 'Invalid reflection', errors: [{ field: 'nextActions[0]', message: 'must not be blank' }]
    }, { status: 400 }));
    const args = { date, draft: daily };
    const invalid = await tool('getReflectionContext', args);
    assert.equal(invalid.isError, true);
    assert.match(invalid.content[0].text, /nextActions\[0\]/);
    assert.match(invalid.content[0].text, /must not be blank/);
    for (const response of [{ selectedDate: date }, { valid: false }, null]) {
        upstream.mock.mockImplementation(() => Response.json(response));
        assert.equal((await tool('getReflectionContext', args)).isError, true);
    }
    assert.equal(upstream.mock.callCount(), 4);
});

for (const target of ['DAILY', 'WEEKLY']) {
    test(target + ' prepares the exact draft read-only before a single confirmed write', async t => {
        const approved = target === 'DAILY' ? daily : weekly;
        const { confirmed, ...draft } = approved;
        const other = target === 'DAILY' ? weekly : daily;
        const route = { date, target };
        const calls = [];
        t.mock.method(globalThis, 'fetch', async (url, init) => {
            calls.push([init.method, String(url), JSON.parse(init.body)]);
            return Response.json(calls.length <= 2 ? { valid: true } : approved);
        });
        for (const wrong of [other, { ...draft, confirmed: false }, { ...draft, date }, { ...draft, target }]) {
            assert.equal((await tool('getReflectionContext', { ...route, draft: wrong })).isError, true);
        }
        assert.equal((await tool('saveReflection', { ...route, ...other })).isError, true);
        const prepared = await tool('getReflectionContext', { ...route, draft });
        assert.deepEqual(prepared.content, [{ type: 'text', text: JSON.stringify({ valid: true }) }]);
        assert.equal(prepared.isError, false);
        assert.equal((await tool('getReflectionContext', { ...route, draft: approved })).isError, false);
        assert.equal((await tool('saveReflection', { ...route, ...draft })).isError, true);
        assert.equal((await tool('saveReflection', { ...route, ...approved })).isError, false);
        assert.deepEqual(calls, [
            ['POST', api + '/reflections/' + date + '/context?target=' + target, { draft }],
            ['POST', api + '/reflections/' + date + '/context?target=' + target, { draft: approved }],
            ['POST', api + '/reflections/' + date + '?target=' + target, approved]
        ]);
    });

    test(target + ' evidence context returns the target-specific nested draft schema for the required second call', async t => {
        const data = target === 'WEEKLY' ? { summary: { workoutTargets: { schedule: {
            credited: [{ scheduledDate: from, recordedDate: date, position: 1, name: 'Ride', completionPercent: 75 }],
            outstanding: [{ scheduledDate: from, position: 2, name: 'Sauna' }], unavailableDates: []
        } } } } : { selectedDate: date, syntheticObservation: 'Context read' };
        data.draftValidation = draftValidation;
        t.mock.method(globalThis, 'fetch', () => Response.json(data));
        const result = await tool('getReflectionContext', { target, date });
        assert.equal(result.isError, false);
        assert.equal(result.content.length, 2);
        assert.deepEqual(JSON.parse(result.content[0].text), data);
        assert.equal(result.content[1].type, 'text');
        const schema = JSON.parse(result.content[1].text);
        const resolve = field => {
            if (!field.$ref) return field;
            const [, section, name] = field.$ref.split('/');
            assert.equal(section, '$defs');
            assert.ok(schema.$defs[name], name);
            return schema.$defs[name];
        };
        const props = schema.properties;
        const fields = input => Object.keys(input).sort();
        const unique = input => [...new Set(input)].sort();
        const expected = target === 'DAILY' ? daily : weekly;
        assert.deepEqual(unique(schema.required), fields(expected).filter(name => name !== 'confirmed'));
        assert.equal(props.date, undefined);
        assert.equal(props.target, undefined);
        for (const name of schema.required) assert.ok(props[name], name);
        assert.deepEqual(props.confirmed.enum, [true]);
        assert.equal(props.title.maxLength, 80);
        assert.equal(props.summary.maxLength, target === 'DAILY' ? 200 : 500);
        const warningReview = resolve(props.warningReview);
        assert.deepEqual(unique(warningReview.required), ['newWarnings', 'reviewedDate', 'reviews']);
        if (target === 'DAILY') {
            for (const key of ['positiveSignals', 'watchouts', 'nextActions']) {
                const listSchema = resolve(props[key]);
                assert.equal(listSchema.minItems, 1, key);
                assert.equal(listSchema.maxItems, 1, key);
                assert.equal(resolve(listSchema.items).maxLength, key === 'nextActions' ? 200 : 120, key);
            }
            assert.equal(props.nextWeekActions, undefined);
            assert.equal(props.bodyComposition, undefined);
        } else {
            const actions = resolve(props.nextWeekActions);
            assert.equal(actions.minItems, 1);
            assert.equal(actions.maxItems, 5);
            assert.equal(resolve(actions.items).maxLength, 120);
            assert.equal(props.positiveSignals, undefined);
            assert.equal(props.meals, undefined);
        }
        const sections = target === 'DAILY' ? ['meals', 'workouts'] :
            ['bodyComposition', 'bloodPressure', 'routines', 'nutrition', 'trainingRecovery', 'goalProgress'];
        for (const name of sections) {
            const section = resolve(props[name]);
            assert.deepEqual(unique(section.required), ['nextAction', 'summary']);
            assert.equal(section.properties.summary.maxLength, target === 'DAILY' ? 200 : 400);
            assert.equal(section.properties.nextAction.maxLength, target === 'DAILY' ? 120 : 200);
        }
    });
}
