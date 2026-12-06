
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {sleepClock, sleepMidpointMinutes} from './SleepClock.js';
import {weightedTrendAverage} from './TrendAverage.js';

export const MIN_TIME_IN_BED_SECONDS = 7 * 60 * 60;
export const MIN_TOTAL_SLEEP_SECONDS = 6 * 60 * 60;
const MIN_SLEEP_EFFICIENCY_PERCENTAGE = 85;
const MAX_SLEEP_MIDPOINT_DEVIATION_MINUTES = 60;
const MINUTES_PER_DAY = 24 * 60;
export const SleepStatus = {
    BAD: {name: 'BAD', className: 'bad'},
    POOR: {name: 'POOR', className: 'fail'},
    FAIR: {name: 'FAIR', className: 'normal'},
    GOOD: {name: 'GOOD', className: 'good'},
    EXCELLENT: {name: 'EXCELLENT', className: 'perfect'}
};

const SLEEP_STATUS_BY_SCORE = [SleepStatus.BAD, SleepStatus.POOR, SleepStatus.FAIR, SleepStatus.GOOD, SleepStatus.EXCELLENT];

export default class Sleep {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.id = source.id;
        this.date = new Date(source.date);
        this.dateFormat = source.dateFormat || dayjs(this.date).format('DD/MM/YYYY');
        this.bedtimeStart = source.bedtimeStart == null ? null : new Date(source.bedtimeStart);
        this.bedtimeEnd = source.bedtimeEnd == null ? null : new Date(source.bedtimeEnd);
        this.bedtimeStartOffsetSeconds = source.bedtimeStartOffsetSeconds;
        this.bedtimeEndOffsetSeconds = source.bedtimeEndOffsetSeconds;
        this.bedtimeStartFormat = source.bedtimeStartFormat || (this.bedtimeStart ? sleepClock(this.bedtimeStart, this.bedtimeStartOffsetSeconds).format('DD/MM/YYYY HH:mm') : '-');
        this.bedtimeEndFormat = source.bedtimeEndFormat || (this.bedtimeEnd ? sleepClock(this.bedtimeEnd, this.bedtimeEndOffsetSeconds).format('DD/MM/YYYY HH:mm') : '-');
        this.totalSleepDuration = source.totalSleepDuration;
        this.deepSleepDuration = source.deepSleepDuration;
        this.remSleepDuration = source.remSleepDuration;
        this.lightSleepDuration = source.lightSleepDuration;
        this.awakeTime = source.awakeTime;
        this.averageHeartRate = source.averageHeartRate == null ? null : this.round(source.averageHeartRate);
        this.averageHrv = source.averageHrv;
    }

    round(value) {
        return Math.round(Number(value) * 100) / 100;
    }

    totalSleepDurationFormat() {
        return formatDuration(this.totalSleepDuration);
    }

    totalBedtimeFormat() {
        return formatDuration(this.timeInBedSeconds());
    }

    timeInBedSeconds() {
        if (this.bedtimeStart === null || this.bedtimeEnd === null) {
            return null;
        }
        return durationInSeconds(this.bedtimeStart, this.bedtimeEnd);
    }

    meetsTimeInBedGoal() {
        const seconds = this.timeInBedSeconds();
        return seconds === null ? null : seconds >= MIN_TIME_IN_BED_SECONDS;
    }

    meetsTotalSleepGoal() {
        return this.totalSleepDuration == null ? null : this.totalSleepDuration >= MIN_TOTAL_SLEEP_SECONDS;
    }

    totalSleepGoalDeficitFormat() {
        return formatSleepGoalDeficit(this.totalSleepDuration, MIN_TOTAL_SLEEP_SECONDS);
    }

    totalSleepGoalDeficitAccessibleLabel() {
        return formatSleepGoalDeficitAccessibleLabel(this.totalSleepDuration, MIN_TOTAL_SLEEP_SECONDS, 'total sleep');
    }

    timeInBedGoalDeficitFormat() {
        return formatSleepGoalDeficit(this.timeInBedSeconds(), MIN_TIME_IN_BED_SECONDS);
    }

    timeInBedGoalDeficitAccessibleLabel() {
        return formatSleepGoalDeficitAccessibleLabel(this.timeInBedSeconds(), MIN_TIME_IN_BED_SECONDS, 'in-bed');
    }

    meetsNightlySleepGoals() {
        const timeInBedMet = this.meetsTimeInBedGoal();
        const totalSleepMet = this.meetsTotalSleepGoal();
        return timeInBedMet === null || totalSleepMet === null ? null : timeInBedMet && totalSleepMet;
    }

    deepSleepDurationFormat() {
        return formatDuration(this.deepSleepDuration);
    }

    remSleepDurationFormat() {
        return formatDuration(this.remSleepDuration);
    }

    lightSleepDurationFormat() {
        return formatDuration(this.lightSleepDuration);
    }

    awakeTimeFormat() {
        return formatDuration(this.awakeTime);
    }

    bedtimeWindowFormat() {
        if (this.bedtimeStart === null || this.bedtimeEnd === null) {
            return 'Not recorded';
        }
        return `${sleepClock(this.bedtimeStart, this.bedtimeStartOffsetSeconds).format('DD/MM HH:mm')} - ${sleepClock(this.bedtimeEnd, this.bedtimeEndOffsetSeconds).format('DD/MM HH:mm')}`;
    }

    heartRateFormat() {
        return `${this.round(this.averageHeartRate)} bpm`;
    }

    hrvFormat() {
        return `${this.averageHrv} ms`;
    }

    toObject() {
        return {
            id: this.id,
            date: this.date,
            bedtimeStart: this.bedtimeStart,
            bedtimeEnd: this.bedtimeEnd,
            bedtimeStartOffsetSeconds: this.bedtimeStartOffsetSeconds,
            bedtimeEndOffsetSeconds: this.bedtimeEndOffsetSeconds,
            totalSleepDuration: this.totalSleepDuration,
            deepSleepDuration: this.deepSleepDuration,
            remSleepDuration: this.remSleepDuration,
            lightSleepDuration: this.lightSleepDuration,
            awakeTime: this.awakeTime,
            averageHeartRate: this.averageHeartRate,
            averageHrv: this.averageHrv
        };
    }
}

export function formatDuration(seconds) {
    if (seconds === null || seconds === undefined) {
        return '-';
    }
    return `${(seconds / 3600).toFixed(1)} h`;
}

export function roundedSleepMinutes(seconds) {
    return seconds == null ? null : Math.sign(seconds) * Math.round(Math.abs(seconds) / 60);
}

export function formatSleepDuration(seconds, signed = false) {
    const signedMinutes = roundedSleepMinutes(seconds);
    if (signedMinutes === null) return 'Not recorded';
    const minutes = Math.abs(signedMinutes);
    const hours = Math.floor(minutes / 60);
    const remainder = minutes % 60;
    const parts = [];
    if (hours) parts.push(`${hours} h`);
    if (remainder || !hours) parts.push(`${remainder} min`);
    const sign = signedMinutes < 0 ? '−' : signed && signedMinutes > 0 ? '+' : '';
    return sign + parts.join(' ');
}

export function formatTimeInBedAverage(seconds) {
    return seconds === null ? 'Not enough data' : formatDuration(seconds);
}

export function formatTimeInBedChange(seconds) {
    if (seconds === null) {
        return '';
    }
    const minutes = Math.round(Math.abs(seconds) / 60);
    const sign = minutes === 0 ? '' : seconds > 0 ? '+' : '-';
    return `${sign}${minutes} min`;
}

export function formatTimeOfDayFromMinutes(value) {
    if (value === null || value === undefined) {
        return '-';
    }
    const normalized = ((Math.round(value) % 1440) + 1440) % 1440;
    const hours = Math.floor(normalized / 60);
    const minutes = normalized % 60;
    return `${String(hours).padStart(2, '0')}:${String(minutes).padStart(2, '0')}`;
}

export function getSleepStatus(sleeps, end) {
    const nights = sleeps.map(sleep => ({
        date: sleep.date,
        asleep: sleep.totalSleepDuration,
        inBed: durationInSeconds(sleep.bedtimeStart, sleep.bedtimeEnd),
        midpoint: sleepMidpointMinutes(sleep.bedtimeStart, sleep.bedtimeEnd, sleep.bedtimeStartOffsetSeconds, sleep.bedtimeEndOffsetSeconds)
    }));
    const mean = valueOf => end === undefined ? average(nights.map(valueOf)) : weightedTrendAverage(nights, end, valueOf);
    const averageTimeInBed = mean(night => night.inBed);
    const averageTotalSleep = mean(night => night.asleep);
    const averageEfficiencyPercentage = mean(night => night.asleep * 100 / night.inBed);
    const midpointDeviation = getSleepMidpointDeviation(mean);
    const criteria = [
        {key: 'timeInBed', label: i18nText('Time in bed'), value: averageTimeInBed, threshold: MIN_TIME_IN_BED_SECONDS, unit: 's', comparison: '>='},
        {key: 'totalSleep', label: i18nText('Total sleep'), value: averageTotalSleep, threshold: MIN_TOTAL_SLEEP_SECONDS, unit: 's', comparison: '>='},
        {key: 'efficiency', label: i18nText('Efficiency'), value: averageEfficiencyPercentage, threshold: MIN_SLEEP_EFFICIENCY_PERCENTAGE, unit: '%', comparison: '>='},
        {key: 'midpointDeviation', label: i18nText('Midpoint consistency'), value: midpointDeviation, threshold: MAX_SLEEP_MIDPOINT_DEVIATION_MINUTES, unit: 'min', comparison: '<'}
    ].map(criterion => ({...criterion, met: criterion.comparison === '>=' ? criterion.value >= criterion.threshold : criterion.value < criterion.threshold}));
    const score = criteria.filter(criterion => criterion.met).length;
    return {...SLEEP_STATUS_BY_SCORE[score], score, criteria};
}

function formatSleepGoalDeficit(seconds, minimum) {
    const minutes = sleepGoalDeficitMinutes(seconds, minimum);
    return minutes === null ? null : `-${minutes}`;
}

function formatSleepGoalDeficitAccessibleLabel(seconds, minimum, metric) {
    const minutes = sleepGoalDeficitMinutes(seconds, minimum);
    if (minutes === null) return null;
    return i18nText('{0} {1} below the {2} goal', minutes, i18nText(minutes === 1 ? 'minute' : 'minutes'), i18nText(metric));
}

export function sleepGoalDeficitMinutes(seconds, minimum) {
    if (seconds == null || seconds >= minimum) return null;
    return Math.ceil((minimum - seconds) / 60);
}

function durationInSeconds(start, end) {
    return (end.getTime() - start.getTime()) / 1000;
}

function getSleepMidpointDeviation(mean) {
    const angle = night => night.midpoint * 2 * Math.PI / MINUTES_PER_DAY;
    const meanAngle = Math.atan2(mean(night => Math.sin(angle(night))), mean(night => Math.cos(angle(night))));
    const meanMinutes = ((meanAngle * MINUTES_PER_DAY / (2 * Math.PI)) + MINUTES_PER_DAY) % MINUTES_PER_DAY;
    return Math.sqrt(mean(night => {
        const deviation = (((night.midpoint - meanMinutes + MINUTES_PER_DAY / 2) % MINUTES_PER_DAY + MINUTES_PER_DAY) % MINUTES_PER_DAY) - MINUTES_PER_DAY / 2;
        return deviation * deviation;
    }));
}

function average(values) {
    return values.reduce((total, value) => total + value, 0) / values.length;
}
