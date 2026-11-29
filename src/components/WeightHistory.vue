<template>
  <div>
    <p v-if="refresh_error" role="alert">{{ refresh_error }} <Button :label="$t('Retry')" class="p-button-text" @click="load_weights" /></p>
    <DataTable :value="this.weights" :paginator="true" :rows="10" :loading="this.state.loading" responsiveLayout="scroll"
               paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
               :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')" >
      <template #header>
        <div class="table-header">
          {{ $t('Weights') }}
          <CreateWeight @onSave="load_weights" />
        </div>
      </template>
      <Column :header="$t('Date')" headerStyle="width: 111px">
        <template #body="weight" >
          {{ weight.data.dateFormat }}
        </template>
      </Column>
      <Column :header="$t('Weight')" >
        <template #body="weight" >
          {{ displayNumber(weight.data.weight) }}kg <span class="extra_info" v-bind:class="{'bad': weight.data.lost_weight > 0, 'good': weight.data.lost_weight <= 0}">{{ weight.data.lost_weight > 0 ? '+' : '' }}{{ displayNumber(weight.data.lost_weight) }}kg</span>
        </template>
      </Column>
      <Column :header="$t('Performance week')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="weight">
          <template v-if="weight.data.performance_week">
            <div>{{ format_performance_week(weight.data.performance_week) }}</div>
            <span v-if="weight.data.performance_week.routineCompletionPercentage !== null" class="extra_info">{{ displayNumber(weight.data.performance_week.routineCompletionPercentage) }}{{ $t('% routines') }}</span>
            <span v-else class="extra_info">{{ $t('No routine data') }}</span>
          </template>
          <span v-else class="extra_info">{{ $t('Not a weekly weigh-in') }}</span>
        </template>
      </Column>
      <Column :header="$t('Fat')" >
        <template #body="weight" >
          {{ displayNumber(weight.data.fat) }}kg <span class="extra_info">{{ displayNumber(weight.data.fat_percentage) }}%</span> <span class="extra_info" v-bind:class="{'bad': weight.data.lost_fat > 0, 'good': weight.data.lost_fat <= 0}">{{ weight.data.lost_fat > 0 ? '+' : '' }}{{ displayNumber(weight.data.lost_fat) }}kg</span>
        </template>
      </Column>
      <Column :header="$t('Muscle')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="weight">
          {{ displayNumber(weight.data.muscle) }}kg <span class="extra_info">{{ displayNumber(weight.data.muscle_percentage) }}%</span> <span class="extra_info" v-bind:class="{'good': weight.data.lost_muscle >= 0, 'bad': weight.data.lost_muscle < 0}">{{ weight.data.lost_muscle > 0 ? '+' : '' }}{{ displayNumber(weight.data.lost_muscle) }}kg</span>
        </template>
      </Column>
      <Column :header="$t('Status')" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="weight">
          <span :style="{color: weight.data.status().color}">{{ $t(weight.data.status().name) }}</span>
        </template>
      </Column>
      <Column header="BMI" headerClass="mobile-none" bodyClass="mobile-none">
        <template #body="weight">
          <span :style="{color: weight.data.bmi().status().color}">{{ $t(weight.data.bmi().status().name) }}</span>
        </template>
      </Column>
      <Column headerStyle="width: 100px" >
        <template #body="weight">
          <div class="action-group action-group--compact">
            <CompactAction icon="pi pi-pencil" @click="edit(weight.data)" :aria-label="$t('Edit')" />
            <CompactAction icon="pi pi-trash" :action="() => remove(weight.data)" :busyLabel="$t('Deleting…')" :aria-label="$t('Delete')" destructive />
          </div>
        </template>
      </Column>
    </DataTable>
    <WeightForm @onSave="load_weights" @onClose="close_edit" v-model:show="display_edit_modal" v-model:weight="weight" />

  </div>
</template>

<script>
import {displayLocale, displayNumber} from '../i18n/format.js';
import {t as i18nText} from '../i18n/language.js';

import service from '../services/WeightService';
import CreateWeight from "@/components/CreateWeight.vue";
import WeightForm from "@/components/WeightForm.vue";
import { userState } from '../state';

export default {
  components: {CreateWeight, WeightForm},
  data() {
    return {
      weight: null,
      weights: [],
      display_edit_modal: false,
      refresh_error: '',
      state: userState()
    }
  },
  async created () {
    await this.load_weights();
  },
  methods: {
    displayNumber,
    async load_weights() {
      this.state.loading = true;
      this.refresh_error = '';
      try {
        this.weights = await service.get_all_by(this.state.user.mail);
      } catch (error) {
        this.refresh_error = i18nText('Unable to refresh entries. ') + error.message;
      } finally {
        this.state.loading = false;
      }
    },
    async remove(weight) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) {
        return;
      }
      await service.delete(weight)
          .then(async () => {
            await this.load_weights();
          })
          .catch(e => {
            this.handle_error(e)
          });
    },
    async edit(weight) {
      this.weight = Object.assign({}, weight);
      this.display_edit_modal = true;
    },
    format_performance_week(performanceWeek) {
      return `${new Date(performanceWeek.startDate).toLocaleDateString(displayLocale())}–${new Date(performanceWeek.endDate).toLocaleDateString(displayLocale())}`;
    },
    close_edit() {
      this.display_edit_modal = false;
    },
    handle_error(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e, life: 3000});
    }
  }
}
</script>
