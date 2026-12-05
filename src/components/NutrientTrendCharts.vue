<template>
  <section class="nutrient-trend-charts" :aria-label="$t('Nutrient charts')">
    <p v-if="loading" role="status">{{ $t('Loading nutrient charts…') }}</p>
    <p v-else-if="error" role="alert">{{ error }}</p>
    <p v-else-if="!fieldsWithData.length">{{ $t('No completed days with recorded nutrient values in the selected period.') }}</p>
    <template v-else>
      <p class="trend-legend">{{ $t('Daily values · Green: goal met · Amber: goal not met · Blue: reference or unavailable assessment. Saturated fat uses each day’s limit. Other nutrients use current targets. Diamonds include estimates. Outlined points are partial totals.') }}</p>
      <div v-for="field in fieldsWithData" :key="field.key" class="trend-chart">
        <h4>{{ field.label }} ({{ field.unit }})</h4>
        <div class="chart-canvas"><Chart class="nutrient-line-chart" type="line" :data="chart(field)" :options="options" :canvasProps="{role: 'img', 'aria-label': $t('{0} nutrient trend', field.label), 'aria-describedby': `nutrient-chart-${field.key}`}" /></div>
        <p class="sr-only" :id="`nutrient-chart-${field.key}`">{{ chartDescription(field) }}</p>
      </div>
    </template>
  </section>
</template>
<script>
import dayjs from 'dayjs';
import {displayLocale} from '../i18n/format.js';
import nutritionService from '../services/NutritionService';
import mealService from '../services/MealService';
import {madridDate} from '../model/PlanningWeek';
import {saturatedFatField, trendNutrientFields} from '../model/Dish';
import {hasPartialPoints, coveredNutrientDays, partialNutrientDays, nutrientChartData, nutrientChartDescription} from '../model/NutrientTrends';

export default {
  props: {date: {type: [String, Date], required: true}, chartType: {type: String, required: true}, mealRevision: {type: Number, required: true}, completed: {type: Boolean, required: true}},
  data() {
    return {fields: [...trendNutrientFields, saturatedFatField], limits: [], summaries: [], targets: null, loading: true, error: null, requestId: 0};
  },
  computed: {
    options() { return {locale: displayLocale(), responsive: true, maintainAspectRatio: false,
      plugins: {legend: {display: false}, tooltip: {callbacks: {label: context => context.dataset.pointLabels[context.dataIndex]}}},
      scales: {y: {beginAtZero: true}, x: {ticks: {autoSkip: true, maxTicksLimit: 12}}}}; },
    dateKey() { return this.date instanceof Date ? madridDate(this.date) : this.date; },
    loadKey() { return `${this.dateKey}|${this.chartType}|${this.mealRevision}|${this.completed}`; },
    periodStart() {
      if (this.chartType === 'all') {
        const dates = this.summaries.filter(item => !dayjs(item.date).isAfter(this.dateKey, 'day')).map(item => dayjs(item.date));
        return dates.length ? dates.reduce((first, date) => date.isBefore(first) ? date : first).format('YYYY-MM-DD') : this.dateKey;
      }
      return dayjs(this.dateKey).subtract(this.chartType === 'monthly' ? 89 : 364, 'day').format('YYYY-MM-DD');
    },
    fieldsWithData() {
      const days = dayjs(this.dateKey).diff(dayjs(this.periodStart), 'day') + 1;
      return this.fields.filter(field => coveredNutrientDays(this.summaries, this.dateKey, days, field).length
        || hasPartialPoints(field) && partialNutrientDays(this.summaries, this.dateKey, days, field).length);
    }
  },
  watch: {loadKey: {immediate: true, handler() { this.load(); }}},
  methods: {
    async load() {
      const requestId = ++this.requestId;
      this.loading = true;
      this.error = null;
      const from = this.chartType === 'monthly' ? dayjs(this.dateKey).subtract(89, 'day').format('YYYY-MM-DD') : null;
      try {
        const [summaries, targetResponse, limits] = await Promise.all([
          nutritionService.get_daily_summaries(from, from ? this.dateKey : undefined),
          nutritionService.get_targets(this.dateKey).catch(() => null),
          mealService.get_saturated_fat_limits(this.dateKey).catch(() => [])
        ]);
        if (requestId === this.requestId) {
          this.summaries = summaries;
          this.targets = targetResponse?.targets ?? null;
          this.limits = limits;
        }
      } catch (error) { if (requestId === this.requestId) this.error = error.message; }
      finally { if (requestId === this.requestId) this.loading = false; }
    },
    chart(field) { return nutrientChartData(this.summaries, this.periodStart, this.dateKey, field, this.targets, this.limits); },
    chartDescription(field) { return nutrientChartDescription(this.summaries, this.periodStart, this.dateKey, field, this.targets, this.limits); }
  }
};
</script>
<style scoped>
.trend-legend { font-size: .85rem; }
.trend-chart { min-width: 0; margin: 1rem 0; }
.chart-canvas { height: 12rem; position: relative; }
.nutrient-line-chart { width: 100%; height: 100%; }
.trend-chart h4 { margin-bottom: .25rem; }
.sr-only { position: absolute; width: 1px; height: 1px; padding: 0; margin: -1px; overflow: hidden; clip: rect(0, 0, 0, 0); white-space: nowrap; border: 0; }
</style>
