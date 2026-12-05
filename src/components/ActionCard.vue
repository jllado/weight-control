<template>
  <article class="action-card" :class="{'action-card--compact': compact, 'action-card--completed': completion}" :aria-label="row.wording">
    <canvas v-if="completion" ref="confettiCanvas" class="action-confetti" aria-hidden="true" />
    <div class="action-card-heading">
      <div>
        <h3 ref="heading" tabindex="-1">{{ row.wording }}</h3>
        <p v-if="!compact" class="action-source">{{ row.sourceLabel || $t('Custom action') }}</p>
      </div>
      <CompactAction v-if="!compact && !readOnly" :disabled="saving" icon="pi pi-pencil" :aria-label="$t('Edit ') + row.wording" @click="$emit('edit', attempt)" />
    </div>
    <div class="action-progress" aria-live="polite"><strong>{{ row.streak }} / {{ row.targetDays }}</strong> {{ $t('consecutive days') }}<span v-if="row.status === 'SCHEDULED'">{{ ' ' + $t('· Starts') }} {{ row.startDate }}</span><span v-else> · {{ statusLabel }}</span></div>
    <div class="action-streak-bar" :class="'action-streak-bar--' + progressBand" role="progressbar"
      :aria-label="row.percentage + $t('% of target')" aria-valuemin="0" aria-valuemax="100" :aria-valuenow="row.percentage">
      <span class="action-streak-fill" :style="{width: row.percentage + '%'}" />
      <strong class="action-streak-label">{{ row.percentage }}%</strong>
    </div>
    <div v-if="!compact" class="action-days" :aria-label="$t('Recent check-ins')">
      <div v-for="day in recentDays" :key="day.date" :class="{'action-day--checked': day.checked}"><span>{{ day.label }}</span><strong>{{ day.checked ? '✓' : '—' }}</strong></div>
    </div>
    <div class="action-card-footer">
      <span>{{ row.checked ? $t('Checked') : row.status === 'SCHEDULED' ? $t('Scheduled') : $t('Not checked') }}</span>
      <div class="action-group action-group--compact">
        <CompactAction v-if="canCheck" :disabled="saving" :icon="row.checked ? 'pi pi-undo' : 'pi pi-plus'" :aria-label="(row.checked ? $t('Undo ') : $t('Complete ')) + row.wording" :class="row.checked ? 'p-button-warning' : 'p-button-success'" :action="() => check(date, !row.checked)" />
        <CompactAction v-if="!compact && !readOnly && ['ACTIVE', 'SCHEDULED'].includes(row.status)" :disabled="saving" icon="pi pi-stop" :aria-label="$t('Stop ') + row.wording" @click="showStop = true" />
        <CompactAction v-if="!compact && !readOnly && !completion && ['STOPPED', 'COMPLETED'].includes(row.status)" :disabled="saving" icon="pi pi-refresh" :aria-label="$t('Start again: ') + row.wording" @click="$emit('restart', attempt)" />
      </div>
    </div>
    <details v-if="!compact" class="action-history">
      <summary>{{ $t('View check-ins') }}</summary>
      <p>{{ $t('Best streak:') }} {{ row.bestStreak }} {{ $t('days') }}<span v-if="row.stoppedDate">{{ ' ' + $t('· Stopped') }} {{ row.stoppedDate }}</span><span v-if="row.completedDate">{{ ' ' + $t('· Completed') }} {{ row.completedDate }}</span></p>
      <p v-if="!row.checkinDates.length">{{ $t('No check-ins yet.') }}</p>
      <ul v-else><li v-for="day in row.checkinDates" :key="day">{{ day }} ✓</li></ul>
      <template v-if="!readOnly"><label :for="'correction-' + row.id">{{ $t('Check-in date') }}</label>
      <div class="correction-row">
        <InputText :id="'correction-' + row.id" v-model="correctionDate" type="date" :min="row.startDate" :max="correctionMax" />
        <CompactAction :icon="correctionChecked ? 'pi pi-undo' : 'pi pi-plus'" :aria-label="(correctionChecked ? $t('Undo check-in for ') : $t('Complete check-in for ')) + correctionDate" :disabled="saving || !correctionAllowed" :class="correctionChecked ? 'p-button-warning' : 'p-button-success'" :action="() => check(correctionDate, !correctionChecked)" />
      </div></template>
    </details>
    <Dialog v-model:visible="showStop" appendTo="body" modal :header="$t('Stop this attempt?')" :closable="!stopping" :closeOnEscape="!stopping" :style="{width: 'min(28rem, calc(100vw - 2rem))'}">
      <p>{{ $t('Stopping preserves this attempt and its check-ins in History. Starting again creates an independent attempt.') }}</p>
      <template #footer><div class="action-group">
        <Button :label="$t('Cancel')" class="p-button-text" :disabled="stopping" @click="showStop = false" />
        <ActionButton :label="$t('Stop action')" :action="stop" :loading="stopping" />
      </div></template>
    </Dialog>
  </article>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import dayjs from 'dayjs';
import confetti from 'canvas-confetti';
import actionService, {actionToday} from '../services/ActionService';
export default {
  props: {attempt: {type: Object, required: true}, date: {type: String, required: true}, compact: Boolean, readOnly: Boolean, refresh: {type: Function, required: true}},
  emits: ['busy', 'edit', 'restart'],
  data() { return {correctionDate: this.date, showStop: false, stopping: false, saving: false, completion: null, finishCelebration: null, celebrationTimer: null, burst: null}; },
  computed: {
    row() { return this.completion || this.attempt; },
    progressBand() {
      const percent = this.row.percentage;
      if (percent === 0) return 'empty';
      if (percent === 100) return 'emerald';
      return ['red', 'orange', 'amber', 'lime', 'green'][Math.floor(percent / 20)];
    },
    statusLabel() { return {ACTIVE: i18nText('Active'), COMPLETED: i18nText('Completed'), STOPPED: i18nText('Stopped'), SCHEDULED: i18nText('Scheduled')}[this.row.status]; },
    canCheck() { return !this.readOnly && this.date >= this.row.startDate && (!this.row.stoppedDate || this.date <= this.row.stoppedDate) && (!this.row.completedDate || this.date <= this.row.completedDate || this.row.checked); },
    correctionMax() { return this.row.stoppedDate || actionToday(); },
    correctionChecked() { return this.row.checkinDates.includes(this.correctionDate); },
    correctionAllowed() { return this.correctionDate >= this.row.startDate && this.correctionDate <= this.correctionMax
      && (this.correctionChecked || !this.row.completedDate || this.correctionDate <= this.row.completedDate); },
    recentDays() {
      return Array.from({length: 7}, (_, index) => {
        const day = dayjs(this.date).subtract(6 - index, 'day');
        return {date: day.format('YYYY-MM-DD'), label: day.format('ddd'), checked: this.row.checkinDates.includes(day.format('YYYY-MM-DD'))};
      });
    }
  },
  beforeUnmount() {
    this.burst?.reset();
    window.clearTimeout(this.celebrationTimer);
    this.finishCelebration?.();
  },
  methods: {
    async check(date, checked) {
      const hadFocus = this.$el.contains(document.activeElement);
      this.saving = true;
      this.$emit('busy', true);
      try {
        const saved = await actionService.check(this.attempt.id, date, checked);
        if (!this.$refs.heading) return;
        // A backdated check can complete the attempt after the selected day. That day still belongs in Active.
        if (checked && this.attempt.status === 'ACTIVE' && saved.newlyCompleted && saved.completedDate <= this.date) {
          this.completion = {...saved, checked: saved.checkinDates.includes(this.date)};
          await this.$nextTick();
          if (!this.$refs.confettiCanvas) return;
          if (hadFocus && document.activeElement === document.body) this.$refs.heading.focus();
          await this.celebrate();
          if (!this.$refs.heading) return;
        }
        await this.refresh(Boolean(this.completion), this.$el.contains(document.activeElement));
      } finally { this.saving = false; this.$emit('busy', false); }
    },
    celebrate() {
      const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
      if (!reducedMotion) {
        this.burst = confetti.create(this.$refs.confettiCanvas, {resize: true});
        this.burst({particleCount: 48, spread: 95, startVelocity: 20, ticks: 58, origin: {x: 0.5, y: 0.75}, disableForReducedMotion: true});
      }
      return new Promise(resolve => {
        this.finishCelebration = resolve;
        this.celebrationTimer = window.setTimeout(resolve, reducedMotion ? 800 : 1350);
      });
    },
    async stop() {
      this.stopping = true;
      this.$emit('busy', true);
      try {
        await actionService.stop(this.attempt.id);
        this.showStop = false;
        if (this.$refs.heading) await this.refresh(false);
      } finally { this.stopping = false; this.$emit('busy', false); }
    }
  }
};
</script>

<style scoped>
.action-card { position: relative; min-width: 0; padding: 1rem; margin-bottom: 1rem; border: 1px solid #dedede; border-radius: 4px; background: white; overflow-wrap: anywhere; }
.action-card-heading, .action-card-footer { display: flex; align-items: center; justify-content: space-between; gap: .75rem; }
.action-card-heading > div { min-width: 0; }
.action-card h3 { margin: 0; font-size: 1rem; line-height: 1.4; }
.action-source { margin: .35rem 0; color: #63717b; font-size: .85rem; }
.action-progress { margin: .65rem 0 .3rem; color: #63717b; font-size: .9rem; }
.action-progress strong { color: #21313c; }
.action-streak-bar { position: relative; display: grid; place-items: center; width: 100%; height: 30px; border-radius: 15px; background: #e8edef; color: #142b32; }
.action-streak-fill { position: absolute; inset: 0 auto 0 0; border-radius: inherit; background: var(--streak-color); }
.action-streak-label { position: relative; font-size: 1rem; font-variant-numeric: tabular-nums; }
.action-streak-bar--empty { --streak-color: transparent; }
.action-streak-bar--red { --streak-color: #cf4146; }
.action-streak-bar--orange { --streak-color: #ed792f; }
.action-streak-bar--amber { --streak-color: #efb332; }
.action-streak-bar--lime { --streak-color: #accc43; }
.action-streak-bar--green { --streak-color: #57a968; }
.action-streak-bar--emerald { --streak-color: #087451; color: white; }
.action-confetti { position: absolute; inset: 0; width: 100%; height: 100%; pointer-events: none; z-index: 1; }
@media (prefers-reduced-motion: no-preference) {
  .action-card--completed { animation: action-card-fade .35s ease-in 1s forwards; }
  @keyframes action-card-fade { to { opacity: 0; } }
}
.action-days { display: grid; grid-template-columns: repeat(7, minmax(0, 1fr)); gap: .25rem; margin: .75rem 0; }
.action-days > div { display: grid; gap: .3rem; text-align: center; color: #63717b; font-size: .75rem; }
.action-days strong { border: 1px solid #ddd; padding: .4rem .1rem; }
.action-day--checked strong { background: #eef7ef; color: #35724b; border-color: #a8cbb2; }
.action-card-footer { margin-top: .65rem; font-size: .85rem; color: #63717b; }
.action-history { margin-top: .75rem; }
.action-history summary { color: #245b83; cursor: pointer; }
.action-history ul { display: flex; flex-wrap: wrap; gap: .4rem 1rem; padding-left: 1rem; }
.correction-row { display: flex; align-items: center; gap: .5rem; margin-top: .4rem; }
.correction-row input { min-width: 0; max-width: 100%; }
.action-card--compact { border: 0; border-bottom: 1px solid #dedede; border-radius: 0; padding: .75rem 0; margin: 0; }
</style>
