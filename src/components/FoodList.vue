<template>
  <section :aria-label="$t('Foods')">
    <p>{{ $t('Changes apply to future uses. Existing meals and saved dishes stay unchanged.') }}</p>
    <div class="food-toolbar"><div class="food-search"><label for="food-search">{{ $t('Search foods') }}</label><InputText id="food-search" v-model="search" /></div><Button :label="$t('Add food')" icon="pi pi-plus" @click="add" /></div>
    <p v-if="error" role="alert">{{ error }} <Button :label="$t('Retry')" class="p-button-text" @click="load" /></p>
    <DataTable :value="filtered" :loading="loading" :paginator="true" :rows="10" v-model:first="first" responsiveLayout="scroll">
      <template #empty>{{ search.trim() ? $t('No matching foods.') : $t('No saved foods.') }}</template>
      <Column field="name" :header="$t('Food')"><template #body="{data}"><span class="food-name">{{ data.name }}</span><small class="mobile-food-details">{{ quantity_label(data) }} · {{ data.calories }} kcal<br>{{ macro_summary(data) }}</small></template></Column>
      <Column :header="$t('Quantity')" headerClass="food-detail-column" bodyClass="food-detail-column"><template #body="{data}">{{ quantity_label(data) }}</template></Column>
      <Column :header="$t('Calories')" headerClass="food-detail-column" bodyClass="food-detail-column"><template #body="{data}">{{ data.calories }} kcal</template></Column>
      <Column v-for="field in macros" :key="field.key" :header="field.label" headerClass="food-detail-column" bodyClass="food-detail-column"><template #body="{data}">{{ data[field.key] === null ? '—' : `${data[field.key]} g` }}</template></Column>
      <Column :header="$t('Actions')" headerStyle="width: 6rem"><template #body="{data}"><div class="food-actions action-group action-group--compact"><CompactAction icon="pi pi-pencil" :aria-label="$t('Edit {0}', data.name)" @click="edit(data)" /><CompactAction icon="pi pi-trash" :aria-label="$t('Delete {0}', data.name)" :action="() => remove(data)" :busyLabel="$t('Deleting…')" destructive /></div></template></Column>
    </DataTable>
    <DishForm v-if="draft" :dish="draft" saveLabel="Save" :saving="saving" :error="save_error" @apply="save" @close="draft = null" />
  </section>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import DishForm from './DishForm.vue';
import service from '../services/FoodService';
import {normalizeDish, quantityLabel, macroSummary} from '../model/Dish';
export default {
  components: {DishForm},
  data() { return {foods: [], search: '', first: 0, loading: false, error: '', draft: null, saving: false, save_error: '', macros: [{key: 'proteinGrams', get label() { return i18nText('Protein'); }}, {key: 'carbohydrateGrams', get label() { return i18nText('Carbohydrates'); }}, {key: 'fatGrams', get label() { return i18nText('Fat'); }}]}; },
  computed: {filtered() { return this.foods.filter(food => food.name.toLowerCase().includes(this.search.trim().toLowerCase())).sort((a, b) => a.name.localeCompare(b.name)); }},
  watch: {search() { this.first = 0; }},
  mounted() { this.load(); },
  methods: {
    quantity_label: quantityLabel,
    macro_summary: macroSummary,
    async load() { this.loading = true; this.error = ''; try { this.foods = await service.get_all(); } catch { this.error = i18nText('Unable to load foods.'); } finally { this.loading = false; } },
    add() { this.edit(normalizeDish({name: '', calories: null, proteinGrams: null, carbohydrateGrams: null, fatGrams: null})); },
    edit(food) { this.save_error = ''; this.draft = food; },
    async save(food) {
      this.saving = true; this.save_error = '';
      try {
        const saved = await service.save(food);
        this.foods = [...this.foods.filter(item => item.id !== saved.id), saved];
        this.first = 0; this.draft = null;
        this.$toast.add({severity: 'success', summary: i18nText('Food saved'), life: 3000});
      } catch (error) { this.save_error = i18nText('Unable to save the food. ') + error.message; } finally { this.saving = false; }
    },
    async remove(food) {
      if (!confirm(i18nText('Delete “{0}”? Existing meals and saved dishes will stay unchanged.', food.name))) return;
      try { await service.delete(food.id); this.foods = this.foods.filter(item => item.id !== food.id); this.first = 0; this.error = ''; } catch (error) { this.error = i18nText('Unable to delete the food. ') + error.message; }
    }
  }
};
</script>
<style scoped>
.food-toolbar { display: flex; align-items: flex-end; gap: 1rem; margin-bottom: 1rem; }
.food-search { flex: 1; min-width: 0; }
label { display: block; margin-bottom: .5rem; }
.food-search :deep(.p-inputtext) { width: 100%; }
.food-name { overflow-wrap: anywhere; }
.mobile-food-details { display: none; }
@media (max-width: 960px) {
  :deep(.food-detail-column) { display: none; }
  .mobile-food-details { display: block; margin-top: .5rem; }
}
@media (max-width: 575px) {
  .food-toolbar { align-items: stretch; flex-direction: column; }
}
</style>
