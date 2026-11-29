
import {t as i18nText} from '../i18n/language.js';
export const UserSex = {
    MALE: 'MALE',
    FEMALE: 'FEMALE'
};

export const UserFitnessLevel = {
    SEDENTARY: 'SEDENTARY',
    LOW_ACTIVE: 'LOW_ACTIVE',
    ACTIVE: 'ACTIVE',
    VERY_ACTIVE: 'VERY_ACTIVE'
};

export const userSexOptions = [
    {get label() { return i18nText('Male'); }, value: UserSex.MALE},
    {get label() { return i18nText('Female'); }, value: UserSex.FEMALE}
];

export const userFitnessLevelOptions = [
    {get label() { return i18nText('Sedentary'); }, value: UserFitnessLevel.SEDENTARY},
    {get label() { return i18nText('Low Active'); }, value: UserFitnessLevel.LOW_ACTIVE},
    {get label() { return i18nText('Active'); }, value: UserFitnessLevel.ACTIVE},
    {get label() { return i18nText('Very Active'); }, value: UserFitnessLevel.VERY_ACTIVE}
];

export const medicationOptions = [
    {get label() { return i18nText('No'); }, value: false},
    {get label() { return i18nText('Yes'); }, value: true}
];

export const typicalCaloriesDays = [
    'saturday',
    'sunday',
    'monday',
    'tuesday',
    'wednesday',
    'thursday',
    'friday'
];

export const calorieShortcutOptions = [
    {key: 'onPlan', get label() { return i18nText('On plan'); }},
    {key: 'flexible', get label() { return i18nText('Flexible'); }},
    {key: 'offPlan', get label() { return i18nText('Off plan'); }},
    {key: 'binge', get label() { return i18nText('Binge'); }}
];

function toTypicalCalories(source) {
    return {
        saturday: source?.saturday ?? null,
        sunday: source?.sunday ?? null,
        monday: source?.monday ?? null,
        tuesday: source?.tuesday ?? null,
        wednesday: source?.wednesday ?? null,
        thursday: source?.thursday ?? null,
        friday: source?.friday ?? null
    };
}

function toCalorieShortcuts(source) {
    return {
        onPlan: source?.onPlan ?? null,
        flexible: source?.flexible ?? null,
        offPlan: source?.offPlan ?? null,
        binge: source?.binge ?? null
    };
}

export default class UserProfile {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.planningWeekChanges = source.planningWeekChanges || [];
        this.birthDate = source.birthDate ? new Date(source.birthDate) : null;
        this.heightCm = source.heightCm ?? null;
        this.inShapeBodyFatLimit = source.inShapeBodyFatLimit ?? 17;
        this.sex = source.sex ?? null;
        this.fitnessLevel = source.fitnessLevel ?? null;
        this.takesMedication = source.takesMedication ?? false;
        this.weeklyAverageCalorieMaximum = source.weeklyAverageCalorieMaximum ?? null;
        this.typicalCaloriesPerDay = toTypicalCalories(source.typicalCaloriesPerDay);
        this.calorieShortcuts = toCalorieShortcuts(source.calorieShortcuts);
    }

    toObject() {
        return {
            planningWeekChanges: this.planningWeekChanges,
            birthDate: this.birthDate,
            heightCm: this.heightCm,
            inShapeBodyFatLimit: this.inShapeBodyFatLimit,
            sex: this.sex,
            fitnessLevel: this.fitnessLevel,
            takesMedication: this.takesMedication,
            weeklyAverageCalorieMaximum: this.weeklyAverageCalorieMaximum,
            typicalCaloriesPerDay: {...this.typicalCaloriesPerDay},
            calorieShortcuts: {...this.calorieShortcuts}
        };
    }
}
