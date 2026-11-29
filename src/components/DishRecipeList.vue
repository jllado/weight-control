<template>
  <section :aria-label="$t('Dishes')">
    <label for="dish-search">{{ $t('Search dishes') }}</label><InputText id="dish-search" v-model="search" class="dish-search" />
    <p v-if="error" role="alert">{{ error }} <Button :label="$t('Retry')" class="p-button-text" @click="load" /></p>
    <DataTable :value="filtered" :loading="loading" :paginator="true" :rows="10" responsiveLayout="scroll">
      <template #empty>{{ $t('No saved dishes.') }}</template>
      <Column field="name" :header="$t('Dish')"><template #body="{data}"><span class="dish-name">{{ data.name }}</span><small class="mobile-dish-details">{{ data.servings }} {{ $t('servings ·') }} {{ calories(data) }} / serving</small></template></Column>
      <Column field="servings" :header="$t('Recipe servings')" headerClass="recipe-detail-column" bodyClass="recipe-detail-column" />
      <Column :header="$t('Calories per serving')" headerClass="recipe-detail-column" bodyClass="recipe-detail-column"><template #body="{data}">{{ calories(data) }}</template></Column>
      <Column :header="$t('Actions')" headerStyle="width: 6rem"><template #body="{data}"><div class="dish-actions action-group action-group--compact"><CompactAction icon="pi pi-pencil" :aria-label="$t('Edit dish')" @click="$router.push(`/dishes/${data.id}/edit`)" /><CompactAction icon="pi pi-trash" :aria-label="$t('Delete dish')" :action="() => remove(data)" :busyLabel="$t('Deleting…')" destructive /></div></template></Column>
    </DataTable>
  </section>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import service from '../services/DishRecipeService';
import {scaleRecipe, foodTotals} from '../model/Dish';
export default {
  data() { return {recipes: [], search: '', loading: false, error: ''}; },
  mounted() { this.load(); },
  computed: {filtered() { return this.recipes.filter(recipe => recipe.name.toLowerCase().includes(this.search.trim().toLowerCase())); }},
  methods: {
    async load() { this.loading = true; this.error = ''; try { this.recipes = await service.get_all(); } catch { this.error = i18nText('Unable to load dishes.'); } finally { this.loading = false; } },
    calories(recipe) { try { return `${foodTotals(scaleRecipe(recipe, 1)).calories} kcal`; } catch { return i18nText('Outside supported portion range'); } },
    async remove(recipe) { if (!confirm(i18nText('Delete “{0}”? Existing meals will stay unchanged.', recipe.name))) return; try { await service.delete(recipe.id); this.recipes = this.recipes.filter(item => item.id !== recipe.id); } catch (error) { this.error = i18nText('Unable to delete the dish. ') + error.message; } }
  }
};
</script>
<style scoped>
label { display: block; margin-bottom: .5rem; }
.dish-search { width: 100%; margin-bottom: 1rem; }
.dish-name { overflow-wrap: anywhere; }
.mobile-dish-details { display: none; }
@media (max-width: 575px) {
  :deep(.recipe-detail-column) { display: none; }
  .mobile-dish-details { display: block; margin-top: .5rem; }
}
</style>
