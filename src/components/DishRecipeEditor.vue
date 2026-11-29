<template>
  <section class="recipe-editor">
    <h1>{{ $t('Edit dish') }}</h1>
    <p v-if="loading" role="status">{{ $t('Loading dish…') }}</p>
    <template v-else-if="error"><p role="alert">{{ error }}</p><Button :label="$t('Retry')" class="p-button-outlined" @click="load" /><Button :label="$t('Back')" class="p-button-outlined" @click="leave" /></template>
    <template v-else-if="recipe"><p>{{ $t('Changes apply to future uses. Existing meals stay unchanged.') }}</p><DishRecipeForm ref="form" :recipe="recipe" :foods="foods" editableIngredients @saved="leave" @close="leave" /></template>
  </section>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import DishRecipeForm from './DishRecipeForm.vue';
import recipeService from '../services/DishRecipeService';
import foodService from '../services/FoodService';
import {userState} from '../state';
export default {
  components: {DishRecipeForm},
  data() { return {state: userState(), loading: true, recipe: null, foods: [], error: ''}; },
  watch: {'state.user.profile': {immediate: true, handler(profile) { if (profile) this.load(); }}},
  mounted() { window.addEventListener('beforeunload', this.before_unload); },
  beforeUnmount() { window.removeEventListener('beforeunload', this.before_unload); },
  beforeRouteLeave() { if (this.$refs.form?.saving) return false; return !this.$refs.form?.dirty || window.confirm(i18nText('Discard unsaved dish changes?')); },
  methods: {
    async load() { this.loading = true; this.error = ''; try { const [recipe, foods] = await Promise.all([recipeService.get(this.$route.params.id), foodService.get_all()]); this.recipe = recipe; this.foods = foods; } catch { this.error = i18nText('Unable to load this dish. It may have been deleted.'); } finally { this.loading = false; } },
    leave() { this.$router.push({path: '/calories', query: {tab: 'dishes'}}); },
    before_unload(event) { if (this.$refs.form?.dirty) { event.preventDefault(); event.returnValue = ''; } }
  }
};
</script>
<style scoped>
.recipe-editor { max-width: 60rem; padding: 1rem; margin: 0 auto; }
h1 { font-size: 1.5rem; }
</style>
