<template>
  <TabView ref="nutritionTabs" class="nutrition-tabs" scrollable :activeIndex="active_tab" @tab-change="change_tab">
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_all" /></p>
    <TabPanel :header="$t('Daily summaries')">
      <DataTable :value="daily_summaries" :paginator="true" :rows="10" :loading="state.loading" responsiveLayout="scroll"
                 paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                 :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
        <Column :header="$t('Date')" headerStyle="width: 111px">
          <template #body="row">{{ row.data.dateFormat }}</template>
        </Column>
        <Column :header="$t('Calories')"><template #body="row">{{ format_nutrition_value(row.data.calories) }} kcal</template></Column>
        <Column :header="$t('Protein')"><template #body="row">{{ format_macro(row.data.proteinGrams, row.data, 4) }}</template></Column>
        <Column :header="$t('Carbohydrates')"><template #body="row">{{ format_macro(row.data.carbohydrateGrams, row.data, 4) }}</template></Column>
        <Column :header="$t('Fat')"><template #body="row">{{ format_macro(row.data.fatGrams, row.data, 9) }}</template></Column>
        <Column :header="$t('Nutrients')" headerStyle="min-width: 19rem" bodyStyle="min-width: 19rem"><template #body="row"><NutrientSummary :summary="row.data.nutrients" :meals="mealsByDate[row.data.dateFormat] || []" /></template></Column>
        <Column :header="$t('Macros')"><template #body="row">{{ row.data.macrosComplete ? $t('Complete') : $t('Incomplete') }}</template></Column>
      </DataTable>
    </TabPanel>
    <TabPanel :header="$t('Meals')">
      <DataTable :value="meals" :paginator="true" :rows="10" :loading="state.loading" responsiveLayout="scroll"
                 paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                 :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
        <template #header>
          <div class="table-header">{{ $t('Meals') }}<CreateMeal :meals="meals" :fasting_periods="fasting_periods" @onSave="load_meals" /></div>
        </template>
        <Column :header="$t('Date')" headerStyle="width: 111px"><template #body="row">{{ row.data.dateFormat }}</template></Column>
        <Column :header="$t('Meal')"><template #body="row">{{ row.data.label() }}</template></Column>
        <Column :header="$t('Start time')"><template #body="row">{{ row.data.mealTimeFormat() }}</template></Column>
        <Column :header="$t('Duration')"><template #body="row">{{ row.data.durationMinutes == null ? '—' : $t('{0} min', row.data.durationMinutes) }}</template></Column>
        <Column :header="$t('Calories')"><template #body="row">{{ format_nutrition_value(row.data.calories) }} kcal</template></Column>
        <Column :header="$t('Rating')"><template #body="row"><MealRating :meal="row.data" empty-label="—" /></template></Column>
        <Column :header="$t('Protein')"><template #body="row">{{ format_macro(row.data.proteinGrams, row.data, 4) }}</template></Column>
        <Column :header="$t('Carbohydrates')"><template #body="row">{{ format_macro(row.data.carbohydrateGrams, row.data, 4) }}</template></Column>
        <Column :header="$t('Fat')"><template #body="row">{{ format_macro(row.data.fatGrams, row.data, 9) }}</template></Column>
        <Column :header="$t('Foods')"><template #body="row"><div v-for="dish in row.data.dishes" :key="dish.id">{{ dish.name }} · {{ dish.calories }} kcal</div><span v-if="!row.data.dishes.length">—</span></template></Column>
        <Column :header="$t('Source')"><template #body="row">{{ row.data.sourceLabel() }}</template></Column>
        <Column :header="$t('Notes')"><template #body="row">{{ row.data.notes || '—' }}</template></Column>
        <Column headerStyle="width: 100px">
          <template #body="row">
            <div class="nutrition-row-actions action-group action-group--compact">
              <CompactAction icon="pi pi-pencil" :aria-label="$t('Edit meal')" @click="edit_meal(row.data)" />
              <CompactAction icon="pi pi-trash" :aria-label="$t('Delete meal')" :action="() => remove_meal(row.data)" :busyLabel="$t('Deleting…')" destructive />
            </div>
          </template>
        </Column>
      </DataTable>
    </TabPanel>
    <TabPanel :header="$t('Fasting periods')">
      <DataTable :value="automatic_fasting_periods" :paginator="true" :rows="10" :loading="state.loading" responsiveLayout="scroll"
                 paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                 :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
        <template #header>
          <div class="table-header">{{ $t('Automatically calculated fasting periods') }}</div>
        </template>
        <Column :header="$t('Start')"><template #body="row">{{ row.data.startTimeFormat }}</template></Column>
        <Column :header="$t('End')"><template #body="row">{{ row.data.endTimeFormat }}</template></Column>
        <Column :header="$t('Duration')"><template #body="row">{{ row.data.durationFormat(now) }}</template></Column>
      </DataTable>
      <DataTable :value="manual_fasting_periods" :paginator="true" :rows="10" :loading="state.loading" responsiveLayout="scroll"
                 paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                 :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
        <template #header>
          <div class="table-header">{{ $t('Manual fasting periods') }}<CreateFastingPeriod @onSave="load_fasting_periods" /></div>
        </template>
        <Column :header="$t('Start')"><template #body="row">{{ row.data.startTimeFormat }}</template></Column>
        <Column :header="$t('End')"><template #body="row">{{ row.data.endTimeFormat }}</template></Column>
        <Column :header="$t('Duration')"><template #body="row">{{ row.data.durationFormat(now) }}</template></Column>
        <Column :header="$t('Notes')"><template #body="row">{{ row.data.notes || '—' }}</template></Column>
        <Column headerStyle="width: 100px">
          <template #body="row">
            <div class="nutrition-row-actions action-group action-group--compact">
              <CompactAction icon="pi pi-pencil" :aria-label="$t('Edit fasting period')" @click="edit_fasting_period(row.data)" />
              <CompactAction icon="pi pi-trash" :aria-label="$t('Delete fasting period')" :action="() => remove_fasting_period(row.data)" :busyLabel="$t('Deleting…')" destructive />
            </div>
          </template>
        </Column>
      </DataTable>
    </TabPanel>
    <TabPanel :header="$t('Dishes')"><DishRecipeList v-if="active_tab === 3" /></TabPanel>
    <TabPanel :header="$t('Foods')"><FoodList v-if="active_tab === 4" /></TabPanel>
  </TabView>
  <FastingPeriodForm @onSave="load_fasting_periods" @onClose="close_fasting_period_edit" v-model:show="display_fasting_period_modal" :fasting_period="fasting_period" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import NutrientSummary from './NutrientSummary.vue';
import FoodList from './FoodList.vue';
import DishRecipeList from './DishRecipeList.vue';
import mealService from '../services/MealService';
import fastingPeriodService from '../services/FastingPeriodService';
import nutritionService from '../services/NutritionService';
import CreateMeal from '@/components/CreateMeal.vue';
import CreateFastingPeriod from '@/components/CreateFastingPeriod.vue';
import FastingPeriodForm from '@/components/FastingPeriodForm.vue';
import {userState} from '../state';
import MealRating from './MealRating.vue';
import {formatNutritionValue} from '@/model/Dish';

export default {
  components: {MealRating, NutrientSummary, FoodList, DishRecipeList, CreateMeal, CreateFastingPeriod, FastingPeriodForm},
  data() {
    return {
      daily_summaries: [],
      meals: [],
      fasting_periods: [],
      fasting_period: null,
      now: new Date(),
      duration_timer: null,
      display_fasting_period_modal: false,
      refresh_error: '',
      state: userState()
    };
  },
  computed: {
    mealsByDate() {
      const groups = {};
      for (const meal of this.meals) {
        (groups[meal.dateFormat] ??= []).push(meal);
      }
      return groups;
    },
    active_tab() { const index = ['summaries', 'meals', 'fasting', 'dishes', 'foods'].indexOf(this.$route.query.tab); return index < 0 ? 0 : index; },
    automatic_fasting_periods() {
      return this.fasting_periods.filter(period => period.source === 'AUTOMATIC');
    },
    manual_fasting_periods() {
      return this.fasting_periods.filter(period => period.source !== 'AUTOMATIC');
    }
  },
  async created() {
    await this.load_all();
  },
  mounted() {
    this.$nextTick(this.reveal_tab);
    window.addEventListener('resize', this.reveal_tab);
    this.duration_timer = setInterval(() => {
      this.now = new Date();
    }, 60000);
  },
  beforeUnmount() {
    window.removeEventListener('resize', this.reveal_tab);
    clearInterval(this.duration_timer);
  },
  methods: {
    format_nutrition_value: formatNutritionValue,
    reveal_tab() { this.$refs.nutritionTabs.$el.querySelector('[role="tab"][aria-selected="true"]').scrollIntoView({block: 'nearest', inline: 'nearest', behavior: 'instant'}); },
    change_tab({index}) { this.$router.replace({query: {...this.$route.query, tab: ['summaries', 'meals', 'fasting', 'dishes', 'foods'][index]}}); },
    async load_all() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        [this.daily_summaries, this.meals, this.fasting_periods] = await Promise.all([
          nutritionService.get_daily_summaries(), mealService.get_all(), fastingPeriodService.get_all()
        ]);
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async load_meals() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        [this.daily_summaries, this.meals, this.fasting_periods] = await Promise.all([nutritionService.get_daily_summaries(), mealService.get_all(), fastingPeriodService.get_all()]);
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async load_fasting_periods() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.fasting_periods = await fastingPeriodService.get_all();
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async remove_meal(meal) {
      if (!confirm(i18nText('Are you sure you want to delete this meal?'))) {
        return;
      }
      try {
        await mealService.delete(meal);
        await this.load_meals();
      } catch (error) {
        this.handle_error(error);
      }
    },
    async remove_fasting_period(period) {
      if (!confirm(i18nText('Are you sure you want to delete this fasting period?'))) {
        return;
      }
      try {
        await fastingPeriodService.delete(period);
        await this.load_fasting_periods();
      } catch (error) {
        this.handle_error(error);
      }
    },
    edit_meal(meal) {
      this.$router.push({path: `/meals/${meal.id}/edit`, query: {from: 'history'}});
    },
    edit_fasting_period(period) {
      this.fasting_period = Object.assign({}, period);
      this.display_fasting_period_modal = true;
    },
    close_fasting_period_edit() {
      this.display_fasting_period_modal = false;
      this.fasting_period = null;
    },
    format_macro(value, nutrition, calories_per_gram) {
      if (value === null) {
        return '—';
      }
      if (nutrition.proteinGrams === null || nutrition.carbohydrateGrams === null || nutrition.fatGrams === null) {
        return `${formatNutritionValue(value)} g`;
      }
      const total_macro_calories = nutrition.proteinGrams * 4 + nutrition.carbohydrateGrams * 4 + nutrition.fatGrams * 9;
      const percentage = total_macro_calories === 0 ? 0 : Math.round(value * calories_per_gram * 100 / total_macro_calories);
      return `${formatNutritionValue(value)} g · ${percentage}%`;
    },
    handle_error(error) {
      this.$log.error(error);
      this.$toast.add({severity: 'error', summary: i18nText('Failed'), detail: error, life: 3000});
    }
  }
};
</script>

<style scoped>
.nutrition-row-actions {
  width: 150px;
  text-align: center;
}
</style>
