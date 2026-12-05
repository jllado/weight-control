<template>
  <section class="nutrient-trend-summary" :aria-label="$t('Nutrient trends')">
    <p v-if="loading" role="status">{{ $t('Loading nutrient trends…') }}</p>
    <p v-else-if="error" role="alert">{{ error }}</p>
    <div v-else class="nutrient-trend-rows">
      <div v-for="field in fields" :key="field.key" class="nutrient-trend-row p-grid">
        <div class="p-col-5">{{ $t('Trend') }} {{ field.label }}:</div>
        <div class="p-col-7 nutrient-trend-result">
          <span class="trend-average" :class="targetStatus(field)?.className">{{ averageLabel(field) }}</span>
          <span v-if="targetStatus(field)?.label" class="sr-only" role="status">{{ targetStatus(field).label }}</span>
          <span class="trend-sample sr-only">{{ sampleAccessibleLabel(field) }}</span>
          <span v-if="currentRows(field).length" class="trend-change" :title="changeAccessibleLabel(field)" :class="changeClass(field)"><span aria-hidden="true">{{ changeSummary(field) }}</span><span class="sr-only">{{ changeAccessibleLabel(field) }}</span></span>
          <span v-else class="trend-change-reason sr-only">{{ changeAccessibleLabel(field) }}</span>
          <RecentTrend :observations="observations(field)" :date="dateKey" :unit="field.unit" />
        </div>
      </div>
    </div>
  </section>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import dayjs from 'dayjs';
import {madridDate} from '../model/PlanningWeek';
import RecentTrend from './RecentTrend.vue';
import nutritionService from '../services/NutritionService';
import mealService from '../services/MealService';
import {saturatedFatField, trendNutrientFields} from '../model/Dish';
import {hasPartialPoints, nutrientValue, isNutrientCovered, coveredNutrientDays, partialNutrientDays, nutrientCoverage, averageNutrientLabel, nutrientChangeLabel,
  macroTargetStatus, nutrientTargetStatus, saturatedFatTrendStatus} from '../model/NutrientTrends';

const fields = [
  {key: 'proteinGrams', get label() { return i18nText('Protein'); }, unit: 'g', kind: 'macro', targetKey: 'protein'},
  {key: 'carbohydrateGrams', get label() { return i18nText('Carbs'); }, unit: 'g', kind: 'macro', targetKey: 'carbohydrate'},
  {key: 'fatGrams', get label() { return i18nText('Fat'); }, unit: 'g', kind: 'macro', targetKey: 'fat'},
  saturatedFatField,
  ...trendNutrientFields
];

export default {
  components: {RecentTrend},
  emits: ['calorie-observations'],
  props: {date: {type: [String, Date], required: true}, mealRevision: {type: Number, required: true}, completed: {type: Boolean, required: true}},
  data() { return {fields, summaries: [], targets: null, limits: [], loading: true, error: null, requestId: 0}; },
  computed: {
    dateKey() { return this.date instanceof Date ? madridDate(this.date) : this.date; },
    previousEnd() { return dayjs(this.dateKey).subtract(30, 'day').format('YYYY-MM-DD'); },
    loadKey() { return `${this.dateKey}|${this.mealRevision}|${this.completed}`; }
  },
  watch: {loadKey: {immediate: true, handler() { this.load(); }}},
  methods: {
    observations(field) {
      return this.summaries.filter(row => isNutrientCovered(row, field))
        .map(row => ({date: dayjs(row.date).format('YYYY-MM-DD'), value: nutrientValue(row, field)}));
    },
    currentRows(field) { return coveredNutrientDays(this.summaries, this.dateKey, 30, field); },
    previousRows(field) { return coveredNutrientDays(this.summaries, this.previousEnd, 30, field); },
    partialRows(field) { return hasPartialPoints(field) ? partialNutrientDays(this.summaries, this.dateKey, 30, field) : []; },
    hasOnlyPartialDays(field) { return !this.currentRows(field).length && this.partialRows(field).length > 0; },
    averageLabel(field) { return averageNutrientLabel(this.currentRows(field), field); },
    sampleAccessibleLabel(field) {
      const current = this.currentRows(field).length, previous = this.previousRows(field).length;
      return i18nText('{0} fully covered {1} in current 30 days; {2} fully covered {3} in previous 30 days', current || i18nText('zero'), i18nText(current === 1 ? 'day' : 'days'), previous || i18nText('zero'), i18nText(previous === 1 ? 'day' : 'days'));
    },
    changeLabel(field) { return nutrientChangeLabel(this.currentRows(field), this.previousRows(field), field); },
    hasComparablePeriods(field) { return this.currentRows(field).length > 0 && this.previousRows(field).length > 0; },
    changeAccessibleLabel(field) {
      if (this.hasOnlyPartialDays(field)) {
        const coverage = this.partialRows(field).map(row => `${dayjs(row.date).format('YYYY-MM-DD')} ${i18nText('{0}/{1} foods', nutrientCoverage(row, field)?.foodsWithValues ?? i18nText('unknown'), row.nutrients.totalFoods)}${row.nutrients.mealsWithoutFoods ? i18nText('; {0} meal(s) without foods', row.nutrients.mealsWithoutFoods) : ''}`).join(', ');
        return i18nText('{0} current 30 days: recorded partial lower bound from {1}; zero fully covered days; change versus previous 30 days unavailable', field.label, coverage);
      }
      if (!this.currentRows(field).length) return i18nText('Current 30d: no data');
      if (!this.previousRows(field).length) return i18nText('Prior 30d: no data');
      return i18nText('{0} change versus previous 30 days: {1} {2}/day', field.label, this.changeLabel(field), field.unit);
    },
    changeSummary(field) { return this.hasComparablePeriods(field) ? this.changeLabel(field) : '—'; },
    changeClass(field) {
      if (!this.hasComparablePeriods(field) || field.key === 'omega3Milligrams' || !this.targetStatus(field)?.className) return '';
      const change = this.changeLabel(field);
      if (change === '0') return '';
      const minimum = field.targetKey !== 'carbohydrate' && field.targetKey !== 'fat' && !['saltGrams', 'saturatedFatGrams'].includes(field.key);
      return change.startsWith('+') === minimum ? 'good' : 'bad';
    },
    targetStatus(field) {
      if (field.key === 'saturatedFatGrams') return saturatedFatTrendStatus(this.currentRows(field), field, this.limits);
      if (!this.targets) return null;
      if (field.key === 'omega3Milligrams') {
        const evidence = this.summaries.filter(row => !dayjs(row.date).isBefore(dayjs(this.dateKey).subtract(29, 'day'), 'day') && !dayjs(row.date).isAfter(this.dateKey, 'day'));
        return nutrientTargetStatus(evidence, field, this.targets.targets);
      }
      const rows = this.currentRows(field);
      if (!rows.length) return null;
      if (field.kind === 'macro') return macroTargetStatus(rows, field, this.targets.overrides.macros.fatPercentage);
      return nutrientTargetStatus(rows, field, this.targets.targets);
    },
    async load() {
      const requestId = ++this.requestId;
      this.loading = true;
      this.$emit('calorie-observations', []);
      this.error = null;
      const from = dayjs(this.dateKey).subtract(59, 'day').format('YYYY-MM-DD');
      try {
        const [summaries, targets, limits] = await Promise.all([
          nutritionService.get_daily_summaries(from, this.dateKey), nutritionService.get_targets(this.dateKey).catch(() => null),
          mealService.get_saturated_fat_limits(this.dateKey).catch(() => [])
        ]);
        if (requestId === this.requestId) {
          this.summaries = summaries;
          this.$emit('calorie-observations', summaries.filter(row => row.completed && row.calories != null)
            .map(row => ({date: dayjs(row.date).format('YYYY-MM-DD'), value: row.calories})));
          this.targets = targets;
          this.limits = limits;
        }
      } catch (error) { if (requestId === this.requestId) this.error = error.message; }
      finally { if (requestId === this.requestId) this.loading = false; }
    }
  }
};
</script>
<style scoped>
.nutrient-trend-row { margin: 0 -.5rem; }
.nutrient-trend-row > * { overflow-wrap: anywhere; min-width: 0; }
.nutrient-trend-result { padding-inline-end: .75rem; }
.recent-trend { display: block; }
.trend-change { margin-inline-start: .25rem; }
.target-met { color: #2f855a; }
.target-missed { color: #c05621; }
.sr-only { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }
</style>
