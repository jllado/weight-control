import assert from 'node:assert/strict';
import {test} from 'node:test';
import {dailyMacroRows, macroFields, macroMealContributions} from '../../src/model/DailyMacros.js';

const meal = (proteinGrams, carbohydrateGrams, fatGrams, dishes = []) => ({proteinGrams, carbohydrateGrams, fatGrams, dishes});
const datedTargets = (calorieBudget = 2000) => ({
    macroTargets: {calorieBudget, protein: {value: 100}, carbohydrate: {value: 250}, fat: {value: 66.67}},
    overrides: {macros: {fatPercentage: 30}}
});
const classes = rows => rows.map(row => row.status?.className);

test('daily grams include unitemized meals once and percentages use combined macro energy', () => {
    const breakfast = meal(15, 30, 7, [{name: 'Egg', proteinGrams: 10}, {name: 'Bread', proteinGrams: 5}]);
    const lunch = meal(10, 20, 3);
    const rows = dailyMacroRows([breakfast, lunch], datedTargets(), true);
    assert.deepEqual(rows.map(row => [row.label, row.value, row.percentage, row.partial]), [
        ['Protein', 25, 26, false], ['Carbs', 50, 51, false], ['Fat', 10, 23, false]
    ]);
    const groups = macroMealContributions([breakfast, lunch], macroFields[0]);
    assert.deepEqual(groups.map(group => [group.meal, group.amount, group.foods]), [
        [breakfast, 15, [{name: 'Egg', amount: 10}, {name: 'Bread', amount: 5}]], [lunch, 10, []]
    ]);
});

test('food values remain known, zero or unknown when a meal has partial macro coverage', () => {
    const lunch = meal(null, 12, 0, [{name: 'Oil', proteinGrams: null}, {name: 'Rice', proteinGrams: 1.15}]);
    const rows = dailyMacroRows([lunch, meal(1.05, null, 0)], datedTargets(), true);
    assert.deepEqual(rows.map(row => [row.value, row.partial, row.percentage]), [[2.2, true, null], [12, true, null], [0, false, null]]);
    assert.deepEqual(classes(rows), ['', '', 'target-met']);
    const [group] = macroMealContributions([lunch], macroFields[0]);
    assert.equal(group.partial, true);
    assert.deepEqual(group.foods, [
        {name: 'Rice', amount: 1.15}, {name: 'Oil', amount: null}
    ]);
    const unknown = dailyMacroRows([meal(null, null, null)], datedTargets(), true);
    assert.deepEqual(unknown.map(row => [row.value, row.percentage, row.status]), Array(3).fill([null, null, null]));
    assert.deepEqual(dailyMacroRows([meal(0, 0, 0)], null, false).map(row => row.percentage), [0, 0, 0]);
    assert.deepEqual(dailyMacroRows([], null, false).map(row => row.value), [null, null, null]);
});

test('open and partial days color only established macro outcomes, while complete days assess both sides', () => {
    const atAndWithin = meal(100, 250, 66.66);
    assert.deepEqual(classes(dailyMacroRows([atAndWithin], datedTargets(), false)), ['target-met', '', '']);
    assert.deepEqual(classes(dailyMacroRows([atAndWithin], datedTargets(), true)), Array(3).fill('target-met'));
    const lowAndOver = meal(99.99, 250.01, 66.67);
    assert.deepEqual(classes(dailyMacroRows([lowAndOver], datedTargets(), false)), ['', 'target-missed', 'target-missed']);
    assert.deepEqual(classes(dailyMacroRows([lowAndOver], datedTargets(), true)), Array(3).fill('target-missed'));
    assert.deepEqual(classes(dailyMacroRows([atAndWithin, meal(null, null, null)], datedTargets(), true)), ['target-met', '', '']);
    assert.deepEqual(classes(dailyMacroRows([lowAndOver, meal(null, null, null)], datedTargets(), true)), ['', 'target-missed', 'target-missed']);
});

test('daily ceiling comparison uses the selected budget before display rounding', () => {
    const totals = [meal(100, 250.01, 66.67)];
    assert.deepEqual(classes(dailyMacroRows(totals, datedTargets(2000), true)), ['target-met', 'target-missed', 'target-missed']);
    assert.deepEqual(classes(dailyMacroRows(totals, datedTargets(2001), true)), Array(3).fill('target-met'));
    assert.deepEqual(classes(dailyMacroRows(totals, null, true)), [undefined, undefined, undefined]);
    const targets = datedTargets();
    targets.macroTargets.carbohydrate.value = null;
    assert.equal(dailyMacroRows(totals, targets, true)[1].status.className, '');
});

test('copied snapshots can establish a missing meal total when every food has the macro', () => {
    const source = meal(null, 0, 0, [{name: 'Egg', proteinGrams: 10}, {name: 'Toast', proteinGrams: 2}]);
    const [protein] = dailyMacroRows([source], datedTargets(), true);
    assert.deepEqual([protein.value, protein.partial, protein.percentage, protein.status.className], [12, false, 100, 'target-missed']);
    const [group] = macroMealContributions([source], macroFields[0]);
    assert.deepEqual([group.amount, group.partial], [12, false]);
});
