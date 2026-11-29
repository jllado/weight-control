
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {formatNutritionValue} from './Dish';

export const MealType = {
    BREAKFAST: 'BREAKFAST',
    LUNCH: 'LUNCH',
    DINNER: 'DINNER',
    SNACK: 'SNACK'
};

export const MealSource = {
    MANUAL: 'MANUAL',
    GPT_IMAGE_ESTIMATE: 'GPT_IMAGE_ESTIMATE'
};

export const mealTypeOptions = [
    {get label() { return i18nText('Breakfast'); }, value: MealType.BREAKFAST},
    {get label() { return i18nText('Lunch'); }, value: MealType.LUNCH},
    {get label() { return i18nText('Dinner'); }, value: MealType.DINNER},
    {get label() { return i18nText('Snack'); }, value: MealType.SNACK}
];

export function formatMealType(mealType, mealSequence) {
    const label = mealTypeOptions.find(option => option.value === mealType).label;
    return mealType === MealType.SNACK ? `${label} ${mealSequence}` : label;
}

export default class Meal {

    constructor(source) {
        if (source === undefined) {
            return;
        }
        this.id = source.id;
        this.date = dayjs(source.date).toDate();
        this.dateFormat = source.dateFormat || dayjs(this.date).format('DD/MM/YYYY');
        this.mealType = source.mealType;
        this.mealSequence = source.mealSequence;
        this.durationMinutes = source.durationMinutes;
        this.mealTime = source.mealTime ? dayjs(`1970-01-01T${source.mealTime}`).toDate() : null;
        this.calories = source.calories;
        this.proteinGrams = source.proteinGrams;
        this.carbohydrateGrams = source.carbohydrateGrams;
        this.fatGrams = source.fatGrams;
        this.estimatedSaturatedFatGrams = source.estimatedSaturatedFatGrams;
        this.saturatedFatEstimateSource = source.saturatedFatEstimateSource;
        this.notes = source.notes;
        this.rating = source.rating ?? null;
        this.ratingExplanation = source.ratingExplanation;
        this.source = source.source;
        this.dishes = (source.dishes || []).map(dish => ({...dish}));
    }

    label() {
        return formatMealType(this.mealType, this.mealSequence);
    }

    macroSummary() {
        const totalMacroCalories = this.proteinGrams * 4 + this.carbohydrateGrams * 4 + this.fatGrams * 9;
        const formatMacro = (label, grams, caloriesPerGram) => this.proteinGrams === null || this.carbohydrateGrams === null || this.fatGrams === null
            ? `${label} ${formatNutritionValue(grams)} g`
            : `${label} ${formatNutritionValue(grams)} g (${totalMacroCalories === 0 ? 0 : Math.round(grams * caloriesPerGram * 100 / totalMacroCalories)}%)`;
        return [
            this.proteinGrams === null ? null : formatMacro('P', this.proteinGrams, 4),
            this.carbohydrateGrams === null ? null : formatMacro('C', this.carbohydrateGrams, 4),
            this.fatGrams === null ? null : formatMacro('F', this.fatGrams, 9)
        ].filter(value => value).join(' · ');
    }

    mealTimeFormat() {
        return this.mealTime ? dayjs(this.mealTime).format('HH:mm') : '—';
    }

    sourceLabel() {
        return this.source === MealSource.GPT_IMAGE_ESTIMATE ? i18nText('GPT image estimate') : i18nText('Manual');
    }

    toObject() {
        return {
            id: this.id,
            date: this.date,
            mealType: this.mealType,
            calories: this.calories,
            proteinGrams: this.proteinGrams,
            carbohydrateGrams: this.carbohydrateGrams,
            fatGrams: this.fatGrams,
            estimatedSaturatedFatGrams: this.estimatedSaturatedFatGrams,
            saturatedFatEstimateSource: this.saturatedFatEstimateSource,
            mealTime: this.mealTime,
            durationMinutes: this.durationMinutes,
            notes: this.notes,
            dishes: this.dishes
        };
    }
}
