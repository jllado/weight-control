<template>
  <section class="nutrient-summary" :class="{compact, daily}" :aria-label="daily ? $t('Daily nutrients') : compact ? $t('Meal nutrients') : $t('Food nutrients')">
    <dl v-for="group in fieldGroups" :key="group.name" :class="group.name">
      <div v-for="field in group.fields" :key="field.key">
        <dt>{{ field.label }}</dt>
        <dd>
          <button type="button" class="nutrient-value" :class="targetStatus(field)?.className"
                  :aria-label="$t('{0} details: {1}{2}', field.label, valueLabel(field), targetStatus(field) ? '; ' + targetStatus(field).label : '')"
                  aria-haspopup="dialog" @click="openDetails(field, $event)">{{ valueLabel(field) }}</button>
        </dd>
      </div>
    </dl>
    <Dialog v-if="selectedField" :header="$t('{0} details', selectedField.label)" :visible="true" modal appendTo="body" :style="{width: 'min(24rem, 95vw)'}" @update:visible="closeDetails">
      <p v-if="definition(selectedField)">{{ definition(selectedField) }}</p>
      <p v-if="fieldValue(selectedField) == null">{{ $t('No value recorded.') }}</p>
      <p v-else>{{ partial(selectedField) ? $t('Partial total:') : $t('Total:') }} {{ format(fieldValue(selectedField)) }} {{ selectedField.unit }}</p>
      <p v-if="selectedField.kind !== 'macro'">{{ summary[selectedField.coverageKey]?.foodsWithValues ?? 0 }} {{ $t('of') }} {{ summary.totalFoods }} {{ $t('foods have a value.') }}</p>
      <p v-if="targetStatus(selectedField)">{{ targetStatus(selectedField).label }}</p>
      <p v-if="daily && selectedField.key === 'saturatedFatGrams' && saturatedFatStatus">{{ $t('Daily limit based on {0}% of {1} kcal.', saturatedFatPercentage, format(dailyCalories)) }}</p>
      <dl v-if="daily && selectedField.key === 'omega3Milligrams' && targets" class="omega-references">
        <div v-for="reference in omegaReferences" :key="reference.key"><dt>{{ reference.label }}</dt><dd>{{ reference.value == null ? $t('Not recorded') : $t('{0} mg', format(reference.value)) }} · {{ reference.target == null ? $t('No target') : $t('minimum {0} mg/day', format(reference.target)) }}</dd></div>
      </dl>
      <p v-if="daily && selectedField.key === 'omega3Milligrams' && targets?.omega3?.value != null">{{ $t('Historical total target:') }} {{ format(targets.omega3.value) }} {{ $t('mg/day; separate from the overall assessment.') }}</p>
      <p v-if="summary[selectedField.coverageKey]?.estimatedFoods || mealEstimates(selectedField).length">{{ $t('Includes estimates.') }}</p>
      <p v-if="selectedField.kind !== 'macro' && summary.mealsWithoutFoods">{{ summary.mealsWithoutFoods }} {{ $t('meal(s) have no foods recorded.') }}</p>
      <section v-for="group in contributions" :key="group.label" class="nutrient-meal" :aria-label="group.label">
        <h3>{{ group.label }}</h3>
        <p v-if="selectedField.kind === 'macro'">{{ group.amount == null ? $t('No value recorded.') : $t('Meal total: {0} g', (group.partial ? '≥ ' : '') + format(group.amount)) }}</p>
        <ul v-if="group.foods.length">
          <li v-for="(food, index) in group.foods" :key="index">
            <span>{{ food.name }}</span>
            <span>{{ food.amount == null ? $t('Not recorded') : format(food.amount) + ' ' + selectedField.unit }}<small v-if="food.estimated">{{ ' ' + $t('· Estimated') }}</small></span>
          </li>
        </ul>
        <p v-else-if="group.estimate != null">{{ format(group.estimate) }} {{ $t('g estimated for the whole meal.') }} {{ group.source }}</p>
        <p v-else>{{ $t('No foods recorded.') }}</p>
      </section>
    </Dialog>
  </section>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import {dailyMacroRows, macroMealContributions} from '../model/DailyMacros';
import {madridDate} from '../model/PlanningWeek';
import mealService from '../services/MealService';
import {formatMealType} from '../model/Meal';
import nutritionService from '../services/NutritionService';
import {dailyNutrientStatus, dailySaturatedFatStatus, saturatedFatPercent} from '../model/NutrientTrends';
import {saturatedFatField, nutrientFields, totalOmega3Field, dailyNutrientFields, formatNutritionValue} from '../model/Dish';
export default {
  props: {include_total: Boolean, date: {type: [String, Date], default: null}, summary: {type: Object, required: true}, meals: {type: Array, required: true}, compact: {type: Boolean, default: false}, daily: {type: Boolean, default: false}, completed: {type: Boolean, default: false}},
  data() { return {selectedKey: null, detailTrigger: null, targetResponse: null, limits: [], requestId: 0}; },
  computed: {
    fields() { return this.daily ? dailyNutrientFields : this.include_total ? [...nutrientFields, totalOmega3Field] : nutrientFields; },
    targets() { return this.targetResponse?.targets; },
    fieldGroups() {
      const nutrients = {name: 'nutrient-fields', fields: this.fields};
      if (!this.daily) return [nutrients];
      return [{name: 'daily-macros', fields: dailyMacroRows(this.meals, this.targetResponse, this.completed)}, nutrients];
    },
    selectedField() {
      return this.fieldGroups.flatMap(group => group.fields).find(field => field.key === this.selectedKey);
    },
    contributions() {
      if (this.selectedField.kind === 'macro') {
        return macroMealContributions(this.meals, this.selectedField).map(({meal, foods, amount, partial}) => ({
          label: formatMealType(meal.mealType, meal.mealSequence), foods, amount, partial
        }));
      }
      const {key, estimatedKey = 'nutrientsEstimated'} = this.selectedField;
      return this.meals.map(meal => ({
        label: formatMealType(meal.mealType, meal.mealSequence),
        foods: meal.dishes.map(food => ({name: food.name, amount: food[key], estimated: food[key] != null && food[estimatedKey]}))
            .sort((left, right) => (right.amount ?? -1) - (left.amount ?? -1)),
        estimate: key === 'saturatedFatGrams' ? meal.estimatedSaturatedFatGrams : null,
        source: meal.saturatedFatEstimateSource
      }));
    },
    dateKey() { return this.daily && this.date instanceof Date ? madridDate(this.date) : this.date; },
    dailyCalories() { return this.meals.length ? this.meals.reduce((sum, meal) => sum + meal.calories, 0) : null; },
    saturatedFatPercentage() { return saturatedFatPercent(this.limits, this.dateKey); },
    saturatedFatStatus() {
      return dailySaturatedFatStatus({date: this.dateKey, nutrients: this.summary, calories: this.dailyCalories, completed: this.completed}, saturatedFatField, this.limits);
    },
    omegaReferences() { return [
      {key: 'epaDha', label: i18nText('EPA+DHA'), value: this.summary.epaDhaMilligrams, target: this.targets.epaDha?.value},
      {key: 'ala', label: i18nText('ALA'), value: this.summary.alaMilligrams, target: this.targets.ala?.value}
    ]; }
  },
  watch: {dateKey: {immediate: true, handler() { this.loadTargets(); }}},
  methods: {
    format: formatNutritionValue,
    targetStatus(field) {
      if (!this.daily) return null;
      if (field.kind === 'macro') return field.status;
      return field.key === 'saturatedFatGrams' ? this.saturatedFatStatus : dailyNutrientStatus(this.summary, field, this.targets, this.completed);
    },
    async loadTargets() {
      const requestId = ++this.requestId;
      this.targetResponse = null;
      this.limits = [];
      if (!this.daily) return;
      const [response, limits] = await Promise.all([
        nutritionService.get_targets(this.dateKey).catch(() => null),
        mealService.get_saturated_fat_limits(this.dateKey).catch(() => [])
      ]);
      if (requestId === this.requestId) {
        this.targetResponse = response;
        this.limits = limits;
      }
    },
    openDetails(field, event) {
      this.detailTrigger = event.currentTarget;
      this.selectedKey = field.key;
    },
    closeDetails() {
      this.selectedKey = null;
      this.$nextTick(() => this.detailTrigger.focus());
    },
    mealEstimates(field) { return field.key === 'saturatedFatGrams' ? this.summary.unitemizedSaturatedFatEstimates ?? [] : []; },
    fieldValue(field) { return field.kind === 'macro' ? field.value : this.summary[field.key]; },
    partial(field) {
      if (field.kind === 'macro') return field.partial;
      return this.summary.mealsWithoutFoods > this.mealEstimates(field).length
        || (this.summary[field.coverageKey]?.foodsWithValues ?? 0) < this.summary.totalFoods;
    },
    definition(field) {
      if (field.key === 'omega3Milligrams') return i18nText('Stored total omega-3 from recorded foods. This is separate from EPA+DHA and ALA.');
      if (field.key === 'epaDhaMilligrams') return i18nText('EPA and DHA are omega-3 fats commonly found in fish and seafood. This is separate from ALA and historical total omega-3.');
      if (field.key === 'alaMilligrams') return i18nText('ALA (alpha-linolenic acid) is an omega-3 fat mainly found in plant foods. This is separate from EPA+DHA and historical total omega-3.');
      return '';
    },
    valueLabel(field) {
      const value = this.fieldValue(field);
      if (value == null) return '—';
      const share = field.percentage == null ? '' : ` (${field.percentage}%)`;
      return `${this.partial(field) ? '≥ ' : ''}${this.format(value)} ${field.unit}${share}`;
    }
  }
};
</script>
<style scoped>
.nutrient-summary { min-width: 0; }
dl { display: flex; flex-wrap: wrap; gap: .5rem 1rem; margin: .5rem 0; }
dl > div { min-width: 5.5rem; }
dt { font-size: .85rem; }
dd { margin: .25rem 0 0; }
.nutrient-value { color: inherit; font: inherit; padding: 0; border: 0; background: none; cursor: pointer; text-decoration: underline dotted; text-underline-offset: .2em; }
.nutrient-value.target-met { color: #2f855a; }
.nutrient-value.target-missed { color: #c05621; }
.nutrient-value:focus-visible { outline: 2px solid var(--primary-color); outline-offset: 3px; }
.compact { margin-top: .25rem; font-size: .85rem; }
.compact dl { margin: .25rem 0; gap: .25rem .75rem; }
.compact dl > div { display: flex; gap: .25rem; min-width: 0; }
.compact dd { margin: 0; }
.nutrient-meal { border-top: 1px solid var(--surface-border); padding: .75rem 0; }
.nutrient-meal h3 { font-size: 1rem; margin: 0; }
.nutrient-meal ul { list-style: none; margin: .4rem 0 0; padding: 0; }
.nutrient-meal li { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: baseline; gap: .75rem; padding: .2rem 0; }
.nutrient-meal li span:first-child, .nutrient-meal p { overflow-wrap: anywhere; }
.nutrient-meal li span:last-child { text-align: right; }
.nutrient-meal p { margin: .4rem 0 0; }
.daily > dl { display: grid; grid-template-columns: minmax(0, 1fr); gap: 0; }
.daily > dl > div { display: grid; grid-template-columns: minmax(0, 1fr) auto; align-items: baseline; gap: .75rem; min-width: 0; padding: .45rem 0; border-bottom: 1px solid #e6edf1; }
.daily-macros > div { position: relative; }
.daily-macros .nutrient-value::after { content: ''; position: absolute; inset: 0; }
.daily-macros .nutrient-value:focus-visible { outline: none; }
.daily-macros .nutrient-value:focus-visible::after { outline: 2px solid var(--primary-color); outline-offset: -2px; }
.daily > .nutrient-fields > div:last-child { border-bottom: 0; }
.daily dt { overflow-wrap: anywhere; }
.daily dd { margin: 0; text-align: right; white-space: nowrap; }
@container (width > 64rem) {
  .daily > .nutrient-fields { grid-template-columns: repeat(6, minmax(0, 1fr)); gap: .75rem; }
  .daily > .nutrient-fields > div { display: block; padding: 0; border: 0; }
  .daily > .nutrient-fields dd { margin: .25rem 0 0; text-align: start; white-space: normal; }
}
</style>
