<template>
  <Panel :header="$t('Strength milestone')" class="p-mt-3">
    <p v-if="loading" role="status">{{ $t('Loading workout plan…') }}</p>
    <p v-else-if="loadError" role="alert" class="error">
      {{ loadError }} <Button :label="$t('Retry')" class="p-button-text" @click="load" />
    </p>
    <template v-else-if="progress">
      <p>{{ $t('Workout plan starts {0} · Review {1}', date(progress.planStartDate), date(progress.reviewDate)) }}</p>
      <p v-if="!progress.goal">{{ $t('Save a coaching goal above to set a strength milestone.') }}</p>
      <template v-else>
        <p>{{ $t('Complete two planned strength sessions on nonconsecutive days each week.') }}</p>
        <p v-if="!progress.confirmed">{{ $t('Four consecutive weeks is a suggested starting point. Choose your duration and finish date.') }}</p>
        <SaveFields :saving="saving">
          <div class="p-fluid p-formgrid p-grid">
            <div class="p-field p-col-12 p-md-6">
              <label for="milestone-weeks">{{ $t('Consecutive weeks') }}</label>
              <input id="milestone-weeks" v-model.number="targetWeeks" type="number" min="1" step="1" required
                class="p-inputtext p-component" :aria-invalid="!!errors.weeks" aria-describedby="milestone-weeks-error" />
              <span id="milestone-weeks-error" class="error">{{ errors.weeks }}</span>
            </div>
            <div class="p-field p-col-12 p-md-6">
              <label for="milestone-finish">{{ $t('Planned finish date') }}</label>
              <input id="milestone-finish" v-model="plannedFinishDate" type="date" :min="earliestFinish" required
                class="p-inputtext p-component" :aria-invalid="!!errors.finish" aria-describedby="milestone-finish-error" />
              <span id="milestone-finish-error" class="error">{{ errors.finish }}</span>
            </div>
          </div>
        </SaveFields>
        <p v-if="!goalMatches && !goalBusy" role="status">{{ $t('Save the coaching goal and start date above before confirming the milestone.') }}</p>
        <Button :label="saving ? $t('Saving…') : progress.confirmed ? $t('Save milestone') : $t('Confirm milestone')" icon="pi pi-check"
          :loading="saving" :aria-busy="saving" :disabled="saving || goalBusy || !goalMatches" @click="save" />
      </template>
    </template>
    <p v-else>{{ $t('Create a weekly workout plan to set a strength milestone.') }}</p>
    <p v-if="saveError" role="alert" class="error">{{ saveError }}</p>
    <nav class="action-group p-mt-3" :aria-label="$t('Workout plan links')">
      <router-link :to="{name: 'WorkoutDiary', query: {tab: 'plan'}}" class="p-button p-component p-button-outlined">
        <span class="p-button-label">{{ $t('Weekly workout plan') }}</span>
      </router-link>
      <router-link v-if="!loading && !loadError && progress" :to="{path: '/plan/progress', query: {planId: progress.planId}}" class="p-button p-component p-button-outlined">
        <span class="p-button-label">{{ $t('Plan progress') }}</span>
      </router-link>
    </nav>
  </Panel>
</template>

<script>
import {localizedDay} from '../i18n/format';
import planProgressService from '../services/PlanProgressService';

export default {
  name: 'PlanMilestoneSettings',
  emits: ['saving'],
  props: {
    goal: {type: String, required: true},
    goalStartDate: String,
    goalBusy: Boolean
  },
  data() {
    return {progress: null, targetWeeks: null, plannedFinishDate: '', loading: false, saving: false,
      requestId: 0, loadError: '', saveError: '', errors: {}};
  },
  computed: {
    draftChanged() {
      const initialWeeks = this.progress.confirmed ? this.progress.targetWeeks : null;
      return this.targetWeeks !== initialWeeks || this.plannedFinishDate !== (this.progress.plannedFinishDate || '');
    },
    goalMatches() {
      return this.goal === this.progress.goal && this.goalStartDate === this.progress.goalStartDate;
    },
    earliestFinish() {
      return this.progress.planStartDate > this.progress.goalStartDate ? this.progress.planStartDate : this.progress.goalStartDate;
    }
  },
  created() { this.load(); },
  methods: {
    date(value) { return localizedDay(value).format('D MMM YYYY'); },
    setProgress(progress, preserveDraft) {
      this.progress = progress;
      if (!preserveDraft) {
        this.targetWeeks = progress?.confirmed ? progress.targetWeeks : null;
        this.plannedFinishDate = progress?.plannedFinishDate || '';
        this.errors = {};
      }
    },
    async load() {
      const requestId = ++this.requestId;
      this.loading = true;
      this.loadError = '';
      this.saveError = '';
      try {
        const progress = await planProgressService.current();
        if (requestId !== this.requestId) return;
        const samePlan = this.progress && this.progress.planId === progress?.planId;
        this.setProgress(progress, samePlan && this.draftChanged);
      } catch (e) {
        if (requestId === this.requestId) this.loadError = e.message;
      } finally {
        if (requestId === this.requestId) this.loading = false;
      }
    },
    async save() {
      this.errors = {};
      this.saveError = '';
      if (!Number.isInteger(this.targetWeeks) || this.targetWeeks < 1) this.errors.weeks = this.$t('Enter a whole number of weeks of at least one.');
      if (!this.plannedFinishDate || this.plannedFinishDate < this.earliestFinish) this.errors.finish = this.$t('Choose a finish date on or after both start dates.');
      if (Object.keys(this.errors).length) return;
      this.saving = true;
      this.$emit('saving', true);
      const {planId, goal, goalStartDate, planStartDate} = this.progress;
      try {
        const progress = await planProgressService.save(planId, {goal, goalStartDate, planStartDate,
          plannedFinishDate: this.plannedFinishDate, targetWeeks: this.targetWeeks, confirmed: true});
        this.setProgress(progress, false);
        this.$toast.add({severity: 'success', summary: this.$t('Strength milestone saved'), life: 3000});
      } catch (e) {
        if (e.status === 409) await this.load();
        this.saveError = e.message;
      } finally {
        this.saving = false;
        this.$emit('saving', false);
      }
    }
  }
};
</script>

<style scoped>
.action-group a { text-decoration: none; }
</style>
