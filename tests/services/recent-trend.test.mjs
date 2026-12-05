import assert from 'node:assert/strict';
import {test} from 'node:test';
import {analyzeRecentTrend} from '../../src/model/RecentTrend.js';

const date = day => new Date(Date.UTC(2026, 2, 1 + day)).toISOString().slice(0, 10);
const series = values => values.map((value, day) => ({date: date(day), value}));
const replay = rows => rows.map(({date: asOf}, index) => {
    const result = analyzeRecentTrend(rows, asOf);
    assert.deepEqual(result, analyzeRecentTrend(rows.slice(0, index + 1), asOf));
    return result;
});

test('both continuing directions need four recorded days and strengthen after a full week', () => {
    for (const direction of [1, -1]) {
        const rows = series(Array.from({length: 35}, (_, i) => 80 + direction * i * 0.25));
        replay(rows).forEach((result, i) => {
            assert.equal(result.recentDays, Math.min(i + 1, 7));
            if (i < 3) {
                assert.equal(result.status, 'insufficient');
                assert.equal(result.changePerWeek, null);
                assert.equal(result.change, null);
                return;
            }
            assert.equal(result.status, direction === 1 ? 'rising' : 'falling');
            assert.equal(result.direction, direction);
            assert.equal(result.provisional, i < 6);
            assert.equal(result.changePerWeek, direction * 1.75);
            assert.equal(result.change, direction * 0.25 * Math.min(i, 6));
        });
    }
});

test('replay detects both turns from a steady or opposing baseline with four supporting dates', () => {
    for (const direction of [1, -1]) {
        for (const oldDirection of [0, -direction]) {
            // Day 20 is the turning point shared by the old and new segments.
            const rows = series(Array.from({length: 60}, (_, i) =>
                80 + oldDirection * Math.min(i, 20) + direction * Math.max(0, i - 20)));
            const results = replay(rows);
            const turn = direction === 1 ? 'turnUp' : 'turnDown';
            assert.equal(results.findIndex(result => result.status === turn), 23);
            for (let i = 23; i <= 26; i++) {
                assert.equal(results[i].status, turn);
                assert.equal(results[i].direction, direction);
                assert.equal(results[i].provisional, i < 26);
                assert.equal(results[i].changePerWeek, direction * 7);
            }
            assert.equal(results.at(-1).status, direction === 1 ? 'rising' : 'falling');
        }
    }
});

test('steady, alternating and isolated spikes produce no directional false alarms at any cutoff', () => {
    for (const values of [
        Array(40).fill(80),
        Array.from({length: 40}, (_, i) => i % 2 ? 77 : 83),
        Array.from({length: 40}, (_, i) => i % 13 === 3 ? 120 : 80)
    ]) {
        const results = replay(series(values));
        assert.equal(results.filter(result => result.direction !== 0).length, 0);
        const alternating = values[0] !== values[1];
        assert.equal(results.at(-1).status, alternating ? 'unclear' : 'steady');
    }
});

test('usual noise suppresses a small monotonic excursion and an isolated spike preserves a clean slope', () => {
    const noisy = series([...Array.from({length: 23}, (_, i) => i % 2 ? 77 : 83), 80, 80.1, 80.2, 80.3, 80.4, 80.5, 80.6]);
    assert.equal(analyzeRecentTrend(noisy, date(29)).status, 'unclear');
    for (let spike = 0; spike < 7; spike++) {
        const rows = series(Array.from({length: 7}, (_, i) => i + (i === spike ? 100 : 0)));
        assert.equal(analyzeRecentTrend(rows, date(6)).changePerWeek, 7);
    }
});

test('missing dates stay missing and weekly rates use calendar distances across a clock change', () => {
    const days = [26, 28, 29, 32];
    const rows = days.map(day => ({date: date(day), value: 0.5 * (day - 26)})).reverse();
    const result = analyzeRecentTrend(rows, date(32));
    assert.equal(result.recentDays, 4);
    assert.equal(result.provisional, true);
    assert.equal(result.changePerWeek, 3.5);
    assert.equal(result.change, 3);
    assert.equal(analyzeRecentTrend(rows, date(33)).status, 'insufficient');
    assert.equal(analyzeRecentTrend([], date(33)).status, 'insufficient');
    const remoteHistory = series(Array.from({length: 10}, (_, i) => 100 - i));
    assert.equal(analyzeRecentTrend([...remoteHistory, ...days.map(day => ({date: date(day + 20), value: day}))], date(52)).status, 'rising');
});

test('a sustained level shift has a signed measured size, with no projected weekly rate', () => {
    for (const direction of [1, -1]) {
        const rows = series(Array.from({length: 40}, (_, i) => i >= 20 ? 5 + direction : 5));
        const results = replay(rows);
        const status = direction > 0 ? 'stepUp' : 'stepDown';
        assert.equal(results.findIndex(result => result.status === status), 23);
        for (let i = 23; i <= 30; i++) {
            assert.equal(results[i].status, status);
            assert.equal(results[i].change, direction);
            assert.equal(results[i].changePerWeek, null);
            assert.equal(results[i].provisional, i < 26);
        }
        assert.equal(results.at(-1).status, 'steady');
        assert.equal(results.at(-1).change, 0);
    }
});

test('a level shift in continuous measurements tolerates ordinary variation without projecting a weekly rate', () => {
    for (const sign of [-1, 1]) {
        const rows = series(Array.from({length: 35}, (_, i) =>
            60 + (i % 2) * 0.1 + (i >= 20 ? sign * 10 : 0) + (i === 25 ? 0.3 : 0)));
        const results = replay(rows);
        for (let i = 20; i < 23; i++) assert.equal(results[i].direction, 0);
        for (let i = 23; i < 32; i++) {
            assert.equal(results[i].status, sign > 0 ? 'stepUp' : 'stepDown');
            assert.ok(Math.abs(results[i].change - sign * 10) < 0.11);
            assert.equal(results[i].changePerWeek, null);
            assert.equal(results[i].provisional, i < 26);
        }
    }
});

test('quantized ratings can reverse in sustained steps with repeated equal observations', () => {
    const results = replay(series(Array.from({length: 75}, (_, i) => Math.floor(Math.abs(18 - i % 36) / 3))));
    const down = results.slice(36, 54).findIndex(result => result.status === 'turnDown');
    const up = results.slice(54, 72).findIndex(result => result.status === 'turnUp');
    assert.ok(down >= 3 && down <= 8);
    assert.ok(up >= 3 && up <= 8);
    assert.ok(results.slice(54, 72).some(result => result.status === 'turnUp' && !result.provisional));
});

test('alternating ratings with missing days have no false alerts, regardless of record order', () => {
    const rows = series(Array.from({length: 85}, (_, i) => 4 + i % 2)).filter((_, i) => i % 7 !== 1 && i % 11 !== 2);
    assert.ok(replay(rows).every(result => !result.direction));
    for (const row of rows) {
        assert.deepEqual(analyzeRecentTrend(rows, row.date), analyzeRecentTrend([...rows].reverse(), row.date));
    }
});

test('stationary five-level noise rarely signals direction and never signals a reversal in the calibration replay', () => {
    for (const missing of [0, 0.25]) {
        let seed = 7183;
        const random = () => {
            seed = (1664525 * seed + 1013904223) >>> 0;
            return seed / 2 ** 32;
        };
        const rows = [];
        let eligible = 0, signals = 0;
        for (let day = 0; day < 2000; day++) {
            const value = 5 + Math.floor(random() * 5);
            if (random() >= missing) rows.push({date: date(day), value});
            const result = analyzeRecentTrend(rows.slice(-30), date(day));
            if (result.recentDays < 4) continue;
            eligible++;
            if (result.direction) signals++;
            assert.ok(!['turnUp', 'turnDown', 'stepUp', 'stepDown'].includes(result.status));
        }
        assert.ok(signals / eligible < 0.02);
    }
});
