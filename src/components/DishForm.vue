<template>
  <Dialog :header="$t('Food')" :visible="true" modal appendTo="body" :closable="false" :closeOnEscape="false" class="dish-dialog" :style="{width: 'min(36rem, 95vw)'}">
    <SaveFields :saving="saving">
    <div class="dish-fields">
      <div class="dish-name"><label for="dish-name">{{ $t('Food') }}</label><InputText id="dish-name" v-model="draft.name" maxlength="255" /></div>
      <div><label for="dish-quantity">{{ $t('Quantity') }}</label><InputNumber :locale="$displayLocale()" inputId="dish-quantity" v-model="draft.quantity" :min="0.001" :max="99999999.999" :maxFractionDigits="3" :useGrouping="false" @update:modelValue="scale" /></div>
      <div><label id="dish-unit-label" for="dish-unit">{{ $t('Unit') }}</label><Dropdown inputId="dish-unit" aria-labelledby="dish-unit-label" v-model="draft.unit" :options="units" optionLabel="label" optionValue="value" @change="reset_reference" /></div>
      <div class="dish-name fruit-control"><Checkbox inputId="dish-fruit" v-model="draft.fruit" :binary="true" /><label for="dish-fruit">{{ $t('This food is a fruit') }}</label></div>
      <div class="dish-name scaling-control"><InputSwitch inputId="scale-nutrition" v-model="scale_nutrition" @change="reset_reference" /><label for="scale-nutrition">{{ $t('Scale nutrition with quantity') }}</label></div>
      <p class="dish-name">{{ $t('Nutrition for') }} {{ draft.quantity }} {{ unit_label }}. {{ scale_nutrition ? $t('Changing quantity scales nutrition.') : $t('Changing quantity or unit keeps nutrition unchanged.') }}</p>
      <div v-for="field in fields" :key="field.key" :class="{'new-nutrient-group': field.sourceKey}">
        <label :for="`dish-${field.key}`">{{ field.label }}</label><InputNumber :locale="$displayLocale()" :inputId="`dish-${field.key}`" v-model="draft[field.key]" :min="0" :max="field.key === 'calories' ? 2147483647 : 99999999.99" :maxFractionDigits="field.key === 'calories' ? 0 : 2" :useGrouping="false" @update:modelValue="reset_reference" />
        <template v-if="field.sourceKey">
          <label :for="`dish-${field.sourceKey}`">{{ field.label }} {{ $t('source (when recorded)') }}</label><InputText :id="`dish-${field.sourceKey}`" v-model="draft[field.sourceKey]" maxlength="500" />
          <div class="fruit-control"><Checkbox :inputId="`dish-${field.estimatedKey}`" v-model="draft[field.estimatedKey]" :binary="true" /><label :for="`dish-${field.estimatedKey}`">{{ field.label }} {{ $t('is estimated') }}</label></div>
        </template>
      </div>
      <div v-if="draft.omega3Milligrams != null" class="dish-name"><strong>{{ $t('Total omega-3 (legacy):') }}</strong> {{ draft.omega3Milligrams }} mg <small>{{ $t('Historical total; kept separately from EPA+DHA and ALA.') }}</small></div>
      <div class="dish-name"><label for="nutrient-source">{{ $t('Nutrient source') }}</label><InputText id="nutrient-source" v-model="draft.nutrientSource" maxlength="500" /></div>
      <div class="dish-name fruit-control"><Checkbox inputId="nutrients-estimated" v-model="draft.nutrientsEstimated" :binary="true" /><label for="nutrients-estimated">{{ $t('Includes estimated nutrients') }}</label></div>
      <small class="dish-name">{{ $t('Macros are optional; leave unknown values blank.') }}</small>
      <p v-if="invalid" class="error dish-name" role="alert">{{ preserve_snapshot ? $t('Enter a name, positive quantity and non-negative recorded nutrients.') : $t('Enter a name, positive quantity, non-negative calories, vitamin D, magnesium and their source. Recorded EPA+DHA, ALA, fiber, salt and saturated fat each need a source.') }}</p>
    </div>
    <p v-if="error" class="error" role="alert">{{ error }}</p>
    </SaveFields>
    <template #footer><div class="action-group"><Button :label="saving ? $t('Saving…') : (saveLabel ?? $t('Apply'))" :aria-busy="saving" icon="pi pi-check" :loading="saving" @click="apply" :disabled="saving" /><Button :label="$t('Cancel')" :disabled="saving" class="p-button-secondary" @click="$emit('close')" /></div></template>
  </Dialog>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import InputSwitch from 'primevue/inputswitch';
import Checkbox from 'primevue/checkbox';
import {dishReference, dishUnits, normalizeDish, nutritionFields, nutrientFields, requiredNutrientFields, newNutrientFields, scaleNutrition} from '../model/Dish';
export default {
  components: {InputSwitch, Checkbox},
  props: {dish: {type: Object, required: true}, saveLabel: String, saving: Boolean, preserve_snapshot: Boolean, error: {type: String, default: ''}},
  emits: ['apply', 'close'],
  data() {
    return {draft: this.preserve_snapshot ? {...this.dish, reference: {...this.dish.reference}} : normalizeDish(this.dish), invalid: false, scale_nutrition: true, units: dishUnits};
  },
  computed: {
    fields() { return [
      {key: 'calories', label: i18nText('Calories')}, {key: 'proteinGrams', label: i18nText('Protein (g)')},
      {key: 'carbohydrateGrams', label: i18nText('Carbohydrates (g)')}, {key: 'fatGrams', label: i18nText('Fat (g)')},
      ...nutrientFields.map(field => ({...field, label: `${field.label} (${field.unit})`}))
    ]; },
    unit_label() { return this.units.find(unit => unit.value === this.draft.unit).label; }
  },
  methods: {
    scale(quantity) {
      this.draft.quantity = quantity;
      if (!(quantity > 0)) return;
      if (!this.scale_nutrition) { this.reset_reference(); return; }
      nutritionFields.forEach(key => { this.draft[key] = scaleNutrition(this.draft.reference[key], quantity, this.draft.reference.quantity, key === 'calories' ? 0 : 2); });
    },
    reset_reference() { if (this.draft.quantity > 0) this.draft.reference = dishReference(this.draft); },
    apply() {
      if (this.preserve_snapshot) {
        this.invalid = !this.draft.name.trim() || !(this.draft.quantity > 0) || this.draft.calories === null || nutritionFields.some(key => this.draft[key] != null && this.draft[key] < 0);
        if (!this.invalid) this.$emit('apply', {...this.draft, reference: {...this.draft.reference}});
        return;
      }
      this.invalid = !this.draft.name.trim() || !(this.draft.quantity > 0) || this.draft.calories === null || this.draft.calories < 0
        || requiredNutrientFields.some(field => this.draft[field.key] === null || this.draft[field.key] < 0)
        || !this.draft.nutrientSource.trim()
        || newNutrientFields.some(field => this.draft[field.key] != null && (!this.draft[field.sourceKey].trim() || this.draft[field.key] < 0));
      if (!this.invalid) {
        const saved = {...this.draft, name: this.draft.name.trim()};
        newNutrientFields.forEach(field => {
          saved[field.sourceKey] = saved[field.key] == null ? null : saved[field.sourceKey].trim();
          saved[field.estimatedKey] = saved[field.key] == null ? null : saved[field.estimatedKey];
        });
        this.$emit('apply', saved);
      }
    }
  }
};
</script>

<style scoped>
.dish-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 1rem; }
.dish-name { grid-column: 1 / -1; margin: 0; overflow-wrap: anywhere; }
.scaling-control { display: flex; align-items: center; gap: .75rem; }
.scaling-control label { margin: 0; }
.scaling-control :deep(.p-inputswitch) { flex-shrink: 0; }
.fruit-control { display: flex; align-items: center; gap: .75rem; }
.fruit-control label { margin: 0; }
label { display: block; margin-bottom: .5rem; }
.dish-fields :deep(.p-inputnumber), .dish-fields :deep(.p-inputtext), .dish-fields :deep(.p-dropdown) { width: 100%; min-width: 0; }
.new-nutrient-group { min-width: 0; }
.new-nutrient-group label:not(:first-child) { margin-top: .5rem; }
.new-nutrient-group .fruit-control label { margin: 0; }
@media (max-width: 575px) { .dish-fields { grid-template-columns: minmax(0, 1fr); } }
</style>
