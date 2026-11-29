
import {displayLanguage, t as i18nText} from '../i18n/language.js';
/* global BigInt */
import dayjs from 'dayjs';
import {displayNumber, localizedDay} from '../i18n/format.js';

export function nutrientValue(item, field) {
    return field.kind === 'macro' ? item?.[field.key] : item?.nutrients?.[field.key];
}

export function nutrientCoverage(item, field) {
    const nutrients = item?.nutrients;
    return nutrients?.[field.coverageKey] ?? (['epaDhaMilligrams', 'alaMilligrams', 'saltGrams', 'saturatedFatGrams'].includes(field.key) ? null : {
        foodsWithValues: nutrients?.foodsWithValues ?? 0, estimatedFoods: nutrients?.estimatedFoods ?? 0
    });
}

export function isNutrientCovered(item, field) {
    if (!item?.completed || nutrientValue(item, field) == null) return false;
    if (field.kind === 'macro') return item.macrosComplete;
    const nutrients = item.nutrients;
    if (field.key === 'saturatedFatGrams') {
        const estimatedMeals = nutrients.unitemizedSaturatedFatEstimates?.length ?? 0;
        return (nutrients.totalFoods > 0 || estimatedMeals > 0) && nutrients.mealsWithoutFoods === estimatedMeals
            && nutrientCoverage(item, field)?.foodsWithValues === nutrients.totalFoods;
    }
    return nutrients.totalFoods > 0 && nutrientCoverage(item, field)?.foodsWithValues === nutrients.totalFoods
        && nutrients.mealsWithoutFoods === 0;
}

export function coveredNutrientDays(summaries, date, days, field) {
    const start = dayjs(date).subtract(days - 1, 'day');
    return summaries.filter(item => !dayjs(item.date).isBefore(start, 'day') && !dayjs(item.date).isAfter(date, 'day') && isNutrientCovered(item, field));
}

export function partialNutrientDays(summaries, date, days, field) {
    const start = dayjs(date).subtract(days - 1, 'day');
    return summaries.filter(item => !dayjs(item.date).isBefore(start, 'day') && !dayjs(item.date).isAfter(date, 'day')
        && item.completed && nutrientValue(item, field) != null && !isNutrientCovered(item, field));
}

const cents = value => BigInt(Math.round(Number(value) * 100));
const sumCents = (rows, field) => rows.reduce((sum, row) => sum + cents(nutrientValue(row, field)), 0n);

function roundedCentsLabel(numerator, denominator) {
    const rounded = (numerator * 2n + denominator) / (denominator * 2n);
    const fraction = (rounded % 100n).toString().padStart(2, '0').replace(/0+$/, '');
    const separator = displayLanguage.value === 'es' ? ',' : '.';
    return `${rounded / 100n}${fraction ? separator + fraction : ''}`;
}

export function averageNutrientLabel(rows, field) {
    return rows.length ? i18nText('{0} {1}/day', roundedCentsLabel(sumCents(rows, field), BigInt(rows.length)), field.unit) : '—';
}

export function nutrientChangeLabel(currentRows, previousRows, field) {
    if (!currentRows.length || !previousRows.length) return i18nText('Prior 30d: no data');
    const currentCount = BigInt(currentRows.length), previousCount = BigInt(previousRows.length);
    const difference = sumCents(currentRows, field) * previousCount - sumCents(previousRows, field) * currentCount;
    const label = roundedCentsLabel(difference < 0n ? -difference : difference, currentCount * previousCount);
    return `${label === '0' ? '' : difference < 0n ? '−' : '+'}${label}`;
}

export function nutrientMinimumStatus(rows, field, target) {
    const met = sumCents(rows, field) >= BigInt(rows.length) * cents(target);
    return {label: met ? i18nText('At or above current minimum') : i18nText('Below current minimum'), className: met ? 'target-met' : 'target-missed'};
}

export function saturatedFatTrendStatus(rows, field, percent) {
    if (!rows.length || percent == null || rows.some(row => row.calories == null)) return null;
    const calories = rows.reduce((total, row) => total + BigInt(row.calories), 0n);
    if (!calories) return null;
    const withinLimit = sumCents(rows, field) * 9n <= calories * BigInt(percent);
    return {className: withinLimit ? 'target-met' : 'target-missed',
        label: i18nText('{0} {1}% of calories from saturated fat', i18nText(withinLimit ? 'At or below' : 'Above'), displayNumber(percent))};
}

function nutrientMaximumStatus(rows, field, target) {
    const met = sumCents(rows, field) < BigInt(rows.length) * cents(target);
    return {label: met ? i18nText('Below {0} g', displayNumber(target)) : i18nText('At or above {0} g limit', displayNumber(target)), className: met ? 'target-met' : 'target-missed'};
}

export function omega3TrendStatus(rows, field, targets) {
    return combinedOmegaStatus(omegaFields.map(component => {
        const covered = rows.filter(row => isNutrientCovered(row, component));
        const target = targets[component.targetKey]?.value;
        return !covered.length || target == null ? null : nutrientMinimumStatus(covered, component, target).className;
    }));
}

const omegaFields = [
    {key: 'epaDhaMilligrams', coverageKey: 'epaDhaCoverage', targetKey: 'epaDha'},
    {key: 'alaMilligrams', coverageKey: 'alaCoverage', targetKey: 'ala'}
];

function combinedOmegaStatus(statuses) {
    if (statuses.includes('target-missed')) return {className: 'target-missed', label: i18nText('Below goal')};
    if (statuses.every(status => status === 'target-met')) return {className: 'target-met', label: i18nText('Goal met')};
    return {className: '', label: i18nText('Assessment unavailable')};
}

export function nutrientTargetStatus(rows, field, targets) {
    if (field.key === 'omega3Milligrams') return omega3TrendStatus(rows, field, targets);
    const key = {vitaminDMicrograms: 'vitaminD', magnesiumMilligrams: 'magnesium', fiberGrams: 'fiber', saltGrams: 'salt'}[field.key];
    const target = targets[key];
    if (target?.value == null || !rows.length) return null;
    if (key === 'vitaminD' && target.source !== 'PERSONAL') return {className: '', label: i18nText('Reference only')};
    return key === 'salt' ? nutrientMaximumStatus(rows, field, target.value) : nutrientMinimumStatus(rows, field, target.value);
}

function dailyTargetStatus(summary, field, target, completed) {
    if (summary[field.key] == null || target == null) return null;
    const maximum = field.key === 'saltGrams';
    const status = (maximum ? nutrientMaximumStatus : nutrientMinimumStatus)([{nutrients: summary}], field, target);
    const coverage = nutrientCoverage({nutrients: summary}, field);
    const partial = !completed || summary.totalFoods === 0 || summary.mealsWithoutFoods > 0 || coverage?.foodsWithValues !== summary.totalFoods;
    return partial && status.className === (maximum ? 'target-met' : 'target-missed')
        ? {className: '', label: maximum ? i18nText('Partial recorded total; below {0} g is not yet established.', target) : i18nText('Partial recorded total; the minimum is not yet established.')} : status;
}

export function dailyNutrientStatus(summary, field, targets, completed = true) {
    if (!targets) return null;
    if (field.key === 'omega3Milligrams') {
        return combinedOmegaStatus(omegaFields.map(component => dailyTargetStatus(summary, component, targets[component.targetKey]?.value, completed)?.className));
    }
    if (summary[field.key] == null) return null;
    const key = {vitaminDMicrograms: 'vitaminD', magnesiumMilligrams: 'magnesium', fiberGrams: 'fiber', saltGrams: 'salt'}[field.key];
    if (key === 'vitaminD' && targets.vitaminD?.value != null && targets.vitaminD.source !== 'PERSONAL') return {className: '', label: i18nText('Reference only')};
    return dailyTargetStatus(summary, field, targets[key]?.value, completed);
}

export function macroTargetStatus(rows, field, fatPercentage) {
    if (rows.some(row => row.macroTargets?.[field.targetKey]?.value == null)) return {label: i18nText('Current target unavailable'), className: ''};
    if (field.targetKey !== 'protein' && fatPercentage == null) return {label: i18nText('Current target unavailable'), className: ''};
    const actual = rows.reduce((sum, row) => sum + cents(row[field.key]), 0n);
    const protein = cents(rows[0].macroTargets.protein.value);
    const days = BigInt(rows.length);
    let met;
    if (field.targetKey === 'protein') met = actual >= days * protein;
    else {
        const budget = rows.reduce((sum, row) => sum + BigInt(row.macroTargets.calorieBudget), 0n);
        const fatPercent = cents(fatPercentage);
        met = field.targetKey === 'fat' ? actual * 900n <= budget * fatPercent
            : actual * 400n <= budget * (10000n - fatPercent) - days * protein * 400n;
    }
    const minimum = field.targetKey === 'protein';
    return {label: met ? minimum ? i18nText('At or above current minimum') : i18nText('Within current ceiling')
        : minimum ? i18nText('Below current minimum') : i18nText('Above current ceiling'), className: met ? 'target-met' : 'target-missed'};
}

export function meanMacroTargetLabel(rows, field, fatPercentage) {
    if (rows.some(row => row.macroTargets?.[field.targetKey]?.value == null)) return null;
    if (field.targetKey === 'protein') return roundedCentsLabel(cents(rows[0].macroTargets.protein.value), 1n);
    if (fatPercentage == null) return null;
    const days = BigInt(rows.length);
    const budget = rows.reduce((sum, row) => sum + BigInt(row.macroTargets.calorieBudget), 0n);
    const fatPercent = cents(fatPercentage);
    const protein = cents(rows[0].macroTargets.protein.value);
    const numerator = field.targetKey === 'fat' ? budget * fatPercent
        : budget * (10000n - fatPercent) - days * protein * 400n;
    return roundedCentsLabel(numerator, days * (field.targetKey === 'fat' ? 900n : 400n));
}

function coverageLabel(item, field) {
    const nutrients = item.nutrients;
    const coverage = nutrientCoverage(item, field);
    return [
        i18nText('{0}/{1} foods', coverage.foodsWithValues, nutrients.totalFoods),
        nutrients.mealsWithoutFoods ? i18nText('{0} meal(s) without foods', nutrients.mealsWithoutFoods) : null,
        coverage.estimatedFoods ? i18nText('includes estimates') : null
    ].filter(Boolean).join('; ');
}

function recordedValue(item, field, targets) {
    const value = displayNumber(nutrientValue(item, field), {useGrouping: false});
    const estimate = nutrientCoverage(item, field)?.estimatedFoods ? i18nText(' (includes estimates)') : '';
    return `${value} ${field.unit}${estimate}${chartStatusLabel(item, field, targets)}`;
}

export function nutrientChartData(summaries, from, to, field, targets = null) {
    const rows = new Map(summaries.map(item => [dayjs(item.date).format('YYYY-MM-DD'), item]));
    const days = dayjs(to).diff(dayjs(from), 'day') + 1;
    const labels = Array.from({length: days}, (_, i) => dayjs(from).add(i, 'day'));
    const data = labels.map(day => {
        const row = rows.get(day.format('YYYY-MM-DD'));
        return isNutrientCovered(row, field) ? nutrientValue(row, field) : null;
    });
    const pointColors = labels.map(day => {
        const row = rows.get(day.format('YYYY-MM-DD'));
        const status = row?.nutrients && dailyNutrientStatus(row.nutrients, field, targets);
        return status?.className === 'target-met' ? '#2f855a' : status?.className === 'target-missed' ? '#c05621' : '#3273b9';
    });
    const pointStyle = labels.map(day => nutrientCoverage(rows.get(day.format('YYYY-MM-DD')), field)?.estimatedFoods ? 'rectRot' : 'circle');
    const datasets = [{label: `${field.label} (${field.unit})`, data, spanGaps: false, borderColor: '#3273b9', backgroundColor: '#3273b9', pointBackgroundColor: pointColors, pointBorderColor: pointColors, pointStyle, pointRadius: 4, tension: 0.25,
        pointLabels: labels.map(day => {
            const row = rows.get(day.format('YYYY-MM-DD'));
            return row && isNutrientCovered(row, field) ? recordedValue(row, field, targets) : null;
        })}];
    if (['fiberGrams', 'saltGrams'].includes(field.key)) {
        const partial = labels.map(day => {
            const row = rows.get(day.format('YYYY-MM-DD'));
            return row?.completed && nutrientValue(row, field) != null && !isNutrientCovered(row, field) ? nutrientValue(row, field) : null;
        });
        datasets.push({label: i18nText('Partial recorded lower bound'), data: partial, showLine: false, spanGaps: false,
            pointBackgroundColor: '#fff', pointBorderColor: pointColors, pointStyle, pointBorderWidth: 2, pointRadius: 5,
            pointLabels: labels.map((day, index) => {
                const row = rows.get(day.format('YYYY-MM-DD'));
                return partial[index] == null ? null : `≥${displayNumber(partial[index], {useGrouping: false})} ${field.unit} (${coverageLabel(row, field)})${chartStatusLabel(row, field, targets)}`;
            })});
    }
    return {labels: labels.map(day => localizedDay(day).format('D MMM')), datasets};
}

function chartStatusLabel(row, field, targets) {
    const status = dailyNutrientStatus(row.nutrients, field, targets);
    return status ? ` · ${status.label}` : '';
}

export function nutrientChartRows(summaries, from, to, field, targets = null) {
    const rows = new Map(summaries.map(item => [dayjs(item.date).format('YYYY-MM-DD'), item]));
    const days = dayjs(to).diff(dayjs(from), 'day') + 1;
    return Array.from({length: days}, (_, i) => {
        const day = dayjs(from).add(i, 'day');
        const item = rows.get(day.format('YYYY-MM-DD'));
        if (!item) return {date: day.format('YYYY-MM-DD'), description: i18nText('no daily total recorded')};
        if (!item.completed) return {date: day.format('YYYY-MM-DD'), description: i18nText('day not marked complete')};
        if (['fiberGrams', 'saltGrams'].includes(field.key) && nutrientValue(item, field) != null && !isNutrientCovered(item, field)) {
            const value = displayNumber(nutrientValue(item, field), {useGrouping: false});
            return {date: day.format('YYYY-MM-DD'), description: i18nText('≥{0} {1} partial lower bound ({2}){3}', value, field.unit, coverageLabel(item, field), chartStatusLabel(item, field, targets))};
        }
        if (!isNutrientCovered(item, field)) {
            const nutrients = item.nutrients;
            const coverage = nutrientCoverage(item, field);
            return {date: day.format('YYYY-MM-DD'), description: field.kind === 'macro' ? i18nText('incomplete macros')
                : i18nText('incomplete nutrient coverage ({0}/{1} foods; {2} meals without foods)', coverage?.foodsWithValues ?? 0, nutrients?.totalFoods ?? 0, nutrients?.mealsWithoutFoods ?? 0)};
        }
        return {date: day.format('YYYY-MM-DD'), description: recordedValue(item, field, targets)};
    });
}

export function nutrientChartDescription(summaries, from, to, field, targets = null) {
    return nutrientChartRows(summaries, from, to, field, targets).map(row => `${row.date}: ${row.description}`).join('; ');
}
