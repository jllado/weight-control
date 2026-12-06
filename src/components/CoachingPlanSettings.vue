<template>
  <Panel :header="$t('Active coaching plan')" class="p-mt-3">
    <SaveFields :saving="saving">
    <div class="p-fluid p-formgrid p-grid coaching-plan-form">
      <div class="p-field p-col-12">
        <label for="coaching-plan-goal">{{ $t('Goal') }}</label>
        <textarea id="coaching-plan-goal" v-model="plan.goal" class="p-inputtext p-component plan-goal" rows="3" maxlength="255" :placeholder="$t('For example: Lose weight while building strength safely')" />
        <span class="error">{{ errors.goal }}</span>
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-principles">{{ $t('Guidelines') }}</label>
        <textarea id="coaching-plan-principles" v-model="principlesText" class="p-inputtext p-component plan-list" rows="4" :placeholder="$t('One guideline per line, for example: Protect my lower back')" />
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-priorities">{{ $t('Focus areas') }}</label>
        <textarea id="coaching-plan-priorities" v-model="prioritiesText" class="p-inputtext p-component plan-list" rows="4" :placeholder="$t('One focus area per line, for example: Training consistency')" />
        <small class="field-help">{{ $t('What matters most, listed from highest to lowest priority.') }}</small>
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-actions">{{ $t('Next actions') }}</label>
        <textarea id="coaching-plan-actions" v-model="actionsText" class="p-inputtext p-component plan-list" rows="4" :placeholder="$t('One action per line, for example: Complete three strength sessions each week')" />
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-notes">{{ $t('Notes (optional)') }}</label>
        <textarea id="coaching-plan-notes" v-model="plan.notes" class="p-inputtext p-component plan-notes" rows="4" />
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-start-date">{{ $t('Start date') }}</label>
        <Calendar inputId="coaching-plan-start-date" v-model="plan.startDate" dateFormat="dd/mm/yy" appendTo="body" />
        <span class="error">{{ errors.startDate }}</span>
      </div>
      <div class="p-field p-col-12 p-md-6">
        <label for="coaching-plan-review-date">{{ $t('Review date (optional)') }}</label>
        <Calendar inputId="coaching-plan-review-date" v-model="plan.reviewDate" dateFormat="dd/mm/yy" appendTo="body" showButtonBar />
        <span class="error">{{ errors.reviewDate }}</span>
      </div>
    </div>
    </SaveFields>
    <Button :label="(saving || loading) ? $t('Saving…') : $t('Save')" icon="pi pi-check" @click="save" :loading="saving || loading" :aria-busy="saving || loading" :disabled="saving || loading || milestoneSaving" />
  </Panel>
  <PlanMilestoneSettings ref="milestone" :goal="plan.goal.trim()" :goal-start-date="goalStartDate" :goal-busy="loading || saving" @saving="milestoneSaving = $event" />
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import dayjs from 'dayjs';
import CoachingPlan from '../model/CoachingPlan';
import PlanMilestoneSettings from './PlanMilestoneSettings.vue';
import coachingPlanService from '../services/CoachingPlanService';

export default {
  name: 'CoachingPlanSettings',
  components: {PlanMilestoneSettings},
  computed: {
    goalStartDate() { return this.plan.startDate ? dayjs(this.plan.startDate).format('YYYY-MM-DD') : null; }
  },
  data() {
    return {
      plan: new CoachingPlan(),
      principlesText: '',
      prioritiesText: '',
      actionsText: '',
      errors: {},
      loading: false,
      saving: false,
      milestoneSaving: false
    };
  },
  async created() {
    await this.load();
  },
  methods: {
    async load() {
      this.loading = true;
      try {
        const plan = await coachingPlanService.get();
        if (plan) {
          this.setPlan(plan);
        }
      } catch (e) {
        this.handleError(e);
      } finally {
        this.loading = false;
      }
    },
    setPlan(plan) {
      this.plan = plan;
      this.principlesText = plan.principles.join('\n');
      this.prioritiesText = plan.priorities.join('\n');
      this.actionsText = plan.actions.join('\n');
    },
    async save() {
      if (!this.validate()) {
        return;
      }
      const plan = new CoachingPlan({
        ...this.plan,
        principles: this.lines(this.principlesText),
        priorities: this.lines(this.prioritiesText),
        actions: this.lines(this.actionsText)
      });
      this.saving = true;
      try {
        this.setPlan(await coachingPlanService.save(plan));
        this.$toast.add({severity: 'success', summary: i18nText('Coaching plan saved'), life: 3000});
        await this.$refs.milestone?.load();
      } catch (e) {
        this.handleError(e);
      } finally {
        this.saving = false;
      }
    },
    validate() {
      const errors = {};
      if (!this.plan.goal.trim()) {
        errors.goal = i18nText('Goal is required');
      }
      if (!this.plan.startDate) {
        errors.startDate = i18nText('Start date is required');
      }
      if (this.plan.reviewDate && dayjs(this.plan.startDate).isAfter(this.plan.reviewDate, 'day')) {
        errors.reviewDate = i18nText('Review date must not be before the start date');
      }
      this.errors = errors;
      return Object.keys(errors).length === 0;
    },
    lines(value) {
      return value.split('\n').map(line => line.trim()).filter(Boolean);
    },
    handleError(e) {
      this.$log.error(e);
      this.$toast.add({severity: 'error', summary: i18nText('Coaching plan failed'), detail: e, life: 3000});
    }
  }
};
</script>

<style scoped>
.coaching-plan-form {
  margin-top: 1rem;
}
.plan-goal,
.plan-list,
.plan-notes {
  resize: vertical;
  width: 100%;
}
.field-help {
  display: block;
  color: var(--text-color-secondary);
  margin-bottom: 0.35rem;
}
</style>
