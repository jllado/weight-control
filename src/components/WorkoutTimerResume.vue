<template>
  <div v-if="timerState.draft" class="workout-resume">
    <Button id="resume-workout" :label="$t('Resume workout')" icon="pi pi-clock" class="p-button-outlined" @click="open" />
    <CompactAction icon="pi pi-trash" :aria-label="$t('Discard workout')" destructive @click="requestDiscard" />
    <span>{{ timerState.draft.runningPhase ? $t('Running') : $t('Stopped') }} · {{ elapsed }}</span>
    <span v-if="discardError" role="alert" class="error">{{ discardError }}</span>
  </div>
  <WorkoutEditor v-if="show" :show="true" :resume_timer="true" @onClose="show = false" @onSave="saved" />
  <Dialog :header="$t('Discard timed workout?')" :visible="!!discardRequest" @update:visible="discardRequest = null" :modal="true" appendTo="body" :style="{width: 'min(420px, 96vw)'}">
    <p>{{ $t('This removes the local draft and its timers. Previously saved workout data is preserved.') }}</p>
    <template #footer><div class="action-group"><Button :label="$t('Discard')" class="p-button-danger" @click="discard" /><Button :label="$t('Keep draft')" class="p-button-secondary" @click="discardRequest = null" /></div></template>
  </Dialog>
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import WorkoutEditor from './WorkoutEditor.vue';
import {userState} from '@/state';
import {timerState, selectTimerAccount, workoutPhases, phaseMilliseconds, formatElapsed, prepareTimerDiscard} from '@/services/WorkoutTimerService';
export default {
  name: 'WorkoutTimerResume',
  components: {WorkoutEditor},
  data() { return {state: userState(), timerState, show: false, discardRequest: null, discardError: '', now: Date.now(), tick: null}; },
  computed: {elapsed() { return formatElapsed(workoutPhases.reduce((sum, {key}) => sum + phaseMilliseconds(this.timerState.draft, key, this.now), 0)); }},
  watch: {
    'state.user.mail': {immediate: true, handler(email) { this.show = false; this.discardRequest = null; this.discardError = ''; selectTimerAccount(email); }},
    'timerState.resumeRequest'() { this.open(); }
  },
  mounted() { this.tick = setInterval(() => { this.now = Date.now(); }, 1000); },
  beforeUnmount() { clearInterval(this.tick); selectTimerAccount(null); },
  methods: {
    saved(workout, created) { window.dispatchEvent(new CustomEvent('timed-workout-saved', {detail: {created}})); },
    requestDiscard() {
      this.discardError = '';
      this.discardRequest = prepareTimerDiscard();
    },
    async discard() {
      const request = this.discardRequest;
      const outcome = await request();
      if (this.discardRequest !== request) return;
      this.discardRequest = null;
      if (outcome === 'busy') this.discardError = i18nText('This workout is open in another tab. Close it there before discarding it.');
      else if (outcome === 'changed') this.discardError = i18nText('This draft has changed. Review it before discarding it.');
      else this.show = false;
    },
    open() {
      this.discardError = '';
      if (this.timerState.editor) {
        document.querySelector('#workout-form')?.scrollIntoView({block: 'start'});
        return;
      }
      this.show = true;
    }
  }
};
</script>
<style scoped>
.workout-resume { display: flex; flex-wrap: wrap; align-items: center; gap: .75rem; margin: 0 1rem 1rem; }
</style>
