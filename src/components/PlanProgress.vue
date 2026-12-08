<template>
  <div class="plan-progress-page">
    <h1>{{ $t('Plan progress') }}</h1>
    <p v-if="loading" role="status">{{ $t('Loading workout plan…') }}</p>
    <p v-else-if="error" role="alert" class="error">{{ error }} <Button :label="$t('Retry')" class="p-button-text" @click="load" /></p>
    <template v-else-if="plan">
      <section v-if="plan.sessionProgress" class="progress-panel" aria-labelledby="plan-sessions-heading">
        <h2 id="plan-sessions-heading">{{ sessionLabel }}</h2>
        <p>{{ date(plan.planStartDate) }} – {{ date(plan.reviewDate) }}</p>
        <PercentageBar :value="sessionPercent" :label="sessionLabel" :value-text="sessionCount" />
        <p class="progress-count">{{ sessionCount }}</p>
      </section>
      <section class="progress-panel" aria-labelledby="plan-goal-heading">
        <h2 id="plan-goal-heading">{{ plan.goal || $t('Goal progress') }}</h2>
        <template v-if="plan.confirmed">
          <p>{{ $t('Two strength sessions on nonconsecutive days each week for {0} consecutive weeks.', plan.targetWeeks) }}</p>
          <PercentageBar :value="goalPercent" :label="$t('Goal progress')" :value-text="goalCount" />
          <p class="progress-count">{{ goalCount }}</p>
          <p v-if="plan.achievedDate">{{ $t('Milestone reached on {0}.', date(plan.achievedDate)) }}</p>
        </template>
        <p v-else>{{ $t('No milestone was set for this plan.') }}</p>
      </section>
      <section class="progress-panel" aria-labelledby="plan-timeline-heading">
        <h2 id="plan-timeline-heading">{{ $t('Plan timeline') }}</h2>
        <template v-if="plan.totalDays">
          <PercentageBar :value="timelinePercent" :label="$t('Time elapsed')" :value-text="timelineCount" />
          <p class="progress-count">{{ timelineCount }}</p>
        </template>
        <dl class="plan-dates">
          <div><dt>{{ $t('Start date') }}</dt><dd>{{ date(plan.planStartDate) }}</dd></div>
          <div v-if="plan.confirmed && plan.trackingStartDate !== plan.planStartDate">
            <dt>{{ $t('Milestone tracking starts') }}</dt><dd>{{ date(plan.trackingStartDate) }}</dd>
          </div>
          <div><dt>{{ $t('Planned finish') }}</dt><dd>{{ plan.plannedFinishDate ? date(plan.plannedFinishDate) : $t('Not set') }}</dd></div>
          <div v-if="plan.actualFinishDate"><dt>{{ $t('Actual finish') }}</dt><dd>{{ date(plan.actualFinishDate) }}</dd></div>
        </dl>
      </section>
      <details v-if="plan.confirmed" class="progress-panel">
        <summary>{{ $t('Weekly history') }}</summary>
        <p v-if="!plan.weeks.length">{{ $t('No weeks to show yet.') }}</p>
        <ul v-else class="progress-weeks">
          <li v-for="week in history" :key="week.startDate">
            <strong>{{ date(week.fromDate) }} – {{ date(week.throughDate) }}</strong>
            <span v-if="!week.workoutDates.length">{{ $t('No workouts recorded') }}</span>
            <span v-else-if="!week.trainingDates.length">{{ $t('No planned strength sessions recorded') }}</span>
            <span v-else>{{ $t('Recorded strength days: {0}', week.trainingDates.map(date).join(', ')) }}</span>
            <small v-if="week.qualifies">{{ $t('Weekly target met') }}</small>
            <small v-else-if="week.partial">{{ $t('Partial week') }}</small>
          </li>
        </ul>
      </details>
    </template>
    <p v-else>{{ $t('No weekly plan yet.') }}</p>
    <nav v-if="!loading && !error" class="progress-links" :aria-label="$t('Related pages')">
      <router-link :to="workoutLink">{{ $t('Weekly plan') }}</router-link>
      <router-link to="/routines">{{ $t('Routines') }}</router-link>
      <router-link to="/plan">{{ $t('Goal and plan') }}</router-link>
    </nav>
  </div>
</template>

<script>
import {localizedDay} from '../i18n/format';
import progressService from '../services/PlanProgressService';
import workoutService from '../services/WorkoutPlanService';
import PercentageBar from './PercentageBar.vue';

export default {
  name: 'PlanProgress',
  components: {PercentageBar},
  data() { return {plan: null, error: '', loading: true, request: 0}; },
  computed: {
    sessionLabel() { return this.plan.sessionProgress.walksOnly ? this.$t('Planned walks') : this.$t('Planned sessions'); },
    sessionPercent() {
      const {logged, planned} = this.plan.sessionProgress;
      return Math.round(100 * logged / planned);
    },
    sessionCount() {
      const {logged, planned} = this.plan.sessionProgress;
      return this.$t('{0} of {1} logged', logged, planned);
    },
    progressWeeks() { return this.plan.achievedDate ? this.plan.targetWeeks : this.plan.currentStreak; },
    goalPercent() { return Math.min(100, Math.round(100 * this.progressWeeks / this.plan.targetWeeks)); },
    goalCount() { return this.$t('{0} of {1} consecutive weeks at target', this.progressWeeks, this.plan.targetWeeks); },
    timelinePercent() { return Math.round(100 * this.plan.elapsedDays / this.plan.totalDays); },
    timelineCount() {
      const {elapsedDays, totalDays} = this.plan;
      return elapsedDays % 7 === 0 && totalDays % 7 === 0
        ? this.$t('{0} of {1} weeks elapsed', elapsedDays / 7, totalDays / 7)
        : this.$t('{0} of {1} days elapsed', elapsedDays, totalDays);
    },
    history() { return [...this.plan.weeks].reverse(); },
    workoutLink() {
      const query = {tab: 'plan'};
      if (this.plan?.actualFinishDate) query.planId = this.plan.planId;
      return {path: '/workouts', query};
    }
  },
  watch: {'$route.query.planId': {immediate: true, handler: 'load'}},
  methods: {
    date(value) { return localizedDay(value).format('D MMM YYYY'); },
    async load() {
      const request = ++this.request;
      this.loading = true;
      this.error = '';
      try {
        const id = this.$route.query.planId;
        let result = id ? await progressService.get(id) : await progressService.current();
        if (!id && !result) {
          const previous = await workoutService.archive();
          if (previous.items.length) result = await progressService.get(previous.items[0].id);
        }
        if (request === this.request) this.plan = result;
      } catch (error) {
        if (request === this.request) this.error = error.message;
      } finally {
        if (request === this.request) this.loading = false;
      }
    }
  }
};
</script>

<style scoped>
.plan-progress-page { max-width: 46rem; overflow-wrap: anywhere; }
.progress-panel { margin: 0 0 1rem; padding: 1rem; border: 1px solid #c8c8c8; border-radius: 4px; background: #fff; }
.progress-panel h2 { margin: 0 0 .75rem; font-size: 1.1rem; }
.progress-panel p { margin: .5rem 0 .75rem; }
.progress-panel p:last-child { margin-bottom: 0; }
.progress-count { color: #485762; }
.plan-dates { margin: .75rem 0 0; }
.plan-dates div { display: flex; justify-content: space-between; gap: .75rem; padding: .5rem 0; border-top: 1px solid #dedede; }
.plan-dates dd { margin: 0; text-align: right; }
.progress-panel summary { cursor: pointer; color: #245b83; font-weight: 600; }
.progress-weeks { padding: 0; margin: .75rem 0 0; list-style: none; }
.progress-weeks li { display: grid; gap: .25rem; padding: .65rem 0; border-top: 1px solid #dedede; }
.progress-links { display: flex; flex-wrap: wrap; gap: .5rem 1rem; }
.progress-links a { display: inline-flex; align-items: center; min-height: 44px; color: #245b83; }
</style>
