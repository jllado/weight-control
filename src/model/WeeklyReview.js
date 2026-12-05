import {getSicknessSeverityOptions, getSicknessTypeOptions} from './Sickness.js';
import {displayNumber} from '../i18n/format.js';

import {displayLanguage, t as i18nText} from '../i18n/language.js';
const neutral = '#486277';
export const weeklyReading = value => value == null ? i18nText('Not recorded') :
    i18nText(value.replace(/^(Not available|Unavailable|No disponible)(?=$| · )/, 'Not recorded'));
const missingReading = value => ['Not recorded', 'Sin registrar', i18nText('Not recorded')].includes(value);
const format = (value, places = 1) => value == null ? i18nText('Not recorded') : displayNumber(value, {maximumFractionDigits: places, minimumFractionDigits: places});
const delta = (current, previous, unit, places) => {
    if (current == null || previous == null) return null;
    const difference = Number((current - previous).toFixed(places));
    return {text: `${difference > 0 ? '+' : ''}${format(difference, places)} ${i18nText(unit)}`.trim(), color: neutral};
};
export function weeklyClassification(value, type, rules, goals = null, sleepScore = null) {
    if (value == null || !rules) return null;
    if (type === 'bodyFat') {
        const stages = rules.bodyFatStages;
        if (!stages?.length) return goals?.inShapeBodyFatLimit == null ? null : value <= goals.inShapeBodyFatLimit ? {label: i18nText('Goal met'), color: '#287d4b'} : {label: i18nText('Above goal'), color: '#b33b35'};
        return stages.find(stage => value > stage.threshold) || {label: i18nText('Not classified'), color: neutral};
    }
    if (type === 'sleep') return (sleepScore == null ? null : rules.sleepStages?.find(stage => sleepScore >= stage.threshold)) || (rules.sleepMinimumSeconds == null ? null : value >= rules.sleepMinimumSeconds ? {label: i18nText('Goal met'), color: '#287d4b'} : {label: i18nText('Below goal'), color: '#b33b35'});
    if (type === 'pressure') return rules.bloodPressureStages?.find(stage => stage.systolicAbove == null && stage.diastolicAbove == null || stage.systolicAbove != null && value.systolic > stage.systolicAbove || stage.diastolicAbove != null && value.diastolic > stage.diastolicAbove) || null;
    if (type === 'mood') return value >= rules.moodGoodMinimum ? {label: i18nText('Good'), color: '#287d4b'} : value >= rules.moodNeutralMinimum ? {label: i18nText('Neutral'), color: neutral} : {label: i18nText('Low'), color: '#b33b35'};
    return null;
}
export function weeklyMeasurementGroups(snapshot, weightChange) {
    const periods = [snapshot.progress.currentPeriod, snapshot.progress.previousComparablePeriod, snapshot.progress.yearAgoComparablePeriod];
    const rules = snapshot.emailGoals?.rules;
    const row = (label, read, unit, places = 1, type = null, coverage = null) => {
        const values = periods.map(read);
        return {label: i18nText(label), cells: periods.map((period, index) => ({value: format(values[index], places), unit: values[index] == null ? '' : i18nText(unit),
            status: weeklyClassification(values[index], type, rules, snapshot.emailGoals), detail: coverage && values[index] != null ? coverage(period) : null,
            delta: index ? delta(values[0], values[index], unit === '%' ? 'pp' : unit, places) : null}))};
    };
    const body = [
        {...row('Average weight', p => p.weight?.weightKg, 'kg', 1, null, p => i18nText('{0} readings', p.weight.measurementCount)), currentDelta: weightChange},
        row('Body fat', p => p.weight?.fatPercentage, '%', 2, 'bodyFat'),
        row('Fat mass', p => p.weight?.fatKg, 'kg'), row('Muscle mass', p => p.weight?.muscleKg, 'kg'), row('Muscle percentage', p => p.weight?.musclePercentage, '%'),
        {label: i18nText('Average blood pressure'), cells: periods.map(p => ({value: p.bloodPressure ? `${Math.round(p.bloodPressure.systolic)} / ${Math.round(p.bloodPressure.diastolic)}` : i18nText('Not recorded'), unit: p.bloodPressure ? 'mmHg' : '', status: weeklyClassification(p.bloodPressure, 'pressure', rules), detail: p.bloodPressure ? i18nText('{0} readings', p.bloodPressure.measurementCount) : null}))}
    ];
    const pressure = periods[0].bloodPressure;
    const pressureRow = body.at(-1);
    periods.slice(1).forEach((period, index) => {
        if (!pressure || !period.bloodPressure) return;
        const difference = key => {
            const change = Math.round(pressure[key]) - Math.round(period.bloodPressure[key]);
            return `${change > 0 ? '+' : ''}${change}`;
        };
        pressureRow.cells[index + 1].delta = {text: `${difference('systolic')} / ${difference('diastolic')} mmHg`, color: neutral};
    });
    const sleep = [row('Total sleep', p => p.sleep?.totalSleepSeconds == null ? null : p.sleep.totalSleepSeconds / 3600, 'h', 1, null, p => i18nText('{0} nights', p.sleep.nightCount))];
    sleep[0].cells.forEach((cell, index) => { cell.status = weeklyClassification(periods[index].sleep?.totalSleepSeconds, 'sleep', rules, snapshot.emailGoals, periods[index].sleep?.statusScore); });
    for (const [label, key] of [['Deep sleep', 'deepSleepSeconds'], ['REM sleep', 'remSleepSeconds'], ['Light sleep', 'lightSleepSeconds'], ['Awake', 'awakeSeconds']]) sleep.push(row(label, p => p.sleep?.[key] == null ? null : p.sleep[key] / 3600, 'h'));
    sleep.push(row('Average heart rate', p => p.sleep?.averageHeartRate, 'bpm', 0), row('Average HRV', p => p.sleep?.averageHrv, 'ms', 0), row('Mood', p => p.moodAverage, '/ 5', 1, 'mood', p => i18nText('{0} days', p.moodDayCount)));
    const training = [row('Distance', p => p.workouts.distanceReadingCount ? p.workouts.totalDistanceKm : null, 'km'), row('Workout energy', p => p.workouts.calorieReadingCount ? p.workouts.totalCalories : null, 'kcal', 0), row('Strength volume', p => p.workouts.strengthSetCount ? p.workouts.strengthVolumeKg : null, 'kg')];
    const nutrition = [['Protein', 'averageProteinGrams', 'proteinDayCount'], ['Carbohydrates', 'averageCarbohydrateGrams', 'carbohydrateDayCount'], ['Fat', 'averageFatGrams', 'fatDayCount']].map(([label, key, count]) => row(label, p => p.calories[key], 'g/day', 1, null, p => i18nText('{0} days', p.calories[count])));
    const calories = row('Calories', p => p.calories.averageCalories, 'kcal/day', 0, null, p => i18nText('{0} days', p.calories.entryCount));
    const sicknessCounts = (counts, options) => Object.entries(counts || {}).map(([key, count]) => {
        const label = displayLanguage.value === 'es' ? options.find(item => item.value === key)?.label ?? key : key;
        return `${label}: ${count}`;
    }).join(', ');
    const sickness = {label: i18nText('Sickness'), categorical: true, cells: periods.map(period => {
        const types = sicknessCounts(period.sicknessesByType, getSicknessTypeOptions());
        const severity = sicknessCounts(period.sicknessesBySeverity, getSicknessSeverityOptions());
        return {value: types ? i18nText('Types {0}', types) : i18nText('No sicknesses recorded'), detail: severity ? i18nText('Severity ') + severity : null};
    })};
    const other = [sickness, row('Wins and misses', p => p.decisions.winRate, '%', 0, null, p => i18nText('{0} wins · {1} misses', p.decisions.wins, p.decisions.misses))];
    for (const [label, key] of [['Routines', 'routinesPercentage'], ['Weight', 'weightPercentage'], ['Blood pressure', 'bloodPressurePercentage'], ['Flexibility', 'flexibilityPercentage'], ['Mind', 'mindPercentage']]) {
        other.push(row(i18nText('Daily status completion · {0}', i18nText(label)), p => p.dashboard?.[key], '%', 0));
    }
    return {body, sleep, training, nutrition, calories, other};
}
// Older presentations combined numeric intake, coverage and target in a single saved string.
export function legacyNutritionRows(rows) {
    return rows.map(row => {
        const cells = [row.current, row.previous, row.yearAgo].map(text => {
            const [intake, ...evidence] = weeklyReading(text).split(' · ');
            const target = evidence.find(part => /^(Current target |Objetivo actual |Target unavailable$|Objetivo no disponible$)/.test(part));
            const amount = intake.match(/^([\d.,]+) (\S+)$/);
            return {value: amount ? amount[1] : intake, unit: amount?.[2], target: target?.replace(/^(?:Current target|Objetivo actual) /, ''),
                detail: evidence.filter(part => part !== target).join(' · ')};
        });
        for (const cell of cells.slice(1)) {
            if (cell.unit && cell.unit === cells[0].unit) {
                const difference = Number((Number(cells[0].value.replace(',', '.')) - Number(cell.value.replace(',', '.'))).toFixed(2));
                cell.delta = {text: `${difference > 0 ? '+' : ''}${difference} ${cell.unit}`, color: neutral};
            }
        }
        return {label: row.label, cells};
    });
}

export function visualTableRows(rows) {
    return rows.map(row => ({label: row.label, key: row.key, note: row.coverage, cells: ['current', 'previous', 'yearAgo'].map((key, index) => {
        const [amount, ...details] = (row[key] || 'Not recorded').split(' · ');
        const text = weeklyReading(amount);
        const match = text.match(/^([≈≥]?\s*[\d,.]+)\s+(\S+)$/);
        const missing = missingReading(text);
        const status = row[index === 0 ? 'status' : `${key}Status`];
        const target = row[index === 0 ? 'target' : `${key}Target`];
        const change = index ? row[`${key}Delta`] : null;
        return {value: match ? match[1] : text, unit: match ? match[2] : (/sessions$/i.test(row.label) || /^Sesiones\b/i.test(row.label)) && /^\d+$/.test(text) ? i18nText(Number(text) === 1 ? 'session' : 'sessions') : '', detail: details.join(' · '),
            status: missing && ['Not available', 'Unavailable', 'Target unavailable', 'Goal unavailable', 'Rule unavailable', 'No disponible', 'Objetivo no disponible', 'Criterio no disponible'].includes(status?.label) ? null : status,
            target: row.key === 'omega3' || ['Not available', 'Unavailable', 'Target unavailable', 'No saved target', 'No disponible', 'Objetivo no disponible', 'Sin objetivo guardado'].includes(target) ? null : target,
            delta: missing || ['Not available', 'No disponible'].includes(change?.text) ? null : change};
    })}));
}
