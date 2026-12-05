import dayjs from 'dayjs';
import {madridDate} from './PlanningWeek';
import {sleepClockMinutes} from './SleepClock';
import summaryService from '../services/MeasuresSummaryService';

export function recentRecords(records, asOf) {
    const start = dayjs(asOf).subtract(29, 'day').format('YYYY-MM-DD');
    return records.map(record => ({date: madridDate(record.date), record})).filter(day => day.date >= start && day.date <= asOf);
}

// Each recorded date has one vote, including days with several mood check-ins.
export function dailyObservations(datedRecords, readValue) {
    const days = new Map();
    for (const {date, record} of datedRecords) {
        const value = readValue(record);
        if (!Number.isFinite(value)) continue;
        const day = days.get(date) ?? {sum: 0, count: 0};
        day.sum += value;
        day.count++;
        days.set(date, day);
    }
    return Array.from(days, ([date, day]) => ({date, value: day.sum / day.count}));
}

const minutes = seconds => seconds == null ? null : seconds / 60;
export const sleepTrendFields = {
    'Total Sleep': {unit: 'min', value: s => minutes(s.totalSleepDuration)},
    'Time in bed': {unit: 'min', value: s => minutes(s.timeInBedSeconds())},
    'Deep Sleep': {unit: 'min', value: s => minutes(s.deepSleepDuration)},
    'REM Sleep': {unit: 'min', value: s => minutes(s.remSleepDuration)},
    'Light Sleep': {unit: 'min', value: s => minutes(s.lightSleepDuration)},
    'Awake Time': {unit: 'min', value: s => minutes(s.awakeTime)},
    'Average Heart Rate': {unit: 'bpm', value: s => s.averageHeartRate},
    'Average HRV': {unit: 'ms', value: s => s.averageHrv},
    'Bedtime': {unit: 'min', value: s => s.bedtimeStart && summaryService.get_bedtime_start_minutes(s.bedtimeStart, s.bedtimeStartOffsetSeconds)},
    'Wake time': {unit: 'min', value: s => s.bedtimeEnd && sleepClockMinutes(s.bedtimeEnd, s.bedtimeEndOffsetSeconds)}
};
