import assert from 'node:assert/strict';
import {test} from 'node:test';
import {overallRecentTrend} from '../../src/model/OverallProgressTrend.js';

const date = i => new Date(Date.UTC(2026, 8, 1 + i)).toISOString().slice(0, 10);
const measured = values => values.map((value, i) => ({date: date(i), value}));
const metric = (weight, unit, favorableDirection, values) => ({weight, unit, favorableDirection, relative: false, series: [measured(values)]});
const steady = Array(30).fill(60);

test('inverting raw body-fat direction and preserving fixed weights reveals a corroborated turn', () => {
    const routine = metric(30, 5, 1, steady.map((_, i) => 80 - Math.min(20, i) + 2 * Math.max(0, i - 20)));
    const fat = metric(20, 1, -1, steady.map((_, i) => 30 + 0.1 * Math.min(i, 20) - 0.5 * Math.max(0, i - 20)));
    for (const [cutoff, label] of [[23, 'Possible upturn'], [26, 'Upturn']]) {
        const result = overallRecentTrend([routine, fat], date(cutoff));
        assert.equal(result.label, label);
        assert.equal(result.direction, 1);
        assert.equal(result.coverage, 50);
        assert.ok(result.score > 0.2 && result.score <= 1);
        const asRecorded = [routine, fat].map(m => ({...m, series: m.series.map(rows => rows.slice(0, cutoff + 1))}));
        assert.deepEqual(result, overallRecentTrend(asRecorded, date(cutoff)));
    }
});

test('missing metrics receive no substitute values or inflated weights', () => {
    const routines = metric(30, 5, 1, steady.map((_, i) => i * 5));
    const missing = metric(20, 1, -1, [1]);
    const noCoverage = overallRecentTrend([routines, missing], date(29));
    assert.deepEqual(noCoverage, {score: null, coverage: 30, direction: 0, label: 'No clear recent change'});

    const covered = overallRecentTrend([routines, metric(20, 1, -1, steady)], date(29));
    assert.equal(covered.score, 0.6);
    assert.equal(covered.coverage, 50);
    assert.equal(covered.label, 'Recent improvement');
});

test('step to a worse blood-pressure stage contributes observed stage difference and a sporadic reading does not', () => {
    const routine = metric(30, 5, 1, steady);
    const fat = metric(20, 1, -1, steady);
    const pressure = metric(15, 1, -1, [...Array(23).fill(0), ...Array(7).fill(2)]);
    const result = overallRecentTrend([routine, fat, pressure], date(29));
    assert.equal(result.score, -0.3);
    assert.equal(result.label, 'Recent decline');
    const blip = metric(15, 1, -1, steady.map((_, i) => i === 28 ? 2 : 0));
    const unchanged = overallRecentTrend([routine, fat, blip], date(29));
    assert.equal(unchanged.direction, 0);
});

test('workout changes compare like loads, normalize against measured medians and ignore future records', () => {
    const routines = metric(30, 5, 1, steady);
    const category = metric(15, 1, -1, steady);
    const workout = metric(10, 10, 1, [10, 11, 12, 13, 14, 15, 16, 2000, 2000]);
    workout.relative = true;
    workout.series.push(measured([200, 200, 200, 200, 200, 200, 200, 3000]));
    const result = overallRecentTrend([routines, category, workout], date(6));
    // (6 reps / median of 13 reps * 100 + 0%) / 2 comparable series; capped at 2 before applying 10%.
    assert.equal(result.score, 0.2);
    assert.equal(result.coverage, 55);
    assert.equal(result.direction, 0);
});
