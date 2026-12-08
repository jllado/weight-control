
import {t as i18nText} from '../i18n/language.js';
import {dashboardStatusRoute} from './DashboardNavigation.js';
import {madridDate} from './PlanningWeek.js';
import dayjs from 'dayjs';
import {getMoodPeriodOption} from './Mood.js';

export const BACK_REGIONS = [
    {value: 'UPPER', get label() { return i18nText('Upper'); }},
    {value: 'MIDDLE', get label() { return i18nText('Middle'); }},
    {value: 'LOWER', get label() { return i18nText('Lower'); }}
];

export const BACK_SIDES = [
    {value: 'LEFT', get label() { return i18nText('Left'); }},
    {value: 'CENTER', get label() { return i18nText('Center'); }},
    {value: 'RIGHT', get label() { return i18nText('Right'); }}
];

export const BACK_PAIN_SEVERITIES = [
    {value: 'NONE', get label() { return i18nText('No pain'); }, className: 'perfect', rank: 0},
    {value: 'MILD', get label() { return i18nText('Mild'); }, className: 'good', rank: 1},
    {value: 'MODERATE', get label() { return i18nText('Moderate'); }, className: 'normal', rank: 2},
    {value: 'SEVERE', get label() { return i18nText('Severe'); }, className: 'fail', rank: 3},
    {value: 'EXTREME', get label() { return i18nText('Extreme'); }, className: 'bad', rank: 4}
];

const NO_BACK_PAIN = {value: null, get label() { return i18nText('None'); }, className: 'perfect', rank: 0};

export default class BackPainEpisode {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.id = source.id;
        this.date = new Date(source.date);
        this.dateFormat = source.dateFormat || dayjs(this.date).format('DD/MM/YYYY');
        this.time = source.time;
        this.timeFormat = source.timeFormat;
        this.period = source.period;
        this.region = source.region;
        this.side = source.side;
        this.severity = source.severity;
        this.note = source.note;
    }

    toObject() {
        return {
            id: this.id,
            date: this.date,
            period: this.period,
            region: this.region,
            side: this.side,
            severity: this.severity,
            note: this.note
        };
    }
}

export function backPainSaveDestination(episode, dashboardDate) {
    return madridDate(episode.date) === dashboardDate
        ? dashboardStatusRoute(dashboardDate)
        : {path: '/back', state: {savedBackPainId: episode.id}};
}

export function getBackPainSeverityOption(value) {
    return value === null ? NO_BACK_PAIN : BACK_PAIN_SEVERITIES.find(option => option.value === value);
}

export function getBackPainSeverityRank(value) {
    return getBackPainSeverityOption(value).rank;
}

export function formatBackPainSeverity(value) {
    return getBackPainSeverityOption(value).label;
}

export function formatBackPainPeriod(value) {
    return value === null ? i18nText('Period not recorded') : getMoodPeriodOption(value).label;
}

export function formatBackPainLocation(episode) {
    if (episode.severity === 'NONE') {
        return i18nText('Not applicable');
    }
    const region = BACK_REGIONS.find(option => option.value === episode.region).label;
    if (!episode.side) {
        return i18nText('{0} — side not recorded', region);
    }
    const side = BACK_SIDES.find(option => option.value === episode.side).label;
    return `${region} ${side}`;
}

export function formatBackPainTime(episode) {
    return episode.timeFormat || i18nText('Time not recorded');
}
