import assert from 'node:assert/strict';
import {test} from 'node:test';
import {trendWeight, weightedTrendAverage} from '../../src/model/TrendAverage.js';
import measureSummary from '../../src/services/MeasuresSummaryService.js';
import Sleep from '../../src/model/Sleep.js';

test('calendar-day weights include both edges of each band across Madrid daylight saving', () => {
    const end = '2026-03-30';
    const dates = ['2026-02-28', '2026-03-01', '2026-03-05', '2026-03-06', '2026-03-23', '2026-03-24', end, '2026-03-31'];
    assert.deepEqual(dates.map(date => trendWeight(date, end)), [0, 5, 5, 10, 10, 15, 15, 0]);
    const midnight = new Date('2026-03-29T22:00:00Z');
    assert.equal(trendWeight(midnight, end), 15);
    assert.equal(trendWeight(midnight, '2026-03-29'), 0);
    const rows = [{date: '2026-03-01', value: 0}, {date: end, value: 20}, {date: end, value: null},
        {date: '2026-03-31', value: 100}, {date: '2026-02-28', value: 100}];
    assert.equal(weightedTrendAverage(rows, end), 15);
    assert.equal(weightedTrendAverage(rows, '2026-01-01'), null);
});

test('calories and sleep use independent dated windows, preserving measured zero and missing fields', () => {
    const end = new Date('2026-03-29T22:00:00Z');
    const days = [
        ['2026-01-30', 100, 8], ['2026-02-28', 300, 6],
        ['2026-03-01', 0, 10], ['2026-03-23', 150, 7], ['2026-03-30', 300, 6],
        ['2026-03-31', 900, 12]
    ];
    const calories = days.map(([date, calories]) => ({date: new Date(date), calories}));
    assert.deepEqual({...measureSummary.get_calorie_trend(calories, end)}, {calories: 200, lostCalories: -50});
    const sleeps = days.map(([date, , hours]) => new Sleep({date, totalSleepDuration: hours * 3600,
        averageHeartRate: date === '2026-03-01' ? 50 : null, averageHrv: null}));
    const trend = measureSummary.get_sleep_trend(sleeps, end);
    assert.equal(trend.totalSleepDuration, 7 * 3600);
    assert.equal(trend.lostTotalSleepDuration, 0.5 * 3600);
    assert.equal(trend.averageHeartRate, 50);
    assert.equal(trend.lostAverageHeartRate, null);
    assert.equal(trend.averageHrv, null);
    assert.equal(trend.timeInBedSeconds, null);
});
