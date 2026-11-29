const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {test} = require('node:test');
const yaml = require('js-yaml');
const {validateCoach} = require('../../scripts/validate-coach.cjs');

function schema(count = 1, description = 'Read records') {
    return {openapi: '3.1.0', paths: Object.fromEntries(Array.from({length: count}, (_, i) => [`/records/${i}`, {get: {operationId: `read${i}`, description}}]))};
}
const instructions = (length = 20) => `# Coach\n\n\`\`\`text\n${'a'.repeat(length)}\n\`\`\`\n`;
const validate = (value, length = 20) => validateCoach(JSON.stringify(value), instructions(length));

test('accepts all exact limits and counts instructions only', () => {
    assert.deepEqual(validate(schema(30, 'a'.repeat(300)), 8000), {errors: [], operationCount: 30, instructionLength: 8000});
});
test('reports every exceeded limit with actionable locations', () => {
    const errors = validate(schema(31, 'a'.repeat(301)), 8001).errors.join('\n');
    assert.match(errors, /GET \/records\/0 \(read0\).*301.*300/);
    assert.match(errors, /31 operations; maximum 30/);
    assert.match(errors, /coach-gpt.md: instructions have 8001.*8000/);
});
test('rejects malformed YAML and duplicate mapping keys', () => {
    for (const text of ['', 'paths: [', 'paths: {}\npaths: {}']) {
        assert.match(validateCoach(text, instructions()).errors.join('\n'), /coach-action.openapi.yaml/);
    }
});
test('rejects duplicate and missing operation IDs', () => {
    const value = schema(3);
    value.paths['/records/1'].get.operationId = 'read0';
    delete value.paths['/records/2'].get.operationId;
    const errors = validate(value).errors.join('\n');
    assert.match(errors, /duplicate operationId read0/);
    assert.match(errors, /GET \/records\/2: operationId is required/);
});
test('resolves nested references, escaped JSON pointers, and recursive schemas', () => {
    const value = schema();
    value.components = {schemas: {'a/b~c': {type: 'object', properties: {next: {$ref: '#/components/schemas/a~1b~0c'}}}}};
    value.paths['/records/0'].get.responses = {200: {schema: {$ref: '#/components/schemas/a~1b~0c'}}};
    assert.deepEqual(validate(value).errors, []);
    value.components.schemas['a/b~c'].properties.next.$ref = '#/components/schemas/missing';
    assert.match(validate(value).errors.join('\n'), /unresolved reference #\/components\/schemas\/missing/);
});
test('rejects external references and missing paths', () => {
    const value = schema();
    value.paths['/records/0'].get.responses = {200: {$ref: 'external.yaml'}};
    assert.match(validate(value).errors.join('\n'), /expected a local reference/);
    assert.match(validate({}).errors.join('\n'), /expected an OpenAPI object with paths/);
});
test('requires one nonempty instruction block', () => {
    for (const markdown of ['', instructions(0), instructions() + instructions()]) {
        assert.match(validateCoach(JSON.stringify(schema()), markdown).errors.join('\n'), /exactly one nonempty/);
    }
});
test('rejects a composition-only request root that the GPT importer skips', () => {
    const value = schema();
    value.components = {schemas: {Write: {type: 'object', properties: {title: {type: 'string'}}}}};
    value.paths['/records/0'].post = {operationId: 'save', requestBody: {content: {'application/json': {schema: {oneOf: [{$ref: '#/components/schemas/Write'}]}}}}};
    assert.match(validate(value).errors.join('\n'), /POST \/records\/0 \(save\): request body must define type: object and properties/);
    value.paths['/records/0'].post.requestBody.content['application/json'].schema = {$ref: '#/components/schemas/Write'};
    assert.deepEqual(validate(value).errors, []);
});
test('rejects composition-only object sections while accepting concrete nullable sections and dictionaries', () => {
    const value = schema();
    value.components = {schemas: {
        ReadSection: {type: ['object', 'null'], properties: {summary: {type: 'string'}}},
        WriteSection: {type: 'object', allOf: [{$ref: '#/components/schemas/ReadSection'}]},
        Counts: {type: 'object', additionalProperties: {type: 'integer'}}
    }};
    assert.match(validate(value).errors.join('\n'), /#\/components\/schemas\/WriteSection: object schema must define properties/);
    value.components.schemas.WriteSection = {type: 'object', properties: {summary: {type: 'string'}}};
    assert.deepEqual(validate(value).errors, []);
});
test('repository reflection import preserves daily and weekly save contracts', () => {
    const root = path.resolve(__dirname, '../..');
    const schemaText = fs.readFileSync(path.join(root, 'docs/coach/coach-action.openapi.yaml'), 'utf8');
    const markdown = fs.readFileSync(path.join(root, 'docs/coach/coach-gpt.md'), 'utf8');
    const result = validateCoach(schemaText, markdown);
    assert.deepEqual(result.errors, []);
    assert.equal(result.operationCount, 30);
    const value = yaml.load(schemaText);
    const operation = value.paths['/reflections/{date}'].post;
    const body = operation.requestBody.content['application/json'].schema;
    const {SaveReflection: daily, SaveWeeklyReflection: weekly, ReflectionWriteSection: section, ReflectionSection: legacy} = value.components.schemas;
    assert.equal(operation.operationId, 'saveReflection');
    assert.equal(operation['x-openai-isConsequential'], true);
    assert.deepEqual(operation.parameters.find(parameter => parameter.name === 'target').schema, {type: 'string', enum: ['DAILY', 'WEEKLY'], default: 'DAILY'});
    assert.equal(body.type, 'object');
    assert.deepEqual(body.required, ['title', 'summary']);
    assert.deepEqual(body.oneOf, [{$ref: '#/components/schemas/SaveReflection'}, {$ref: '#/components/schemas/SaveWeeklyReflection'}]);
    assert.deepEqual(Object.keys(body.properties).sort(), [...new Set([...Object.keys(daily.properties), ...Object.keys(weekly.properties)])].sort());
    assert.equal(body.properties.summary.maxLength, weekly.properties.summary.maxLength);
    assert.equal(daily.properties.summary.maxLength, 200);
    assert.equal(body.properties.planProgressRationale.maxLength, 500);
    assert.equal(daily.properties.planProgressRationale.maxLength, 500);
    for (const name of ['Reflection', 'RecentReflection']) {
        assert.equal(value.components.schemas[name].properties.planProgressRationale.maxLength, 500);
    }
    assert.deepEqual(daily.properties.confirmed.enum, [true]);
    assert.ok(!daily.required.includes('confirmed'));
    assert.equal(weekly.properties.summary.maxLength, 500);
    assert.equal(daily.additionalProperties, false);
    assert.equal(weekly.additionalProperties, false);
    assert.ok(daily.required.includes('meals') && daily.required.includes('workouts'));
    assert.ok(daily.required.includes('warningReview'));
    assert.equal(daily.properties.warningReview.$ref, '#/components/schemas/WarningReviewEnvelope');
    assert.equal(body.properties.warningReview.$ref, daily.properties.warningReview.$ref);
    assert.ok(weekly.required.includes('warningReview'));
    assert.equal(weekly.properties.warningReview.$ref, daily.properties.warningReview.$ref);
    assert.ok(weekly.required.includes('confirmed'));
    assert.deepEqual(weekly.properties.confirmed.enum, [true]);
    assert.equal(section.type, 'object');
    assert.deepEqual(section.required, ['summary', 'nextAction']);
    assert.deepEqual(section.properties, legacy.properties);
    assert.equal(section.properties.summary.maxLength, 200);
    assert.equal(section.properties.nextAction.maxLength, 120);
    assert.equal(daily.properties.nextActions.$ref, '#/components/schemas/DailyNextActionList');
    assert.equal(value.components.schemas.DailyNextActionList.items.maxLength, 200);
    assert.deepEqual(legacy.type, ['object', 'null']);
});

test('reflection context offers read-only validation and the exact saved reflection for readback', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const context = value.paths['/reflections/{date}/context'].post;
    assert.ok(context);
    assert.equal(context.operationId, 'getReflectionContext');
    assert.equal(context['x-openai-isConsequential'], false);
    assert.equal(context.requestBody.required, false);
    assert.equal(context.parameters.find(field => field.name === 'target').schema.default, 'DAILY');
    const input = context.requestBody.content['application/json'].schema;
    assert.deepEqual(Object.keys(input.properties), ['draft']);
    assert.equal(input.additionalProperties, false);
    const draft = input.properties.draft;
    assert.ok(!draft.required.includes('confirmed'));
    const save = value.paths['/reflections/{date}'].post.requestBody.content['application/json'].schema;
    assert.deepEqual(draft.properties, save.properties);
    const schemas = value.components.schemas;
    assert.deepEqual(draft.oneOf[0], save.oneOf[0]);
    const weeklyDraft = schemas[draft.oneOf[1].$ref.split('/').at(-1)];
    assert.deepEqual(weeklyDraft.properties, schemas.SaveWeeklyReflection.properties);
    assert.deepEqual(weeklyDraft.required, schemas.SaveWeeklyReflection.required.filter(key => key !== 'confirmed'));
    for (const name of ['ReflectionContext', 'WeeklyReflectionContext']) {
        assert.ok(schemas[name].required.includes('draftValidation'));
        const status = schemas[schemas[name].properties.draftValidation.$ref.split('/').at(-1)];
        assert.deepEqual(status.required, ['status', 'instruction']);
        assert.equal(status.properties.status.const, 'REQUIRED_BEFORE_PROPOSAL');
        assert.equal(status.properties.instruction.type, 'string');
    }
    const existing = value.components.schemas.ReflectionContext.properties.existingReflection;
    assert.deepEqual(existing.oneOf, [{$ref: '#/components/schemas/Reflection'}, {type: 'null'}]);
    const responses = context.responses;
    assert.ok(responses['200'].content['application/json'].schema.oneOf.some(branch => branch.$ref === '#/components/schemas/ReflectionDraftValidation'));
    assert.equal(responses['400'].content['application/json'].schema.$ref, '#/components/schemas/ReflectionValidationResponse');
});

test('daily and weekly warning review schema requires a dated complete set and preserves nullable legacy snapshots', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const schemas = value.components.schemas;
    assert.deepEqual(schemas.WarningReviewEnvelope.required, ['reviewedDate', 'reviews', 'newWarnings']);
    assert.equal(schemas.WarningReviewEnvelope.properties.reviews.items.$ref, '#/components/schemas/ExistingWarningReview');
    assert.equal(schemas.WarningReviewEnvelope.properties.newWarnings.items.$ref, '#/components/schemas/NewWarningReview');
    assert.deepEqual(schemas.ExistingWarningReview.required, ['id', 'version', 'assessment']);
    assert.deepEqual(schemas.NewWarningReview.required, ['requestKey', 'type', 'assessment']);
    assert.equal(schemas.WarningAssessment.properties.direction.$ref, '#/components/schemas/WarningDirection');
    assert.deepEqual(schemas.WarningDirection.enum,
        ['IMPROVING', 'UNCHANGED', 'WORSENING', 'RESOLVED', 'INSUFFICIENT_EVIDENCE']);
    assert.equal(schemas.Reflection.properties.warningReview.$ref, '#/components/schemas/WarningReviewSnapshot');
    assert.equal(schemas.WarningReviewSnapshot.properties.items.items.$ref, '#/components/schemas/WarningReviewItem');
    assert.equal(schemas.WarningResponse.properties.progress.$ref, '#/components/schemas/WarningProgress');
    assert.equal(schemas.WeeklyReflection.properties.warningReview.$ref, '#/components/schemas/WarningReviewSnapshot');
    assert.deepEqual(schemas.WarningReviewSnapshot.type, ['object', 'null']);
    assert.equal(schemas.WarningReviewItem.properties.createdAt.format, 'date-time');
    for (const name of ['WarningContent', 'ResolveWarningRequest', 'WarningAssessment']) {
        assert.ok(schemas[name].required.includes('metricsReview'));
        assert.equal(schemas[name].properties.metricsReview.$ref, '#/components/schemas/WarningMetricReview');
    }
    assert.ok(!schemas.WarningReadContent.required.includes('metricsReview'));
    assert.equal(schemas.WarningResponse.properties.content.$ref, '#/components/schemas/WarningReadContent');
    assert.deepEqual(schemas.WarningProgress.properties.goalStatus.enum, ['MET', 'NOT_MET', 'UNKNOWN', null]);
    const review = schemas.WarningMetricReview;
    assert.deepEqual(review.required, ['windowDays', 'windowEnd', 'todayComplete', 'shortStatus', 'metrics']);
    assert.equal(review.additionalProperties, false);
    assert.equal(review.properties.windowDays.minimum, 1);
    assert.equal(review.properties.windowDays.maximum, 90);
    assert.equal(review.properties.shortStatus.maxLength, 120);
    assert.equal(review.properties.metrics.minItems, 1);
    assert.equal(review.properties.metrics.maxItems, 12);
    assert.equal(review.properties.metrics.items.$ref, '#/components/schemas/WarningMetric');
    const metric = schemas.WarningMetric;
    assert.deepEqual(metric.properties.aggregation.enum, ['SUM', 'MEAN', 'COUNT', 'LATEST']);
    for (const field of ['value', 'minimum', 'maximum']) {
        assert.equal(metric.properties[field].type, 'number');
        assert.equal(metric.properties[field].nullable, true);
    }
    for (const [field, maximum] of Object.entries({key: 80, label: 60, source: 120, unit: 24, goalBasis: 500})) {
        assert.ok(metric.required.includes(field));
        assert.equal(metric.properties[field].maxLength, maximum);
    }
});


test('reflection schema exposes compact limits and actionable validation errors', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const operation = value.paths['/reflections/{date}'].post;
    const body = operation.requestBody.content['application/json'].schema;
    assert.match(body.properties.summary.description, /DAILY maximum 200.*WEEKLY maximum 500/);
    const insights = value.components.schemas.InsightList;
    assert.equal(insights.minItems, 1);
    assert.equal(insights.maxItems, 1);
    assert.equal(insights.items.maxLength, 120);
    assert.equal(body.properties.nextActions.$ref, '#/components/schemas/DailyNextActionList');
    assert.equal(operation.responses['400'].content['application/json'].schema.$ref, '#/components/schemas/ReflectionValidationResponse');
    const errors = value.components.schemas.ReflectionValidationResponse;
    assert.deepEqual(errors.required, ['message']);
    assert.deepEqual(errors.properties.errors.items.required, ['field', 'message']);
    assert.deepEqual(Object.keys(errors.properties.errors.items.properties), ['field', 'message']);
});

test('Coach meal review prepares the corrected foods and confirmation takes only the issued preview ID', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const review = value.paths['/coach/meals/review'].post;
    assert.equal(review.operationId, 'getMeals');
    assert.equal(review['x-openai-isConsequential'], false);
    const input = review.requestBody.content['application/json'].schema;
    assert.deepEqual(input.oneOf.map(branch => branch.required), [['from', 'to'], ['draft'], ['pendingPreview'], ['discardPreviewId']]);
    assert.deepEqual(Object.keys(input.properties), ['from', 'to', 'requestKey', 'draft', 'pendingPreview', 'discardPreviewId']);
    const lookup = value.components.schemas.PendingPreviewLookup;
    assert.equal(lookup.additionalProperties, false);
    assert.deepEqual(lookup.required, ['date', 'mealType', 'mealTime', 'estimatedCalories']);
    assert.deepEqual(Object.keys(lookup.properties), lookup.required);
    assert.ok(review.responses['404'] && review.responses['409']);
    assert.deepEqual(value.components.schemas.RecoveredPreview.required, ['previewId', 'date', 'mealType', 'mealTime', 'durationMinutes', 'foods', 'estimatedCalories', 'catalogAdditions']);
    const draft = value.components.schemas.MealDraft;
    assert.equal(draft.properties.durationMinutes.default, 30);
    const totals = draft.properties.recipes.items.properties.ingredientTotals.items;
    assert.match(totals.properties.quantity.description, /across ALL selected servings/i);
    const nutrition = totals.properties.nutrition;
    assert.deepEqual(nutrition.allOf, [{ $ref: '#/components/schemas/MealDraftFood' }]);
    assert.deepEqual(nutrition.properties.addToCatalog, { type: 'boolean', const: false });
    assert.equal(value.components.schemas.MealDraftFood.additionalProperties, false);
    assert.deepEqual(value.components.schemas.MealPreview.required, ['previewId', 'date', 'mealType', 'mealTime', 'durationMinutes', 'foods', 'estimatedCalories', 'assumptions', 'catalogAdditions']);
    const save = value.paths['/coach/meals'].post;
    assert.equal(save.operationId, 'createMeal');
    assert.equal(save['x-openai-isConsequential'], true);
    assert.equal(save.parameters[0].name, 'previewId');
    assert.equal(save.parameters[0].required, true);
    assert.deepEqual(Object.keys(save.requestBody.content['application/json'].schema.properties), ['confirmed']);
});

test('Coach meal replacement exposes the required nutrient snapshot version directly', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const create = value.components.schemas.MealWrite;
    const replace = value.paths['/coach/meals/{id}'].put.requestBody.content['application/json'].schema;
    assert.ok(create.required.includes('nutrientSchemaVersion'));
    assert.equal(replace.properties.nutrientSchemaVersion.const, 4);
    assert.equal(replace.additionalProperties, false);
    assert.ok(!Object.hasOwn(replace.properties, 'id'));
    assert.match(replace.properties.nutrientSchemaVersion.description, /full meal replacement/i);
    assert.ok(replace.required.includes('nutrientSchemaVersion'));
    assert.ok(!Object.hasOwn(replace.properties, 'rating'));
    assert.ok(!Object.hasOwn(create.properties, 'rating'));
    assert.ok(value.components.schemas.Meal.properties.ratingExplanation);
    assert.deepEqual(value.paths['/coach/rating-rules'].get.responses['200'].content['application/json'].schema.required,
        ['meal', 'workout']);
    assert.equal(create.properties.dishes.items.$ref, '#/components/schemas/CoachMealDishComplete');
    assert.equal(replace.properties.dishes.items.$ref, '#/components/schemas/CoachMealDishWrite');
    const complete = value.components.schemas.CoachMealDishComplete.allOf[1];
    const reference = value.components.schemas.CoachDishReferenceComplete.allOf[1];
    for (const field of ['omega3Milligrams', 'epaDhaMilligrams', 'alaMilligrams', 'fiberGrams', 'saltGrams', 'saturatedFatGrams']) {
        assert.ok(complete.required.includes(field));
        assert.equal(complete.properties[field].type, 'number');
        assert.ok(reference.required.includes(field));
        assert.equal(reference.properties[field].type, 'number');
    }
    assert.deepEqual(value.components.schemas.CoachMealDishWrite.properties.fiberGrams.type, ['number', 'null']);
    assert.deepEqual(value.components.schemas.CoachMealDishWrite.properties.saltGrams.type, ['number', 'null']);
    assert.ok(value.components.schemas.NutrientTargets.properties.salt);
    assert.ok(value.components.schemas.NutrientSummary.properties.saltCoverage);
    assert.ok(value.components.schemas.NutrientSummary.properties.saturatedFatCoverage);
    assert.ok(value.components.schemas.WeeklyNutritionMeasure.properties.comparison.enum.includes('STRICT_MAXIMUM'));
});

test('manual and legacy food transport permits independent nullable total Omega-3', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const schemas = value.components.schemas;
    for (const name of ['DishReferenceWrite', 'MealDishWrite', 'CoachMealDishWrite', 'CoachDishRecipeIngredient']) {
        const shape = name === 'DishReferenceWrite' ? schemas[name].allOf[1] : schemas[name];
        assert.ok(!shape.required.includes('omega3Milligrams'), `${name} still requires legacy total Omega`);
        assert.deepEqual(shape.properties.omega3Milligrams.type, ['number', 'null']);
        assert.ok(shape.required.includes('epaDhaMilligrams'));
    }
});

test('completed workout read and replacement accept exact snapshot seconds and legacy nulls', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const schemas = value.components.schemas;
    const snapshot = schemas.RecordedPlanTargetSnapshot;
    for (const name of ['CoachWorkoutRecord', 'CoachWorkoutWrite']) {
        assert.equal(schemas[name].properties.plannedTargets.items.$ref, '#/components/schemas/RecordedPlanTargetSnapshot');
    }
    assert.equal(snapshot.properties.segments.items.$ref, '#/components/schemas/RecordedPlanSegment');
    const seconds = schemas.RecordedPlanSegment.properties.durationSeconds;
    assert.ok(93 >= seconds.minimum && (seconds.multipleOf === undefined || 93 % seconds.multipleOf === 0));
    assert.deepEqual(schemas.CoachWorkoutRecord.properties.saunaRoundsMinutes.type, ['array', 'null']);
    assert.deepEqual(snapshot.properties.exerciseDescription.type, ['string', 'null']);
    const planRead = schemas.WorkoutPlanEditContext;
    const cardioValues = ['SPEED_KPH', 'CADENCE_RPM', null];
    assert.deepEqual(planRead.properties.exercises.items.properties.cardioMetric.enum, cardioValues);
    const planSession = schemas.WorkoutPlanResponse.properties.days.items.properties.sessions.items;
    assert.ok(planSession.properties.saunaSession && planSession.properties.saunaRoundsMinutes);
    assert.deepEqual(planSession.properties.lines.items.properties.cardioMetric.enum, cardioValues);
});

test('workout exercise lookup is a bounded plan-free branch of the existing Action', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const operation = value.paths['/coach/active-plan'].get;
    const query = operation.parameters.find(parameter => parameter.name === 'exerciseQuery');
    assert.equal(query.in, 'query');
    assert.equal(query.required, false);
    assert.equal(query.schema.minLength, 2);
    assert.ok(operation.responses['200'].content['application/json'].schema.anyOf.some(item => item.$ref === '#/components/schemas/WorkoutExerciseSearchResult'));
    const result = value.components.schemas.WorkoutExerciseSearchResult;
    assert.deepEqual(result.required, ['query', 'exercises']);
    assert.deepEqual(Object.keys(result.properties), ['query', 'exercises']);
    assert.equal(result.properties.exercises.maxItems, 20);
    assert.equal(result.properties.exercises.items.$ref, '#/components/schemas/WorkoutPlanExerciseChoice');
});

test('weekly nutrition remains optional for legacy snapshots and freezes every comparison period', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const models = value.components.schemas;
    assert.ok(!models.WeeklySummarySnapshot.required.includes('nutrition'));
    assert.deepEqual(models.WeeklySummarySnapshot.properties.nutrition.oneOf, [
        {$ref: '#/components/schemas/WeeklyNutritionSnapshot'}, {type: 'null'}
    ]);
    assert.deepEqual(models.WeeklyNutritionSnapshot.required, ['capturedAt', 'targetLabel', 'targets', 'current', 'previous', 'yearAgo']);
    for (const period of ['current', 'previous', 'yearAgo']) assert.equal(models.WeeklyNutritionSnapshot.properties[period].$ref, '#/components/schemas/WeeklyNutritionPeriod');
    for (const property of ['days', 'datedTargets', 'measures', 'completedDays', 'recordedDays']) assert.ok(models.WeeklyNutritionPeriod.required.includes(property));
    assert.equal(models.WeeklyNutritionPeriod.properties.days.items.$ref, '#/components/schemas/NutritionDailyTotal');
    assert.ok(models.WeeklyNutritionPeriod.properties.datedTargets.items.required.includes('fatPercentage'));
    assert.ok(models.WeeklyNutritionMeasure.required.includes('eligibleDays'));
    assert.ok(models.WeeklyNutritionMeasure.required.includes('estimatedFoods'));
    assert.ok(models.WeeklyNutritionMeasure.required.includes('unavailableReason'));
    assert.equal(models.WeeklySummarySnapshot.properties.personalRecords.items.properties.subjectLabel.type[1], 'null');
});


test('weekly review v10 adds optional frozen rules, precise nutrition and dated plan evidence', () => {
    const value = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const models = value.components.schemas;
    assert.ok(!models.WeeklySummarySnapshot.required.includes('workoutTargets'));
    assert.deepEqual(models.WeeklySummarySnapshot.properties.workoutTargets.oneOf, [
        {$ref: '#/components/schemas/WeeklyWorkoutTargets'}, {type: 'null'}
    ]);
    for (const period of ['current', 'previous', 'yearAgo']) {
        assert.equal(models.WeeklyWorkoutTargets.properties[period].$ref, '#/components/schemas/WeeklyWorkoutTargetPeriod');
    }
    assert.ok(!models.WeeklyWorkoutTargets.required.includes('schedule'));
    assert.deepEqual(models.WeeklyWorkoutTargets.properties.schedule.oneOf, [{$ref: '#/components/schemas/WeeklyWorkoutSchedule'}, {type: 'null'}]);
    const schedule = models.WeeklyWorkoutSchedule;
    assert.deepEqual(schedule.required, ['credited', 'outstanding', 'unavailableDates']);
    assert.equal(schedule.properties.credited.items.$ref, '#/components/schemas/CreditedWorkoutSession');
    assert.deepEqual(models.CreditedWorkoutSession.required, ['scheduledDate', 'recordedDate', 'position', 'name', 'completionPercent']);
    assert.deepEqual(models.CreditedWorkoutSession.properties.completionPercent.type, ['integer', 'null']);
    assert.deepEqual(schedule.properties.outstanding.items.required, ['scheduledDate', 'position', 'name']);
    assert.equal(schedule.properties.unavailableDates.items.format, 'date');
    const plan = models.WeeklyWorkoutTargetPeriod;
    assert.equal(plan.properties.days.items.properties.evidence.$ref, '#/components/schemas/AssessmentWeeklyPlan');
    for (const field of ['totalSessions', 'strengthSessions', 'cardioSessions', 'stretchingSessions', 'saunaSessions', 'activeCardioSeconds']) {
        assert.deepEqual(plan.properties[field].type, ['integer', 'null']);
        assert.ok(plan.required.includes(field));
    }
    const rules = models.WeeklyEmailGoals.properties.rules;
    for (const field of ['bodyFatStages', 'sleepStages']) {
        assert.ok(!rules.required.includes(field));
        assert.deepEqual(rules.properties[field].type, ['array', 'null']);
        assert.equal(rules.properties[field].items.$ref, '#/components/schemas/WeeklyClassificationRule');
    }
    assert.ok(!rules.required.includes('nutrientAssessmentVersion'));
    assert.match(rules.properties.bodyFatStages.description, /strict value > threshold/);
    assert.match(rules.properties.sleepStages.description, /value >= threshold/);
    for (const field of ['assessmentAverage', 'assessmentTarget']) {
        assert.ok(!models.WeeklyNutritionMeasure.required.includes(field));
        assert.deepEqual(models.WeeklyNutritionMeasure.properties[field].type, ['number', 'null']);
    }
    assert.deepEqual(models.WeeklyClassificationRule.required, ['label', 'threshold', 'color']);
    assert.deepEqual(models.AverageSleep.properties.statusScore.type, ['integer', 'null']);
    assert.equal(models.AverageSleep.properties.statusScore.maximum, 4);
    assert.match(rules.properties.sleepStages.description, /Require saved statusScore/);
});


test('daily assessment identifies the dated planning period and the targets credited on the recorded date', () => {
    const { components: { schemas } } = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    assert.equal(schemas.WorkoutAssessmentContext.properties.planningWeek.$ref, '#/components/schemas/AssessmentPlanningWeek');
    const week = schemas.AssessmentPlanningWeek;
    assert.deepEqual(week.required, ['startDate', 'endDate', 'creditedSessions']);
    assert.equal(week.properties.startDate.format, 'date');
    assert.equal(week.properties.endDate.format, 'date');
    assert.equal(week.properties.creditedSessions.items.$ref, schemas.WeeklyWorkoutSchedule.properties.credited.items.$ref);
    assert.deepEqual(schemas.CreditedWorkoutSession.properties.name.type, ['string', 'null']);
});

test('HEALTH_EVENTS exposes back-pain logging evidence separately from editable health entries', () => {
    const {components, paths} = yaml.load(fs.readFileSync(path.resolve(__dirname, '../../docs/coach/coach-action.openapi.yaml'), 'utf8'));
    const {BackPainEpisode, HealthEventsContext} = components.schemas;
    assert.equal(HealthEventsContext.properties.backPainEpisodes.items.$ref, '#/components/schemas/BackPainEpisode');
    const {loggedAt, backdated, workoutTiming} = BackPainEpisode.properties;
    assert.equal(loggedAt.format, 'date-time');
    assert.equal(backdated.type, 'boolean');
    assert.equal(workoutTiming.type, 'array');
    const timing = workoutTiming.items;
    assert.deepEqual(timing.required, ['sessionReference', 'startTime', 'endTime', 'relation']);
    assert.equal(timing.properties.sessionReference.type, 'string');
    for (const boundary of ['startTime', 'endTime']) {
        assert.deepEqual(timing.properties[boundary].type, ['string', 'null']);
        assert.equal(timing.properties[boundary].format, 'date-time');
    }
    assert.deepEqual(timing.properties.relation.enum, ['BEFORE', 'DURING', 'AFTER', 'UNKNOWN']);
    assert.match(paths['/coach/context'].get.description, /HEALTH_EVENTS loggedAt and workoutTiming/);
    for (const name of ['BackPainEpisodeEntry', 'CoachBackPainEpisodeWrite', 'CoachBackPainEpisodeUpdateWrite']) {
        for (const field of ['loggedAt', 'backdated', 'workoutTiming']) assert.ok(!components.schemas[name].properties[field]);
    }
});
