import assert from 'node:assert/strict';
import {test} from 'node:test';
import {formatMadridWorkoutEnd} from '../../src/model/WorkoutTiming.js';

test('editor and legacy draft dates show the finish date only when a workout crosses midnight', () => {
    const previousZone = process.env.TZ;
    try {
        process.env.TZ = 'Europe/Madrid';
        const selected = new Date(2026, 10, 29);
        for (const date of [selected, selected.toISOString(), '2026-11-29']) {
            assert.equal(formatMadridWorkoutEnd('2026-11-29T09:00:00Z', date), '10:00');
            assert.equal(formatMadridWorkoutEnd('2026-11-29T23:02:00Z', date), '30/11/2026 00:02');
        }
    } finally {
        if (previousZone === undefined) delete process.env.TZ;
        else process.env.TZ = previousZone;
    }
});
