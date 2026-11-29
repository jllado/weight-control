
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';

const HEALTH_CONSTRAINT_TYPE_OPTIONS = [
    {value: 'INJURY', get label() { return i18nText('Injury'); }},
    {value: 'CLINICIAN_GUIDANCE', get label() { return i18nText('Clinician guidance'); }},
    {value: 'MEDICATION', get label() { return i18nText('Medication'); }},
    {value: 'ALLERGY', get label() { return i18nText('Allergy'); }},
    {value: 'DIETARY', get label() { return i18nText('Dietary'); }},
    {value: 'OTHER', get label() { return i18nText('Other'); }}
];

const HEALTH_CONSTRAINT_SOURCE_OPTIONS = [
    {value: 'SELF_REPORTED', get label() { return i18nText('Self-reported'); }},
    {value: 'DOCTOR', get label() { return i18nText('Doctor'); }},
    {value: 'PHYSIOTHERAPIST', get label() { return i18nText('Physiotherapist'); }},
    {value: 'OTHER_CLINICIAN', get label() { return i18nText('Other clinician'); }}
];

export default class HealthConstraint {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.id = source.id;
        this.type = source.type;
        this.title = source.title;
        this.details = source.details;
        this.source = source.source;
        this.startDate = toDate(source.startDate);
        this.endDate = source.endDate ? toDate(source.endDate) : null;
        this.active = source.active;
    }

    typeLabel() {
        return HEALTH_CONSTRAINT_TYPE_OPTIONS.find(option => option.value === this.type).label;
    }

    sourceLabel() {
        return HEALTH_CONSTRAINT_SOURCE_OPTIONS.find(option => option.value === this.source).label;
    }

    status() {
        if (!this.active) {
            return i18nText('Inactive');
        }
        if (dayjs(this.startDate).isAfter(dayjs(), 'day')) {
            return i18nText('Upcoming');
        }
        if (this.endDate && dayjs(this.endDate).isBefore(dayjs(), 'day')) {
            return i18nText('Expired');
        }
        return i18nText('Active');
    }

    dateRange() {
        const start = dayjs(this.startDate).format('DD/MM/YYYY');
        return this.endDate ? `${start}–${dayjs(this.endDate).format('DD/MM/YYYY')}` : i18nText('{0}–ongoing', start);
    }

    toObject() {
        return {
            id: this.id,
            type: this.type,
            title: this.title,
            details: this.details,
            source: this.source,
            startDate: this.startDate,
            endDate: this.endDate,
            active: this.active
        };
    }
}

function toDate(value) {
    return value instanceof Date ? value : new Date(`${value}T12:00:00`);
}

export function getHealthConstraintTypeOptions() {
    return HEALTH_CONSTRAINT_TYPE_OPTIONS;
}

export function getHealthConstraintSourceOptions() {
    return HEALTH_CONSTRAINT_SOURCE_OPTIONS;
}
