import {t as i18nText} from '../i18n/language.js';
const labels = {
    RECOVERY_STRAIN: 'Recovery strain', SLEEP_DISRUPTION: 'Disrupted sleep',
    MOOD_DECLINE: 'Lower mood', ROUTINE_DISRUPTION: 'Disrupted routines',
    NUTRITION_IMBALANCE: 'Nutrition imbalance', TRAINING_STRAIN: 'Training strain',
    PAIN_INCREASE: 'Increased pain', HEALTH_CHANGE: 'Health change',
    BLOOD_PRESSURE_TREND: 'Blood pressure trend', WEIGHT_TREND: 'Weight trend'
};

export function warningLabel(type) { return i18nText(labels[type]); }

export default class CoachWarning {
    constructor(data) { Object.assign(this, data); }
    get label() { return warningLabel(this.type); }
}
