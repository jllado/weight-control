
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {displayNumber} from '../i18n/format.js';
import {BACK_PAIN_AREAS, datedBackPainRecords, backPainDailyAverages} from './BackPainDaily.js';
import {weightedTrendAverage} from './TrendAverage.js';

function periodAverage(days, end) {
    return {days: days.length, average: weightedTrendAverage(days, end, day => day.average)};
}

export function buildBackPainTrends(episodes, date) {
    const end = dayjs(date).format('YYYY-MM-DD');
    const start = dayjs(end).subtract(29, 'day').format('YYYY-MM-DD');
    const previousEnd = dayjs(end).subtract(30, 'day').format('YYYY-MM-DD');
    const previousStart = dayjs(end).subtract(59, 'day').format('YYYY-MM-DD');
    const records = datedBackPainRecords(episodes).filter(record => record.date >= previousStart && record.date <= end);
    const activeAreas = new Set(records.filter(record => record.date >= start && record.severity !== 'NONE').map(record => `${record.region}_${record.side}`));
    const areas = [{value: 'ALL', label: i18nText('Back')}, ...BACK_PAIN_AREAS.filter(area => activeAreas.has(area.value))];
    const rows = areas.map(area => {
        const days = [...backPainDailyAverages(records, area.value).values()];
        const current = periodAverage(days.filter(day => day.date >= start), end);
        const previous = periodAverage(days.filter(day => day.date <= previousEnd), previousEnd);
        return {...area, current, previous, delta: current.average !== null && previous.average !== null ? current.average - previous.average : null};
    });
    return {start, end, previousStart, previousEnd, rows};
}

export function backPainTrendNumber(value) {
    if (value === null) return '—';
    const rounded = Number(value.toFixed(2));
    return rounded === 0 ? '0' : displayNumber(rounded);
}

export function backPainTrendDelta(value) {
    const label = backPainTrendNumber(value);
    return value > 0 && label !== '0' ? `+${label}` : label;
}
