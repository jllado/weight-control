<template>
  <Panel :header="$t('Nutrient targets')" class="p-mt-3">
    <p>{{ $t('These current targets apply to recorded dates. A saved calorie plan sets each day\'s fat and carbohydrate ceilings before weekday defaults.') }}</p>
    <p v-if="loading" role="status">{{ $t('Loading nutrient targets…') }}</p>
    <p v-else-if="error" role="alert">{{ error }}</p>
    <template v-else>
      <SaveFields :saving="saving">
        <div class="target-grid">
          <div>
            <label for="vitaminDMicrograms">{{ $t('Vitamin D personal goal (µg/day, optional)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="vitaminDMicrograms" v-model="values.vitaminDMicrograms" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" :inputProps="{'aria-describedby': 'vitaminD-reference'}" />
            <small id="vitaminD-reference">{{ referenceDescription('vitaminD', 'µg') }}</small>
          </div>
          <div>
            <label for="magnesiumMilligrams">{{ $t('Magnesium (mg)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="magnesiumMilligrams" v-model="values.magnesiumMilligrams" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" :inputProps="{'aria-describedby': 'magnesium-reference'}" />
            <small id="magnesium-reference">{{ referenceDescription('magnesium', 'mg') }}</small>
          </div>
          <div>
            <label for="protein-target">{{ $t('Protein minimum (g/day)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="protein-target" v-model="values.macros.proteinGrams" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" />
          </div>
          <div>
            <label for="fat-percentage">{{ $t('Fat ceiling (% of daily calories)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="fat-percentage" v-model="values.macros.fatPercentage" :min="0.01" :max="100" :maxFractionDigits="2" :useGrouping="false" />
          </div>
          <div class="derived-target">
            <strong>{{ $t('Carbohydrate ceiling') }}</strong>
            <span>{{ derivedCarbohydrates }}</span>
            <small>{{ $t('Remaining calories after the current protein minimum and fat allocation.') }}</small>
          </div>
          <div>
            <label for="epa-dha-target">{{ $t('Omega-3 (EPA+DHA) minimum (mg/day)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="epa-dha-target" v-model="values.epaDha.value" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" />
          </div>
          <div>
            <label for="ala-target">{{ $t('ALA minimum (mg/day)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="ala-target" v-model="values.ala.value" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" />
          </div>
          <div>
            <label for="fiber-target">{{ $t('Fiber minimum (g/day)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="fiber-target" v-model="values.fiber.value" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" />
          </div>
          <div>
            <label for="salt-target">{{ $t('Salt limit (g/day, stay below)') }}</label>
            <InputNumber :locale="$displayLocale()" inputId="salt-target" v-model="values.salt.value" :min="0.01" :max="99999999.99" :maxFractionDigits="2" :useGrouping="false" :inputProps="{'aria-describedby': 'salt-reference'}" />
            <small id="salt-reference">{{ $t('Blank: below') }} {{ targets.salt.referenceValue }} {{ $t('g/day. Reaching the limit does not meet the goal.') }}</small>
          </div>
        </div>
        <p>{{ $t('Omega-3 feedback checks the EPA+DHA and ALA minima separately.') }}</p>
        <p v-if="values.omega3Milligrams != null" class="legacy-target">{{ $t('Historical total omega-3 target:') }} {{ values.omega3Milligrams }} {{ $t('mg/day (read only; separate from the overall assessment).') }}</p>
      </SaveFields>
      <Button class="target-save" :label="saving ? $t('Saving…') : $t('Save nutrient targets')" icon="pi pi-check" :loading="saving" :disabled="saving" :aria-busy="saving" @click="save" />
    </template>
  </Panel>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import nutritionService from '../services/NutritionService';

export default {
  data() {
    return {values: null, targets: null, macroTargets: null, loading: true, error: null, saving: false};
  },
  computed: {
    derivedCarbohydrates() {
      const calories = this.macroTargets.calorieBudget;
      if (calories <= 0) return i18nText('No effective calorie budget for this date');
      const protein = this.values.macros.proteinGrams;
      const fatPercentage = this.values.macros.fatPercentage;
      if (protein == null || fatPercentage == null) return i18nText('Set protein and fat targets');
      // Energy in 1/10,000 kcal units keeps half-cent gram boundaries exact.
      const remaining = calories * 10000 - Math.round(protein * 100) * 400 - calories * Math.round(fatPercentage * 100);
      return remaining < 0 ? i18nText('Protein and fat allocations exceed this calorie budget')
        : i18nText('{0} g/day for today', Math.round(remaining / 400) / 100);
    }
  },
  async created() {
    try {
      const response = await nutritionService.get_targets();
      this.values = response.overrides;
      this.targets = response.targets;
      this.macroTargets = response.macroTargets;
    } catch (error) { this.error = i18nText('Could not load nutrient targets: {0}', error.message); }
    finally { this.loading = false; }
  },
  methods: {
    referenceDescription(key, unit) {
      const target = this.targets[key];
      if (key === 'vitaminD' && target.referenceValue != null) return i18nText('Blank: {0} {1}/day reference only, without goal colors.', target.referenceValue, unit);
      return target.referenceValue != null ? i18nText('Blank: adult EFSA reference of {0} {1}/day.', target.referenceValue, unit)
        : i18nText('Blank: no reference for this profile; configure a personal target.');
    },
    async save() {
      this.saving = true;
      try {
        const response = await nutritionService.save_targets(this.values);
        this.values = response.overrides;
        this.targets = response.targets;
        this.macroTargets = response.macroTargets;
        this.$toast.add({severity: 'success', summary: i18nText('Saved'), detail: i18nText('Nutrient targets updated'), life: 3000});
      } catch (error) { this.$toast.add({severity: 'error', summary: i18nText('Save failed'), detail: error.message, life: 4000}); }
      finally { this.saving = false; }
    }
  }
};
</script>
<style scoped>
.target-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
.target-grid > div { min-width: 0; }
label, .derived-target strong, .derived-target span, small { display: block; }
label { margin-bottom: .5rem; }
.target-grid :deep(.p-inputnumber) { width: 100%; min-width: 0; }
small { margin-top: .35rem; overflow-wrap: anywhere; }
.derived-target { align-self: center; }
.legacy-target { margin: 1rem 0; }
.target-save { margin-top: 1rem; }
@media (max-width: 640px) { .target-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
