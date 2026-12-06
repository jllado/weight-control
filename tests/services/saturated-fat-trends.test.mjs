import assert from 'node:assert/strict';
import {test} from 'node:test';
import {saturatedFatField as field} from '../../src/model/Dish.js';
import {dailySaturatedFatStatus, saturatedFatTrendStatus, nutrientChartData} from '../../src/model/NutrientTrends.js';

const limits = [{effectiveFrom: '2026-08-12', percent: 8}, {effectiveFrom: null, percent: 10}];
function day(date, saturatedFatGrams, extra = {}) {
    return {date, calories: 2250, completed: true, nutrients: {saturatedFatGrams, totalFoods: 1, mealsWithoutFoods: 0,
        saturatedFatCoverage: {foodsWithValues: 1, estimatedFoods: 0}, ...extra}};
}

test('saturated fat compares actual calories with the percentage effective that day before rounding', () => {
    const row = day('2026-08-11', 20);
    assert.deepEqual(dailySaturatedFatStatus(row, field, limits), {className: 'target-met', label: 'Within 25 g limit'});
    assert.equal(dailySaturatedFatStatus({...row, date: '2026-08-12'}, field, limits).label, 'Within 20 g limit');
    assert.equal(dailySaturatedFatStatus({...row, calories: 1799}, field, limits).className, 'target-missed');
    assert.equal(dailySaturatedFatStatus({...row, completed: false}, field, limits).className, 'target-met');
    assert.equal(dailySaturatedFatStatus({...row, calories: null}, field, limits), null);
    assert.equal(dailySaturatedFatStatus(row, field, []), null);
    assert.equal(dailySaturatedFatStatus(day('2026-08-11', null), field, limits).label, 'Limit 25 g');
    const exact = [day('2026-08-11', 30), day('2026-08-12', 15)];
    assert.equal(saturatedFatTrendStatus(exact, field, limits).className, 'target-met');
    assert.equal(saturatedFatTrendStatus([exact[0], day('2026-08-12', 15.01)], field, limits).className, 'target-missed');
});

test('open-day saturated fat updates live with logged calories and incomplete food coverage', () => {
    const lunch = {...day('2026-08-11', 23), completed: false, calories: 1800};
    assert.equal(dailySaturatedFatStatus(lunch, field, limits).className, 'target-missed');
    assert.equal(dailySaturatedFatStatus({...lunch, calories: 2250}, field, limits).className, 'target-met');
    const partial = {...lunch, nutrients: {...lunch.nutrients, totalFoods: 2}};
    assert.equal(dailySaturatedFatStatus(partial, field, limits).className, 'target-missed');
    assert.equal(dailySaturatedFatStatus({...partial, calories: 2250}, field, limits).className, '');
    assert.equal(dailySaturatedFatStatus({...day('2026-08-11', 0), calories: 0, completed: false}, field, limits).className, 'target-met');
});

test('saturated fat trend weights the dated calorie allowances alongside the recorded grams', () => {
    const rows = [day('2026-07-14', 40), day('2026-08-12', 14)];
    assert.equal(saturatedFatTrendStatus(rows, field, limits, '2026-08-12').className, 'target-met');
    assert.equal(dailySaturatedFatStatus(rows[0], field, limits).className, 'target-missed');
});

test('saturated fat chart preserves partial upper-limit evidence, recorded zero, whole-meal estimates and gaps', () => {
    const chart = nutrientChartData([
        day('2026-08-08', 0), day('2026-08-09', null, {saturatedFatCoverage: {foodsWithValues: 0, estimatedFoods: 0}}),
        day('2026-08-10', 10, {totalFoods: 2}), day('2026-08-11', 26, {totalFoods: 2}),
        day('2026-08-12', 20, {totalFoods: 0, mealsWithoutFoods: 1, unitemizedSaturatedFatEstimates: [{grams: 20}],
            saturatedFatCoverage: {foodsWithValues: 0, estimatedFoods: 0}}), {...day('2026-08-13', 80), completed: false}
    ], '2026-08-08', '2026-08-13', field, null, limits);
    const [full, partial] = chart.datasets;
    assert.deepEqual(full.data, [0, null, null, null, 20, null]);
    assert.deepEqual(partial.data, [null, null, 10, 26, null, null]);
    assert.equal(full.pointStyle[4], 'rectRot');
    assert.match(full.pointLabels[4], /20 g \(includes estimates\).*Within 20 g limit/);
    assert.match(partial.pointLabels[2], /≥10 g.*1\/2 foods.*Partial total · Limit 25 g/);
    assert.match(partial.pointLabels[3], /≥26 g.*1\/2 foods.*Above 25 g limit/);
});
