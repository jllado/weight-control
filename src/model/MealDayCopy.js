
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {displayNumber, localizedDay} from '../i18n/format.js';
import {nutritionFields, newNutrientFields} from './Dish.js';

// Copy snapshots bypass normal meal/catalog normalization and portion recalculation.
export function copyFoodSnapshot(food) {
    return {...Object.fromEntries(['name', ...nutritionFields, 'quantity', 'unit', 'fruit', 'nutrientSource', 'nutrientsEstimated',
        ...newNutrientFields.flatMap(field => [field.sourceKey, field.estimatedKey])].map(key => [key, food[key]])), reference: {...food.reference}};
}

export function copyUnitemizedEstimate(meal, source) {
    if (source?.estimatedSaturatedFatGrams == null || meal.dishes.length || (meal.notes || null) !== (source.notes || null)) return;
    if (['calories', 'proteinGrams', 'carbohydrateGrams', 'fatGrams'].every(key => meal[key] === source[key])) {
        meal.estimatedSaturatedFatGrams = source.estimatedSaturatedFatGrams;
        meal.saturatedFatEstimateSource = source.saturatedFatEstimateSource;
    }
}

export function copyMealSnapshot(meal) {
    return {...Object.fromEntries(['mealType', 'mealSequence', 'calories', 'proteinGrams', 'carbohydrateGrams', 'fatGrams', 'durationMinutes', 'notes', 'estimatedSaturatedFatGrams', 'saturatedFatEstimateSource'].map(key => [key, meal[key]])),
        mealTime: meal.mealTime instanceof Date ? dayjs(meal.mealTime).format('HH:mm:ss') : meal.mealTime,
        dishes: meal.dishes.map(copyFoodSnapshot)};
}

export function foodTitle(foods) {
    if (!foods.length) return i18nText('No foods');
    const first = foods.find(food => !/\b(?:salads?|ensaladas?|amanida|amanides)\b/i.test(food.name)) ?? foods[0];
    if (foods.length === 1) return first.name;
    return i18nText(foods.length === 2 ? '{0} + {1} food' : '{0} + {1} foods', first.name, foods.length - 1);
}

export function preloadDate(date) {
    return localizedDay(date).format('ddd, DD/MM/YYYY');
}

export function previousDays(meals, targetDate) {
    const days = new Map();
    meals.filter(meal => dayjs(meal.date).isBefore(targetDate, 'day')).forEach(meal => {
        const date = dayjs(meal.date).format('YYYY-MM-DD');
        if (!days.has(date)) days.set(date, []);
        days.get(date).push(meal);
    });
    return [...days.entries()].sort(([left], [right]) => right.localeCompare(left)).slice(0, 14).map(([date, entries]) => {
        const title = foodTitle(entries.flatMap(meal => meal.dishes));
        const calories = entries.reduce((sum, meal) => sum + meal.calories, 0);
        const dateFormat = preloadDate(date);
        return {date, dateFormat, title, calories, meals: entries, label: i18nText('{0} · {1} · {2} kcal', title, dateFormat, displayNumber(calories))};
    });
}
