<template>
  <Panel :header="$t('Meal preferences')" class="p-mt-3">
    <p v-if="loading" role="status">{{ $t('Loading meal preferences…') }}</p>
    <div v-else-if="error">
      <p role="alert">{{ error }}</p>
      <ActionButton :label="$t('Retry')" :busyLabel="$t('Loading…')" :action="load" />
    </div>
    <template v-else>
      <p>{{ $t('These preferences apply when you record or edit a meal. Earlier ratings keep their saved explanation.') }}</p>
      <SaveFields :saving="saving">
        <fieldset class="main-meals">
          <legend>{{ $t('Usual main meals') }}</legend>
          <div class="meal-options">
            <div v-for="meal in mealTypeOptions" :key="meal.value">
              <Checkbox :inputId="`main-meal-${meal.value}`" v-model="preferences.mainMeals" :value="meal.value" />
              <label :for="`main-meal-${meal.value}`">{{ meal.label }}</label>
            </div>
          </div>
        </fieldset>
        <div class="p-fluid p-formgrid p-grid">
          <div v-for="field in numberFields" :key="field.key" class="p-field p-col-12 p-md-6">
            <label :for="field.key">{{ field.label }}</label>
            <InputNumber :locale="$displayLocale()" :inputId="field.key" v-model="preferences[field.key]" :min="field.min" :max="field.max"
                         :maxFractionDigits="0" :useGrouping="false" :inputProps="{'aria-required': 'true'}" />
            <small v-if="preferences[field.key] == null" class="error">{{ $t('Enter a whole number from') }} {{ field.min }} {{ $t('to') }} {{ field.max }}.</small>
          </div>
        </div>
      </SaveFields>
      <ActionButton :label="$t('Save meal preferences')" icon="pi pi-check" :action="save" :loading="saving" :disabled="missingValue" />
    </template>
  </Panel>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import Checkbox from 'primevue/checkbox';
import {mealTypeOptions} from '../model/Meal';
import mealService from '../services/MealService';

const numberFields = [
  {key: 'mainMealLimitPercent', get label() { return i18nText('Main meal limit (% of daily calorie target)'); }, min: 1, max: 99},
  {key: 'minimumMealGapMinutes', get label() { return i18nText('Minimum gap between meals (minutes)'); }, min: 0, max: 1440},
  {key: 'minimumBedtimeGapMinutes', get label() { return i18nText('Minimum gap before bedtime (minutes)'); }, min: 0, max: 1440},
  {key: 'saturatedFatEnergyPercent', get label() { return i18nText('Saturated fat limit (% of meal calories)'); }, min: 1, max: 100}
];

export default {
  components: {Checkbox},
  data() { return {mealTypeOptions, numberFields, preferences: null, loading: true, error: null, saving: false}; },
  computed: {
    missingValue() { return numberFields.some(field => this.preferences[field.key] == null); }
  },
  created() { this.load(); },
  methods: {
    async load() {
      this.loading = true;
      this.error = null;
      try { this.preferences = await mealService.get_rating_preferences(); }
      catch (error) { this.error = i18nText('Could not load meal preferences: {0}', error.message); }
      finally { this.loading = false; }
    },
    async save() {
      this.saving = true;
      try {
        this.preferences = await mealService.save_rating_preferences(this.preferences);
        this.$toast.add({severity: 'success', summary: i18nText('Saved'), detail: i18nText('Meal preferences updated'), life: 3000});
      } finally { this.saving = false; }
    }
  }
};
</script>

<style scoped>
.main-meals { margin: 0 0 1rem; padding: 0; border: 0; min-width: 0; }
.main-meals legend { padding: 0; margin-bottom: .5rem; }
.meal-options { display: flex; flex-wrap: wrap; gap: .75rem 1rem; }
.meal-options > div { display: flex; align-items: center; gap: .5rem; }
.p-field :deep(input) { width: 100%; min-width: 0; }
</style>
