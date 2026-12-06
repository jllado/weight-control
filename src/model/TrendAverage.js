import dayjs from 'dayjs';
import {madridDate} from './PlanningWeek.js';

export const TREND_WINDOW_DAYS = 30;

const dateKey = date => typeof date === 'string' ? date : madridDate(date);

export function previousTrendEnd(end, periods = 1) {
    return dayjs(dateKey(end)).subtract(TREND_WINDOW_DAYS * periods, 'day').format('YYYY-MM-DD');
}

export function trendWeight(date, end) {
    const age = (Date.parse(dateKey(end)) - Date.parse(dateKey(date))) / 86400000;
    if (!(age >= 0 && age < TREND_WINDOW_DAYS)) return 0;
    if (age < 7) return 15;
    return age < 25 ? 10 : 5;
}

export function weightedTrendAverage(rows, end, valueOf = row => row.value) {
    let total = 0, weights = 0;
    const endKey = dateKey(end);
    for (const row of rows) {
        const value = valueOf(row);
        if (!Number.isFinite(value)) continue;
        const weight = trendWeight(row.date, endKey);
        total += value * weight;
        weights += weight;
    }
    return weights ? total / weights : null;
}
