
import {displayLanguage, t as i18nText} from '../i18n/language.js';
/* global BigInt */
import dayjs from 'dayjs';
import {displayNumber, localizedDay} from '../i18n/format.js';
import {previousTrendEnd, trendWeight} from './TrendAverage.js';

export function nutrientValue(item, field) {
    return field.kind === 'macro' ? item?.[field.key] : item?.nutrients?.[field.key];
}

export function nutrientCoverage(item, field) {
    const nutrients = item?.nutrients;
    return nutrients?.[field.coverageKey] ?? (['epaDhaMilligrams', 'alaMilligrams', 'saltGrams', 'saturatedFatGrams'].includes(field.key) ? null : {
        foodsWithValues: nutrients?.foodsWithValues ?? 0, estimatedFoods: nutrients?.estimatedFoods ?? 0
    });
}

function saturatedFatCovered(item, field) {
    const nutrients = item.nutrients;
    const estimatedMeals = nutrients.unitemizedSaturatedFatEstimates?.length ?? 0;
    return (nutrients.totalFoods > 0 || estimatedMeals > 0) && nutrients.mealsWithoutFoods === estimatedMeals
        && nutrientCoverage(item, field)?.foodsWithValues === nutrients.totalFoods;
}

export function isNutrientCovered(item, field) {
    if (!item?.completed || nutrientValue(item, field) == null) return false;
    if (field.kind === 'macro') return item.macrosComplete;
    if (field.key === 'saturatedFatGrams') return saturatedFatCovered(item, field);
    const nutrients = item.nutrients;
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
// Daily target checks use one observation; rolling trends weight each covered date.
const sumWeighted = (rows, end, valueOf) => rows.reduce((sum, row, index) =>
    sum + valueOf(row, index) * (end ? BigInt(trendWeight(row.date, end)) : 1n), 0n);
const sumCents = (rows, field, end) => sumWeighted(rows, end, row => cents(nutrientValue(row, field)));
const totalWeight = (rows, end) => sumWeighted(rows, end, () => 1n);

function roundedCentsLabel(numerator, denominator) {
    const rounded = (numerator * 2n + denominator) / (denominator * 2n);
    const fraction = (rounded % 100n).toString().padStart(2, '0').replace(/0+$/, '');
    const separator = displayLanguage.value === 'es' ? ',' : '.';
    return `${rounded / 100n}${fraction ? separator + fraction : ''}`;
}

export function averageNutrientLabel(rows, field, end) {
    return rows.length ? i18nText('{0} {1}/day', roundedCentsLabel(sumCents(rows, field, end), totalWeight(rows, end)), field.unit) : '—';
}

export function nutrientChangeLabel(currentRows, previousRows, field, end) {
    if (!currentRows.length || !previousRows.length) return i18nText('Prior 30d: no data');
    const previousEnd = end && previousTrendEnd(end);
    const currentCount = totalWeight(currentRows, end), previousCount = totalWeight(previousRows, previousEnd);
    const difference = sumCents(currentRows, field, end) * previousCount - sumCents(previousRows, field, previousEnd) * currentCount;
    const label = roundedCentsLabel(difference < 0n ? -difference : difference, currentCount * previousCount);
    return `${label === '0' ? '' : difference < 0n ? '−' : '+'}${label}`;
}

export function nutrientMinimumStatus(rows, field, target, end) {
    const met = sumCents(rows, field, end) >= totalWeight(rows, end) * cents(target);
    return {label: met ? i18nText('At or above current minimum') : i18nText('Below current minimum'), className: met ? 'target-met' : 'target-missed'};
}

export function saturatedFatPercent(limits, date) {
    const day = dayjs(date).format('YYYY-MM-DD');
    return limits.find(limit => limit.effectiveFrom == null || limit.effectiveFrom <= day)?.percent ?? null;
}

export function dailySaturatedFatStatus(row, field, limits) {
    const percent = saturatedFatPercent(limits, row.date);
    if (row.calories == null || percent == null) return null;
    const allowance = BigInt(row.calories) * BigInt(percent);
    const grams = roundedCentsLabel(allowance, 9n);
    const value = nutrientValue(row, field);
    if (value == null) return {className: '', label: i18nText('Limit {0} g', grams)};
    const above = cents(value) * 9n > allowance;
    if (!above && !saturatedFatCovered(row, field)) return {className: '', label: i18nText('Partial total · Limit {0} g', grams)};
    return {className: above ? 'target-missed' : 'target-met',
        label: above ? i18nText('Above {0} g limit', grams) : i18nText('Within {0} g limit', grams)};
}

export function saturatedFatTrendStatus(rows, field, limits, end) {
    if (!rows.length || rows.some(row => row.calories == null)) return null;
    const percentages = rows.map(row => saturatedFatPercent(limits, row.date));
    if (percentages.some(percent => percent == null)) return null;
    const allowance = sumWeighted(rows, end, (row, i) => BigInt(row.calories) * BigInt(percentages[i]));
    if (!allowance) return null;
    const withinLimit = sumCents(rows, field, end) * 9n <= allowance;
    return {className: withinLimit ? 'target-met' : 'target-missed',
        label: percentages.every(percent => percent === percentages[0])
            ? i18nText('{0} {1}% of calories from saturated fat', i18nText(withinLimit ? 'At or below' : 'Above'), displayNumber(percentages[0]))
            : i18nText(withinLimit ? 'Within the dated saturated fat limits on average' : 'Above the dated saturated fat limits on average')};
}

export const hasPartialPoints = field => ['fiberGrams', 'saltGrams', 'saturatedFatGrams'].includes(field.key);

function includesEstimates(item, field) {
    return nutrientCoverage(item, field)?.estimatedFoods || field.key === 'saturatedFatGrams' && item?.nutrients?.unitemizedSaturatedFatEstimates?.length;
}

function nutrientMaximumStatus(rows, field, target, end) {
    const met = sumCents(rows, field, end) < totalWeight(rows, end) * cents(target);
    return {label: met ? i18nText('Below {0} g', displayNumber(target)) : i18nText('At or above {0} g limit', displayNumber(target)), className: met ? 'target-met' : 'target-missed'};
}

export function omega3TrendStatus(rows, field, targets, end) {
    return combinedOmegaStatus(omegaFields.map(component => {
        const covered = rows.filter(row => isNutrientCovered(row, component));
        const target = targets[component.targetKey]?.value;
        return !covered.length || target == null ? null : nutrientMinimumStatus(covered, component, target, end).className;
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

export function nutrientTargetStatus(rows, field, targets, end) {
    if (field.key === 'omega3Milligrams') return omega3TrendStatus(rows, field, targets, end);
    const key = {vitaminDMicrograms: 'vitaminD', magnesiumMilligrams: 'magnesium', fiberGrams: 'fiber', saltGrams: 'salt'}[field.key];
    const target = targets[key];
    if (target?.value == null || !rows.length) return null;
    if (key === 'vitaminD' && target.source !== 'PERSONAL') return {className: '', label: i18nText('Reference only')};
    return key === 'salt' ? nutrientMaximumStatus(rows, field, target.value, end) : nutrientMinimumStatus(rows, field, target.value, end);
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

export function macroTargetStatus(rows, field, fatPercentage, end) {
    if (rows.some(row => row.macroTargets?.[field.targetKey]?.value == null)) return {label: i18nText('Current target unavailable'), className: ''};
    if (field.targetKey !== 'protein' && fatPercentage == null) return {label: i18nText('Current target unavailable'), className: ''};
    const actual = sumWeighted(rows, end, row => cents(row[field.key]));
    const protein = cents(rows[0].macroTargets.protein.value);
    const days = totalWeight(rows, end);
    let met;
    if (field.targetKey === 'protein') met = actual >= days * protein;
    else {
        const budget = sumWeighted(rows, end, row => BigInt(row.macroTargets.calorieBudget));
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
        i18nText('{0}/{1} foods', coverage?.foodsWithValues ?? 0, nutrients.totalFoods),
        nutrients.mealsWithoutFoods ? i18nText('{0} meal(s) without foods', nutrients.mealsWithoutFoods) : null,
        includesEstimates(item, field) ? i18nText('includes estimates') : null
    ].filter(Boolean).join('; ');
}

function recordedValue(item, field, targets, limits) {
    const value = displayNumber(nutrientValue(item, field), {useGrouping: false});
    const estimate = includesEstimates(item, field) ? i18nText(' (includes estimates)') : '';
    return `${value} ${field.unit}${estimate}${chartStatusLabel(item, field, targets, limits)}`;
}

export function nutrientChartData(summaries, from, to, field, targets = null, limits = []) {
    const rows = new Map(summaries.map(item => [dayjs(item.date).format('YYYY-MM-DD'), item]));
    const days = dayjs(to).diff(dayjs(from), 'day') + 1;
    const labels = Array.from({length: days}, (_, i) => dayjs(from).add(i, 'day'));
    const data = labels.map(day => {
        const row = rows.get(day.format('YYYY-MM-DD'));
        return isNutrientCovered(row, field) ? nutrientValue(row, field) : null;
    });
    const pointColors = labels.map(day => {
        const row = rows.get(day.format('YYYY-MM-DD'));
        const status = row?.nutrients && chartStatus(row, field, targets, limits);
        return status?.className === 'target-met' ? '#2f855a' : status?.className === 'target-missed' ? '#c05621' : '#3273b9';
    });
    const pointStyle = labels.map(day => includesEstimates(rows.get(day.format('YYYY-MM-DD')), field) ? 'rectRot' : 'circle');
    const datasets = [{label: `${field.label} (${field.unit})`, data, spanGaps: false, borderColor: '#3273b9', backgroundColor: '#3273b9', pointBackgroundColor: pointColors, pointBorderColor: pointColors, pointStyle, pointRadius: 4, tension: 0.25,
        pointLabels: labels.map(day => {
            const row = rows.get(day.format('YYYY-MM-DD'));
            return row && isNutrientCovered(row, field) ? recordedValue(row, field, targets, limits) : null;
        })}];
    if (hasPartialPoints(field)) {
        const partial = labels.map(day => {
            const row = rows.get(day.format('YYYY-MM-DD'));
            return row?.completed && nutrientValue(row, field) != null && !isNutrientCovered(row, field) ? nutrientValue(row, field) : null;
        });
        datasets.push({label: i18nText('Partial recorded lower bound'), data: partial, showLine: false, spanGaps: false,
            pointBackgroundColor: '#fff', pointBorderColor: pointColors, pointStyle, pointBorderWidth: 2, pointRadius: 5,
            pointLabels: labels.map((day, index) => {
                const row = rows.get(day.format('YYYY-MM-DD'));
                return partial[index] == null ? null : `≥${displayNumber(partial[index], {useGrouping: false})} ${field.unit} (${coverageLabel(row, field)})${chartStatusLabel(row, field, targets, limits)}`;
            })});
    }
    return {labels: labels.map(day => localizedDay(day).format('D MMM')), datasets};
}

function chartStatus(row, field, targets, limits) {
    return field.key === 'saturatedFatGrams' ? dailySaturatedFatStatus(row, field, limits) : dailyNutrientStatus(row.nutrients, field, targets);
}

function chartStatusLabel(row, field, targets, limits) {
    const status = chartStatus(row, field, targets, limits);
    return status ? ` · ${status.label}` : '';
}

export function nutrientChartRows(summaries, from, to, field, targets = null, limits = []) {
    const rows = new Map(summaries.map(item => [dayjs(item.date).format('YYYY-MM-DD'), item]));
    const days = dayjs(to).diff(dayjs(from), 'day') + 1;
    return Array.from({length: days}, (_, i) => {
        const day = dayjs(from).add(i, 'day');
        const item = rows.get(day.format('YYYY-MM-DD'));
        if (!item) return {date: day.format('YYYY-MM-DD'), description: i18nText('no daily total recorded')};
        if (!item.completed) return {date: day.format('YYYY-MM-DD'), description: i18nText('day not marked complete')};
        if (hasPartialPoints(field) && nutrientValue(item, field) != null && !isNutrientCovered(item, field)) {
            const value = displayNumber(nutrientValue(item, field), {useGrouping: false});
            return {date: day.format('YYYY-MM-DD'), description: i18nText('≥{0} {1} partial lower bound ({2}){3}', value, field.unit, coverageLabel(item, field), chartStatusLabel(item, field, targets, limits))};
        }
        if (!isNutrientCovered(item, field)) {
            const nutrients = item.nutrients;
            const coverage = nutrientCoverage(item, field);
            return {date: day.format('YYYY-MM-DD'), description: field.kind === 'macro' ? i18nText('incomplete macros')
                : i18nText('incomplete nutrient coverage ({0}/{1} foods; {2} meals without foods)', coverage?.foodsWithValues ?? 0, nutrients?.totalFoods ?? 0, nutrients?.mealsWithoutFoods ?? 0)};
        }
        return {date: day.format('YYYY-MM-DD'), description: recordedValue(item, field, targets, limits)};
    });
}

export function nutrientChartDescription(summaries, from, to, field, targets = null, limits = []) {
    return nutrientChartRows(summaries, from, to, field, targets, limits).map(row => `${row.date}: ${row.description}`).join('; ');
}
