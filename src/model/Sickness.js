
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';

const SICKNESS_TYPE_OPTIONS = [
    {value: 'COLD', get label() { return i18nText('Cold'); }},
    {value: 'FLU', get label() { return i18nText('Flu'); }},
    {value: 'COVID', get label() { return i18nText('Covid'); }},
    {value: 'FEVER', get label() { return i18nText('Fever'); }},
    {value: 'SORE_THROAT', get label() { return i18nText('Sore throat'); }},
    {value: 'COUGH', get label() { return i18nText('Cough'); }},
    {value: 'SINUS_CONGESTION', get label() { return i18nText('Sinus congestion'); }},
    {value: 'ALLERGIES', get label() { return i18nText('Allergies'); }},
    {value: 'HEADACHE', get label() { return i18nText('Headache'); }},
    {value: 'MIGRAINE', get label() { return i18nText('Migraine'); }},
    {value: 'STOMACHACHE', get label() { return i18nText('Stomachache'); }},
    {value: 'NAUSEA', get label() { return i18nText('Nausea'); }},
    {value: 'DIARRHEA', get label() { return i18nText('Diarrhea'); }},
    {value: 'CONSTIPATION', get label() { return i18nText('Constipation'); }},
    {value: 'ACID_REFLUX', get label() { return i18nText('Acid reflux'); }},
    {value: 'FATIGUE', get label() { return i18nText('Fatigue'); }},
    {value: 'DIZZINESS', get label() { return i18nText('Dizziness'); }},
    {value: 'LOWER_BACK_PAIN', get label() { return i18nText('Lower back pain'); }},
    {value: 'MIDDLE_BACK_PAIN', get label() { return i18nText('Middle back pain'); }},
    {value: 'UPPER_BACK_PAIN', get label() { return i18nText('Upper back pain'); }},
    {value: 'NECK_PAIN', get label() { return i18nText('Neck pain'); }},
    {value: 'MUSCLE_SORENESS', get label() { return i18nText('Muscle soreness'); }},
    {value: 'JOINT_PAIN', get label() { return i18nText('Joint pain'); }},
    {value: 'INJURY', get label() { return i18nText('Injury'); }},
    {value: 'CRAMPS', get label() { return i18nText('Cramps'); }},
    {value: 'TOOTHACHE', get label() { return i18nText('Toothache'); }},
    {value: 'EARACHE', get label() { return i18nText('Earache'); }},
    {value: 'EYE_IRRITATION', get label() { return i18nText('Eye irritation'); }},
    {value: 'SKIN_RASH', get label() { return i18nText('Skin rash'); }},
    {value: 'GENERAL_DISCOMFORT', get label() { return i18nText('General discomfort'); }}
];

const SICKNESS_SEVERITY_OPTIONS = [
    {value: 'LOW', get label() { return i18nText('Low'); }},
    {value: 'MEDIUM', get label() { return i18nText('Medium'); }},
    {value: 'HIGH', get label() { return i18nText('High'); }}
];

export default class Sickness {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.id = source.id;
        this.date = new Date(source.date);
        this.dateFormat = source.dateFormat || dayjs(this.date).format('DD/MM/YYYY');
        this.type = source.type;
        this.severity = source.severity;
        this.note = source.note;
    }

    typeLabel() {
        return getSicknessTypeOption(this.type).label;
    }

    severityLabel() {
        return getSicknessSeverityOption(this.severity).label;
    }

    toObject() {
        return {
            id: this.id,
            date: this.date,
            type: this.type,
            severity: this.severity,
            note: this.note
        };
    }
}

export function getSicknessTypeOption(value) {
    return SICKNESS_TYPE_OPTIONS.find(option => option.value === value) || SICKNESS_TYPE_OPTIONS[0];
}

export function getSicknessTypeOptions() {
    return SICKNESS_TYPE_OPTIONS;
}

export function getSicknessSeverityOption(value) {
    return SICKNESS_SEVERITY_OPTIONS.find(option => option.value === value) || SICKNESS_SEVERITY_OPTIONS[0];
}

export function getSicknessSeverityOptions() {
    return SICKNESS_SEVERITY_OPTIONS;
}
