import {t as i18nText} from '../i18n/language.js';
import {macroTargetStatus} from './NutrientTrends.js';

export const macroFields = [
    {key: 'proteinGrams', get label() { return i18nText('Protein'); }, unit: 'g', kind: 'macro', targetKey: 'protein', caloriesPerGram: 4},
    {key: 'carbohydrateGrams', get label() { return i18nText('Carbs'); }, unit: 'g', kind: 'macro', targetKey: 'carbohydrate', caloriesPerGram: 4},
    {key: 'fatGrams', get label() { return i18nText('Fat'); }, unit: 'g', kind: 'macro', targetKey: 'fat', caloriesPerGram: 9}
];

function sumRecordedGrams(values) {
    const known = values.filter(value => value != null);
    return known.length ? known.reduce((sum, grams) => sum + Math.round(grams * 100), 0) / 100 : null;
}

function mealMacro(meal, key) {
    if (meal[key] != null) return {amount: meal[key], partial: false};
    const values = meal.dishes.map(food => food[key]);
    return {amount: sumRecordedGrams(values), partial: !values.length || values.some(value => value == null)};
}

export function macroMealContributions(meals, field) {
    return meals.map(meal => ({
        meal, ...mealMacro(meal, field.key),
        foods: meal.dishes.map(food => ({name: food.name, amount: food[field.key] ?? null}))
            .sort((left, right) => (right.amount ?? -1) - (left.amount ?? -1))
    }));
}

function dailyMacroStatus(row, targetResponse, completed) {
    if (row.value == null || !targetResponse) return null;
    const status = macroTargetStatus([{[row.key]: row.value, macroTargets: targetResponse.macroTargets}], row, targetResponse.overrides?.macros?.fatPercentage);
    const uncertain = row.targetKey === 'protein' ? 'target-missed' : 'target-met';
    return (!completed || row.partial) && status.className === uncertain ? {className: '', label: i18nText('Pending')} : status;
}

export function dailyMacroRows(meals, targetResponse, completed) {
    const rows = macroFields.map(field => {
        const contributions = meals.map(meal => mealMacro(meal, field.key));
        return {...field, value: sumRecordedGrams(contributions.map(group => group.amount)), partial: contributions.some(group => group.partial)};
    });
    const energy = row => Math.round(row.value * 100) * row.caloriesPerGram;
    const total = rows.every(row => row.value != null && !row.partial) ? rows.reduce((sum, row) => sum + energy(row), 0) : null;
    return rows.map(row => ({
        ...row, percentage: total ? Math.round(100 * energy(row) / total) : total,
        status: dailyMacroStatus(row, targetResponse, completed)
    }));
}
