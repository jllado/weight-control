<template>
  <slot />
  <WorkoutEditor v-if="manualTransfer" :show="true" :guided_transfer="manualTransfer" @onTransfer="finishManualTransfer" @onTransferFailed="manualTransferFailed" @onClose="closeManualEditor" @onSave="manualWorkoutSaved" />
  <section v-if="minimized && guidedWorkoutState.draft" class="guided-workout-minimized" :aria-label="$t('Minimized guided workout')">
    <div>
      <strong>{{ guidedWorkoutState.draft.workout.plannedSessionName || $t('Workout') }} · {{ timerStatus }}</strong>
      <span>{{ progressLabel }}<template v-if="guidedTimer">{{ ' ' + $t('· Total') }} {{ totalElapsed }}</template></span>
    </div>
    <Button :label="$t('Reopen workout')" icon="pi pi-window-maximize" class="p-button-outlined" @click="open()" />
  </section>
  <Dialog :header="$t('Discard guided workout?')" :visible="!!discardPrompt" @update:visible="discardPrompt = null" appendTo="body" :modal="true" :style="{width: 'min(420px, 96vw)'}">
    <p>{{ $t('This removes the local draft. No workout has been saved.') }}</p>
    <template #footer><div class="action-group"><Button :label="$t('Discard')" class="p-button-danger" @click="discard" /><Button :label="$t('Keep draft')" class="p-button-secondary" @click="discardPrompt = null" /></div></template>
  </Dialog>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import {defaultsToNoRest} from '@/model/WorkoutExercise';
import {formatForecastDuration, formatMadridWorkoutEnd, madridWallDate} from '@/model/WorkoutTiming';
import WorkoutEditor from './WorkoutEditor.vue';
import {userState} from '@/state';
import {openSavedWorkout} from '../services/WorkoutSaveNavigation';
import workoutService from '@/services/WorkoutService';
import {guidedWorkoutState, guidedPhaseKey, guidedWorkoutSteps, unfinishedGuidedSteps, guidedWorkoutProgressLabel, guidedWorkoutExerciseProgress, selectGuidedWorkoutAccount, openGuidedWorkoutEditor, closeGuidedWorkoutEditor, createGuidedWorkoutDraft, restoreLegacyGuidedEstimates, guidedSetEstimateSeconds, guidedWorkoutFinished, remainingGuidedWorkoutSeconds, guidedStepTransition, waitsForRestChoice, needsPreparationAfterRest, beginGuidedPreparation, finishGuidedPreparation, preparationMilliseconds, setPreparationPaused, guidedDefaultRestSeconds, ensureGuidedDraftIdentity, applyGuidedWorkoutEdit, prepareManualWorkoutTransfer, exerciseDurationMilliseconds, saveGuidedWorkoutDraft, discardGuidedWorkoutDraft, discardSavedGuidedWorkoutDraft} from '@/services/GuidedWorkoutService';
import {workoutPhases, phaseMilliseconds, formatElapsed as formatElapsedValue, pausePhaseTimer, switchPhaseTimer, roundedPhaseMinutes} from '@/services/WorkoutTimerService';
import {createScreenWakeLockController} from '@/services/ScreenWakeLockService';
import {loadWorkoutRecordContext, metricRecords, loadMetricRecords, segmentMetricRecords, formatRecordValue} from '@/services/WorkoutRecordContext';

function formatActionClock(milliseconds) {
  const [hours, minutes, seconds] = formatElapsedValue(milliseconds).split(':');
  return hours === '00' ? `${Number(minutes)}:${seconds}` : `${Number(hours)}:${minutes}:${seconds}`;
}

function countdownDisplayMilliseconds(remaining) {
  return remaining < 0 ? -remaining : Math.ceil(remaining / 1000) * 1000;
}

function countdownClock(action, remaining) {
  const time = formatActionClock(countdownDisplayMilliseconds(remaining));
  return remaining < 0 ? {label: i18nText('{0} overtime', action), value: `+${time}`} : {label: i18nText('{0} remaining', action), value: time};
}

export default {
  name: 'GuidedWorkout',
  components: {WorkoutEditor},
  provide() { return {guidedWorkout: this}; },
  data() { return {state: userState(), guidedWorkoutState, editor: Symbol('guided-workout'), visible: false, minimized: false, opening: false, openGeneration: 0, editDialog: false, workoutBeingEdited: null, restDialog: false, restNowSetup: null, editSegment: null, editLine: null, editError: '', saving: false, manualTransfer: null, handingOff: false, transferError: '', saveError: '', lockError: '', discardPrompt: null, keepScreenOn: false, keepScreenOnStorageKey: null, defaultRestDuration: 60, wakeLockStatus: 'off', wakeLockController: null, exerciseRecords: {}, phases: workoutPhases, now: Date.now(), tick: null, preparationTimeout: null, cardioFields: [{key: 'speedKph', get label() { return i18nText('Speed (km/h)'); }, metric: 'CARDIO_SPEED'}, {key: 'cadenceRpm', get label() { return i18nText('Cadence (rpm)'); }, metric: 'CARDIO_CADENCE'}, {key: 'distanceKm', get label() { return i18nText('Distance (km)'); }, metric: 'CARDIO_DISTANCE'}, {key: 'inclinePercent', get label() { return i18nText('Incline (%)'); }, metric: 'CARDIO_INCLINE'}, {key: 'resistanceLevel', get label() { return i18nText('Resistance'); }, metric: 'CARDIO_RESISTANCE'}]}; },
  computed: {
    steps() {
      return this.guidedWorkoutState.draft ? guidedWorkoutSteps(this.guidedWorkoutState.draft.workout) : [];
    },
    reviewing() { return this.guidedWorkoutState.draft ? (this.guidedWorkoutState.draft.reviewing ?? this.steps.length === 0) : false; },
    currentStep() { return this.steps[this.guidedWorkoutState.draft?.currentStep ?? 0] || null; },
    unfinishedSteps() { return this.guidedWorkoutState.draft ? unfinishedGuidedSteps(this.guidedWorkoutState.draft, this.steps) : []; },
    unfinishedLineSteps() { return this.unfinishedSteps.filter(step => step.lineIndex === this.currentStep?.lineIndex); },
    nextStep() { return this.currentStep ? this.unfinishedSteps.find(step => step !== this.currentStep) || null : null; },
    backStepIndex() {
      const draft = this.guidedWorkoutState.draft;
      if (!draft.preparedRest?.betweenRounds) return draft.currentStep - 1;
      const lastCompleted = draft.completedSegmentKeys.at(-1);
      return this.steps.findIndex(step => draft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey === lastCompleted);
    },
    currentLine() { return this.currentStep ? this.guidedWorkoutState.draft.workout.lines[this.currentStep.lineIndex] : null; },
    nextLine() { return this.nextStep ? this.guidedWorkoutState.draft.workout.lines[this.nextStep.lineIndex] : null; },
    currentSegment() { return this.currentStep ? this.currentLine.segments[this.currentStep.segmentIndex] : null; },
    plannedSegment() { return this.currentStep ? this.guidedWorkoutState.draft.plannedTargetsBySegmentKey?.[this.currentSegment.guidedSegmentKey] || null : null; },
    nextPlannedSegment() { return this.nextStep ? this.guidedWorkoutState.draft.plannedTargetsBySegmentKey?.[this.nextLine.segments[this.nextStep.segmentIndex].guidedSegmentKey] || null : null; },
    currentSetEstimate() { return formatElapsedValue(this.currentSetTargetMilliseconds); },
    nextSetEstimate() { return formatElapsedValue(guidedSetEstimateSeconds(this.guidedWorkoutState.draft, this.nextStep.lineIndex, this.nextStep.segmentIndex) * 1000); },
    currentExerciseEstimate() {
      const draft = this.guidedWorkoutState.draft;
      const seconds = this.currentLine.segments.reduce((sum, segment, index) =>
        sum + (segment.skipped ? 0 : guidedSetEstimateSeconds(draft, this.currentStep.lineIndex, index)), 0);
      return formatElapsedValue(seconds * 1000);
    },
    preparationActive() { return !!this.guidedWorkoutState.draft?.preparation; },
    preparationSecondsRemaining() { return this.preparationActive ? Math.ceil(preparationMilliseconds(this.guidedWorkoutState.draft.preparation, this.now) / 1000) : 0; },
    preparationDeadline() { return this.guidedWorkoutState.editor === this.editor ? this.guidedWorkoutState.draft?.preparation?.endsAt : null; },
    restActive() { return !!this.guidedWorkoutState.draft?.restTimer; },
    restPrepared() { return !!this.guidedWorkoutState.draft?.preparedRest; },
    roundRestOffered() { return !!this.guidedWorkoutState.draft?.preparedRest?.betweenRounds && !this.restActive; },
    restTimer() { return this.guidedWorkoutState.draft?.restTimer; },
    restRemainingMilliseconds() { return this.restTimer.paused ? this.restTimer.pausedRemainingMilliseconds : this.restTimer.endsAt - this.now; },
    restTimerLabel() {
      const remaining = this.restRemainingMilliseconds;
      const time = formatElapsedValue(countdownDisplayMilliseconds(remaining));
      const label = remaining < 0 ? `+${time} overtime` : `${time} remaining`;
      return this.restTimer.paused ? i18nText('Paused · {0}', label) : label;
    },
    progressLabel() { return guidedWorkoutProgressLabel(this.guidedWorkoutState.draft); },
    exerciseProgress() { return guidedWorkoutExerciseProgress(this.guidedWorkoutState.draft); },
    guidedTimer() { return this.guidedWorkoutState.draft?.timer; },
    workoutComplete() {
      const workout = this.guidedWorkoutState.draft.workout;
      return Boolean(workout.endTime || (this.steps.length && !workout.saunaSession));
    },
    timerStatus() {
      if (this.preparationActive) return this.guidedWorkoutState.draft.preparation.endsAt == null ? i18nText('Preparation paused') : i18nText('Get ready');
      if (this.restActive) return this.restTimer.paused ? i18nText('Rest paused') : i18nText('Resting');
      if (this.roundRestOffered) return i18nText('Optional rest');
      if (this.restPrepared) return i18nText('Rest pending');
      if (this.currentStep) return !this.guidedTimer ? i18nText('Untimed') : this.guidedTimer.runningPhase ? i18nText('Running') : i18nText('Paused');
      return this.workoutComplete ? i18nText('Complete') : i18nText('Ready to complete');
    },
    phaseLabel() { return this.phases.find(phase => phase.key === guidedPhaseKey(this.currentLine)).label; },
    phaseElapsed() { return formatElapsedValue(phaseMilliseconds(this.guidedTimer, guidedPhaseKey(this.currentLine), this.now)); },
    forecastFinished() { return guidedWorkoutFinished(this.guidedWorkoutState.draft, this.unfinishedSteps); },
    remainingSeconds() {
      if (this.forecastFinished) return 0;
      if (!this.guidedTimer) return null;
      const draft = this.guidedWorkoutState.draft;
      const saunaPending = !this.currentStep && draft.workout.saunaSession;
      const active = !this.reviewing && (this.currentStep || this.restPrepared || this.restActive);
      return active || saunaPending ? remainingGuidedWorkoutSeconds(draft, this.now) : null;
    },
    finishAround() {
      if (this.forecastFinished) {
        const workout = this.guidedWorkoutState.draft.workout;
        return formatMadridWorkoutEnd(workout.endTime, workout.workoutDate);
      }
      return this.remainingSeconds == null ? null : formatMadridWorkoutEnd(this.now + this.remainingSeconds * 1000, madridWallDate(this.now));
    },
    originalEstimateLabel() {
      const seconds = this.guidedWorkoutState.draft.originalEstimateSeconds;
      return seconds == null ? null : formatForecastDuration(seconds);
    },
    totalElapsed() { return formatElapsedValue(this.phases.reduce((sum, {key}) => sum + phaseMilliseconds(this.guidedTimer, key, this.now), 0)); },
    savedPhaseMinutes() { return this.guidedTimer ? roundedPhaseMinutes(this.guidedTimer) : null; },
    savedDurationMinutes() { return this.savedPhaseMinutes ? this.phases.reduce((sum, {key}) => sum + this.savedPhaseMinutes[key], 0) : 0; },
    currentTarget() {
      const parts = [this.describeSegment(this.currentSegment)];
      if (this.currentLine.trackingMode === 'CARDIO') {
        if (this.currentLine.calories != null) parts.push(`${this.currentLine.calories} kcal`);
        if (this.currentLine.averageHeartRate != null) parts.push(`${this.currentLine.averageHeartRate} bpm`);
      }
      return parts.join(' · ');
    },
    currentDurationBased() { return !!this.plannedSegment && this.currentLine.stretchingUnit !== 'BREATHS' && (this.currentLine.trackingMode === 'SECONDS' || this.currentLine.trackingMode === 'CARDIO'); },
    currentRestDuration() { return this.currentLine.restSeconds ?? (defaultsToNoRest(this.currentLine.exerciseType) ? 0 : this.guidedWorkoutState.draft.defaultRestSeconds); },
    restDuration: {
      get() {
        if (this.restNowSetup) return this.restNowSetup.durationSeconds;
        return this.restTimer?.durationSeconds ?? this.guidedWorkoutState.draft?.preparedRest?.durationSeconds ?? (this.currentLine ? this.currentRestDuration : this.defaultRestDuration);
      },
      set(value) {
        if (this.restNowSetup) { this.restNowSetup.durationSeconds = value; return; }
        const prepared = this.guidedWorkoutState.draft.preparedRest;
        if (prepared) {
          const line = this.guidedWorkoutState.draft.workout.lines.find(line => line.guidedLineKey === prepared.lineKey);
          if (line) line.restSeconds = value;
          prepared.durationSeconds = value ?? (defaultsToNoRest(line?.exerciseType) ? 0 : this.guidedWorkoutState.draft.defaultRestSeconds);
        } else this.currentLine.restSeconds = value;
        saveGuidedWorkoutDraft();
      }
    },
    nextDurationBased() { return !!this.nextPlannedSegment && this.nextLine.stretchingUnit !== 'BREATHS' && (this.nextLine.trackingMode === 'SECONDS' || this.nextLine.trackingMode === 'CARDIO'); },
    setElapsedMilliseconds() {
      const timer = this.guidedWorkoutState.draft.exerciseTimer;
      return timer.pendingMilliseconds + (timer.startedAt == null ? 0 : Math.max(0, this.now - timer.startedAt));
    },
    setElapsed() { return formatElapsedValue(this.setElapsedMilliseconds); },
    currentInterval() {
      return this.currentLine && this.currentLine.stretchingUnit !== 'BREATHS' && (this.currentLine.trackingMode === 'SECONDS' || this.currentLine.trackingMode === 'CARDIO');
    },
    actionClock() {
      if (this.preparationActive) return {label: i18nText('Get ready'), value: formatActionClock(this.preparationSecondsRemaining * 1000)};
      if (this.restActive) return countdownClock(i18nText('Rest'), this.restRemainingMilliseconds);
      if (!this.currentStep || !this.guidedTimer) return null;
      if (this.currentInterval) return countdownClock(i18nText('Interval'), this.currentSegment.durationSeconds * 1000 - this.setElapsedMilliseconds);
      return {setElapsed: true, label: i18nText('Set elapsed'), value: formatActionClock(this.setElapsedMilliseconds)};
    },
    actionClockLabel() { return this.actionClock?.label; },
    actionClockValue() { return this.actionClock?.value; },
    currentSetTargetMilliseconds() {
      return (this.currentDurationBased ? this.plannedSegment.durationSeconds : guidedSetEstimateSeconds(this.guidedWorkoutState.draft, this.currentStep.lineIndex, this.currentStep.segmentIndex)) * 1000;
    },
    setTimeStatus() {
      const target = this.currentInterval ? this.currentSegment.durationSeconds * 1000 : this.currentSetTargetMilliseconds;
      if (this.setElapsedMilliseconds > target) return 'danger';
      return this.setElapsedMilliseconds >= target * .8 ? 'warning' : null;
    },
    setTimeStatusLabel() { return `${this.setTimeStatus === 'danger' ? i18nText('Over') : i18nText('Near')} ${this.currentInterval ? i18nText('interval time') : 'estimate'}`; },
    exerciseElapsed() {
      const timer = this.guidedWorkoutState.draft?.exerciseTimer;
      if (!this.currentLine || !timer || timer.lineIndex !== this.currentStep.lineIndex) return '00:00:00';
      const completed = this.currentLine.exerciseElapsedBySegment.reduce((sum, milliseconds, index) => sum + (index === this.currentStep.segmentIndex ? 0 : (milliseconds || 0)), 0);
      const pending = timer.pendingMilliseconds + (timer.startedAt == null ? 0 : Math.max(0, this.now - timer.startedAt));
      return formatElapsedValue(completed + pending);
    },
    reviewLines() { return this.guidedWorkoutState.draft.workout.lines.filter(line => !line.omitFromActual); },
    editorWorkout() {
      const draft = this.guidedWorkoutState.draft;
      if (!draft) return null;
      const phaseMinutes = draft.timer ? Object.fromEntries(this.phases.map(({key}) => [key, Math.ceil(phaseMilliseconds(draft.timer, key, Date.now()) / 60000)])) : null;
      const durationMinutes = phaseMinutes ? Object.values(phaseMinutes).reduce((sum, minutes) => sum + minutes, 0) : this.savedDurationMinutes;
      return {...draft.workout, id: null, workoutDate: draft.workout.workoutDate || new Date(), durationMinutes: durationMinutes + this.saunaDuration,
        warmUpMinutes: phaseMinutes?.warmUpMinutes ?? null, trainingMinutes: phaseMinutes?.trainingMinutes ?? null,
        cardioMinutes: phaseMinutes?.cardioMinutes ?? null, stretchingMinutes: phaseMinutes?.stretchingMinutes ?? null,
        lines: this.reviewLines.map(line => ({...line, exerciseDurationSeconds: Math.floor(line.exerciseDurationMilliseconds / 1000),
          sets: line.trackingMode === 'CARDIO' ? [] : line.segments.map(segment => ({...segment})),
          intervals: line.trackingMode === 'CARDIO' ? line.segments.map(segment => ({...segment})) : []}))};
    },
    saunaDuration() { return this.guidedWorkoutState.draft?.workout.saunaSession ? this.guidedWorkoutState.draft.workout.saunaRoundsMinutes.reduce((sum, minutes) => sum + (minutes || 0), 0) : 0; },
    wakeLockMessage() {
      return ({
        active: i18nText('Screen lock is active for this guided workout.'),
        requesting: i18nText('Requesting screen lock…'),
        paused: i18nText('Screen lock paused while this page is hidden.'),
        released: i18nText('The browser released the screen lock.'),
        unsupported: i18nText('Screen lock is unavailable in this browser.'),
        unavailable: i18nText('Screen lock could not be acquired; the workout can continue.')
      })[this.wakeLockStatus] || '';
    }
  },
  watch: {
    'state.user.mail'(email) { this.selectAccount(email); },
    '$route.fullPath'() { if (this.opening && this.$route.name !== 'GuidedWorkoutPage') this.leavePage(); },
    preparationDeadline() { this.updatePreparationClock(); },
    restDialog(visible) { if (!visible) this.restNowSetup = null; },
    visible() { this.updateWakeLock(); },
    opening() { this.updateWakeLock(); },
    minimized() { this.updateWakeLock(); },
    'guidedWorkoutState.resumeRequest'() { this.open(); },
    'guidedWorkoutState.discardRequest'() { this.discardPrompt = JSON.stringify(guidedWorkoutState.draft); },
    'guidedWorkoutState.startRequest'() { this.open(guidedWorkoutState.startSource); },
    guidedWorkoutState: {deep: true, handler() { if (guidedWorkoutState.editor === this.editor && guidedWorkoutState.draft) saveGuidedWorkoutDraft(); }}
  },
  created() {
    this.wakeLockController = createScreenWakeLockController(status => { this.wakeLockStatus = status; });
    this.selectAccount(this.state.user.mail);
  },
  mounted() { this.tick = setInterval(() => { this.now = Date.now(); }, 1000); },
  beforeUnmount() { this.openGeneration += 1; clearInterval(this.tick); clearTimeout(this.preparationTimeout); this.wakeLockController.dispose(); closeGuidedWorkoutEditor(this.editor); selectGuidedWorkoutAccount(null); },
  methods: {
    selectAccount(email) {
      this.discardPrompt = null;
      this.manualTransfer = null;
      this.handingOff = false;
      this.transferError = '';
      this.openGeneration += 1;
      this.opening = false;
      this.editDialog = false;
      this.restDialog = false;
      this.visible = false;
      this.minimized = false;
      this.wakeLockController.setActive(false);
      this.wakeLockController.setEnabled(false);
      selectGuidedWorkoutAccount(email);
      this.keepScreenOnStorageKey = email ? `guided-workout-screen-lock-v1:${email}` : null;
      this.keepScreenOn = this.keepScreenOnStorageKey ? localStorage.getItem(this.keepScreenOnStorageKey) === 'true' : false;
      this.defaultRestDuration = guidedDefaultRestSeconds(email);
      this.exerciseRecords = {};
      this.wakeLockController.setEnabled(this.keepScreenOn);
    },
    updateKeepScreenOn() {
      if (this.keepScreenOnStorageKey) localStorage.setItem(this.keepScreenOnStorageKey, String(this.keepScreenOn));
      this.wakeLockController.setEnabled(this.keepScreenOn);
    },
    updateWakeLock() { this.wakeLockController.setActive((this.visible || this.minimized || this.opening) && !!guidedWorkoutState.draft && guidedWorkoutState.editor === this.editor); },
    async open(source) {
      const generation = ++this.openGeneration;
      this.opening = true;
      this.lockError = '';
      const acquired = await openGuidedWorkoutEditor(this.editor);
      if (generation !== this.openGeneration) {
        if (!this.opening && !this.visible && !this.minimized) closeGuidedWorkoutEditor(this.editor);
        return;
      }
      if (!acquired) { this.lockError = i18nText('This guided workout is open in another tab. Close it there first.'); this.opening = false; this.visible = true; await this.$router.push('/workouts/guided'); return; }
      if (!guidedWorkoutState.draft && source) createGuidedWorkoutDraft(this.normalizeSource(source), Date.now(), this.defaultRestDuration);
      if (guidedWorkoutState.draft && !guidedWorkoutState.draft.exerciseTimer) {
        const step = guidedWorkoutSteps(guidedWorkoutState.draft.workout)[guidedWorkoutState.draft.currentStep || 0];
        guidedWorkoutState.draft.exerciseTimer = {lineIndex: step?.lineIndex ?? null, segmentIndex: step?.segmentIndex ?? null, pendingMilliseconds: 0, startedAt: guidedWorkoutState.draft.timer?.runningPhase ? Date.now() : null};
        guidedWorkoutState.draft.workout.lines.forEach(line => Object.assign(line, {exerciseDurationMilliseconds: (line.exerciseDurationSeconds || 0) * 1000, exerciseElapsedBySegment: [], omitFromActual: false}));
      }
      if (guidedWorkoutState.draft && !guidedWorkoutState.draft.estimatedSecondsByLine) {
        restoreLegacyGuidedEstimates(guidedWorkoutState.draft);
      }
      if (guidedWorkoutState.draft) {
        ensureGuidedDraftIdentity(guidedWorkoutState.draft);
        this.finishSetEdit();
        finishGuidedPreparation(guidedWorkoutState.draft, Date.now());
        guidedWorkoutState.draft.defaultRestSeconds ??= this.defaultRestDuration;
        if (guidedWorkoutState.draft.preparedRest) guidedWorkoutState.draft.preparedRest.durationSeconds ??= this.defaultRestDuration;
        saveGuidedWorkoutDraft();
      }
      this.minimized = false;
      this.visible = false;
      this.updateWakeLock();
      if (this.$route.name !== 'GuidedWorkoutPage') await this.$router.push('/workouts/guided');
      if (generation !== this.openGeneration) return;
      const records = guidedWorkoutState.draft ? await loadWorkoutRecordContext(guidedWorkoutState.draft.workout.lines) : {};
      if (generation !== this.openGeneration) return;
      this.exerciseRecords = records;
      this.now = Date.now();
      this.visible = true;
      this.opening = false;
    },
    normalizeSource(source) {
      const workout = JSON.parse(JSON.stringify(source));
      if (!workout.plannedTargets) workout.plannedTargets = workout.lines.map(line => ({exerciseName: line.exerciseName, exerciseDescription: line.exerciseDescription, trackingMode: line.trackingMode, exerciseType: line.exerciseType, cardioMetric: line.cardioMetric, stretchingUnit: line.stretchingUnit, supersetGroupId: line.supersetGroupId, segments: line.segments.map(segment => ({...segment}))}));
      workout.lines.forEach(line => line.segments.forEach(segment => {
        segment.guidedMinutes = Math.floor((segment.durationSeconds || 0) / 60);
        segment.guidedSeconds = (segment.durationSeconds || 0) % 60;
      }));
      return workout;
    },
    openEdit() {
      const timer = this.guidedWorkoutState.draft.exerciseTimer;
      this.now = Date.now();
      timer.resumeAfterEdit = timer.startedAt != null;
      this.pauseExerciseTimer(this.now);
      saveGuidedWorkoutDraft();
      this.editSegment = {...this.currentSegment};
      this.editLine = {calories: this.currentLine.calories, averageHeartRate: this.currentLine.averageHeartRate};
      this.editError = '';
      this.editDialog = true;
    },
    continueManually(form) {
      if (this.saving || this.manualTransfer || guidedWorkoutState.editor !== this.editor) return;
      this.transferError = '';
      this.handingOff = true;
      const draft = guidedWorkoutState.draft;
      this.manualTransfer = {...prepareManualWorkoutTransfer(draft, form),
        isCurrent: () => this.handingOff && guidedWorkoutState.editor === this.editor && guidedWorkoutState.draft === draft};
    },
    finishManualTransfer() {
      this.handingOff = false;
      guidedWorkoutState.draft = null;
      this.close();
    },
    manualTransferFailed(message) { this.transferError = message; },
    async closeManualEditor() {
      const failed = this.handingOff;
      this.handingOff = false;
      this.manualTransfer = null;
      await this.$nextTick();
      document.getElementById(failed ? 'guided-continue-manually' : 'resume-workout')?.focus();
    },
    manualWorkoutSaved(workout, created) { window.dispatchEvent(new CustomEvent('timed-workout-saved', {detail: {created}})); },
    openWorkoutEdit() { this.transferError = ''; this.workoutBeingEdited = this.editorWorkout; },
    applyWorkoutEdit(form) {
      this.workoutBeingEdited = null;
      applyGuidedWorkoutEdit(this.guidedWorkoutState.draft, form, Date.now());
      this.now = Date.now();
      this.exerciseRecords = {};
      loadWorkoutRecordContext(this.guidedWorkoutState.draft.workout.lines).then(records => { this.exerciseRecords = records; });
    },
    restNow() {
      this.restNowSetup = {durationSeconds: this.currentRestDuration};
      this.restDialog = true;
    },
    openRest() {
      const draft = this.guidedWorkoutState.draft;
      if (this.restActive) { this.restDialog = true; return; }
      if (this.roundRestOffered) return;
      if (draft.preparedRest) {
        const now = Date.now();
        if (this.currentStep) this.pauseExerciseTimer(now);
        this.now = now;
        saveGuidedWorkoutDraft();
        this.restDialog = true;
        return;
      }
      this.completeSet();
    },
    segmentError(segment) {
      if (this.currentLine.trackingMode === 'REPS' && (!Number.isInteger(segment.repetitions) || segment.repetitions <= 0)) return i18nText('Enter the completed repetitions as a positive whole number.');
      if (this.currentLine.stretchingUnit === 'BREATHS' && (!Number.isInteger(segment.breaths) || segment.breaths <= 0)) return i18nText('Enter the completed breaths as a positive whole number.');
      if (this.currentInterval && (!Number.isInteger(segment.guidedMinutes) || segment.guidedMinutes < 0 || !Number.isInteger(segment.guidedSeconds) || segment.guidedSeconds < 0 || segment.guidedSeconds > 59 || segment.guidedMinutes * 60 + segment.guidedSeconds <= 0)) return i18nText('Enter the completed duration using whole minutes and seconds.');
      return '';
    },
    finishSetEdit(restart = false) {
      const draft = this.guidedWorkoutState.draft;
      const timer = draft.exerciseTimer;
      if (timer.resumeAfterEdit === undefined) return;
      this.now = Date.now();
      if (restart) {
        beginGuidedPreparation(draft, this.now, {resumeAfterEdit: timer.resumeAfterEdit});
      } else if (timer.resumeAfterEdit) {
        timer.startedAt = this.now;
      }
      delete timer.resumeAfterEdit;
      this.editDialog = false;
      saveGuidedWorkoutDraft();
    },
    applyEdit(restart = false) {
      this.editError = this.segmentError(this.editSegment);
      if (this.editError) return false;
      if (this.currentInterval) this.editSegment.durationSeconds = this.editSegment.guidedMinutes * 60 + this.editSegment.guidedSeconds;
      Object.assign(this.currentSegment, this.editSegment);
      if (this.currentLine.trackingMode === 'CARDIO') Object.assign(this.currentLine, this.editLine);
      this.saveError = '';
      this.finishSetEdit(restart);
      return true;
    },
    describeSegment(segment) {
      if (segment.skipped) return i18nText('Skipped · no time recorded');
      const parts = [];
      if (segment.repetitions != null) parts.push(`${segment.repetitions} reps`);
      if (segment.breaths != null) parts.push(`${segment.breaths} breaths`);
      if (segment.durationSeconds != null) parts.push(`${Math.floor(segment.durationSeconds / 60)} min ${segment.durationSeconds % 60} sec`);
      if (segment.weight != null) parts.push(`${segment.weight} kg`);
      if (segment.distanceKm != null) parts.push(`${segment.distanceKm} km`);
      if (segment.speedKph != null) parts.push(`${segment.speedKph} km/h`);
      if (segment.cadenceRpm != null) parts.push(`${segment.cadenceRpm} RPM`);
      if (segment.inclinePercent != null) parts.push(`${segment.inclinePercent}% incline`);
      if (segment.resistanceLevel != null) parts.push(`Resistance ${segment.resistanceLevel}`);
      return parts.join(' · ') || i18nText('Not set');
    },
    metricRecords(line, metric) { return metricRecords(this.exerciseRecords, line, metric); },
    loadMetricRecords(line) { return loadMetricRecords(this.exerciseRecords, line); },
    segmentMetricRecords(line, segment, metric) { return segmentMetricRecords(this.exerciseRecords, line, segment, metric); },
    formatRecordValue,
    formatElapsed(milliseconds) { return formatElapsedValue(milliseconds); },
    updatePreparationClock() {
      clearTimeout(this.preparationTimeout);
      const deadline = this.preparationDeadline;
      if (deadline == null) return;
      this.now = Date.now();
      const remaining = deadline - this.now;
      if (remaining <= 0) finishGuidedPreparation(this.guidedWorkoutState.draft, this.now);
      else this.preparationTimeout = setTimeout(this.updatePreparationClock, remaining % 1000 || 1000);
    },
    startExerciseNow() {
      if (guidedWorkoutState.editor !== this.editor || !this.preparationActive) return;
      this.now = Date.now();
      finishGuidedPreparation(guidedWorkoutState.draft, this.now, true);
      saveGuidedWorkoutDraft();
    },
    toggleTimer() {
      const now = Date.now();
      const draft = this.guidedWorkoutState.draft;
      finishGuidedPreparation(draft, now);
      const preparation = draft.preparation;
      if (this.guidedTimer.runningPhase) {
        this.pauseExerciseTimer(now);
        pausePhaseTimer(this.guidedTimer, now);
        if (preparation) setPreparationPaused(preparation, true, now);
        if (this.restActive && !this.restTimer.paused) this.pauseRestTimer(now);
      } else {
        switchPhaseTimer(this.guidedTimer, guidedPhaseKey(this.currentLine), now);
        if (preparation) setPreparationPaused(preparation, false, now);
        else if (this.restActive) this.resumeRestTimer(now);
        else if (!waitsForRestChoice(draft, this.currentLine)) draft.exerciseTimer.startedAt = now;
      }
      this.now = now;
      saveGuidedWorkoutDraft();
    },
    closeRest() {
      this.restDialog = false;
      if (this.restNowSetup || this.restActive) return;
      if (this.currentStep && this.guidedTimer?.runningPhase && !waitsForRestChoice(this.guidedWorkoutState.draft, this.currentLine)) {
        this.now = Date.now();
        this.guidedWorkoutState.draft.exerciseTimer.startedAt = this.now;
        saveGuidedWorkoutDraft();
      }
    },
    addRestTime() {
      if (this.restActive) {
        this.restTimer.durationSeconds += 30;
        if (this.restTimer.paused) this.restTimer.pausedRemainingMilliseconds += 30000;
        else this.restTimer.endsAt += 30000;
        saveGuidedWorkoutDraft();
      } else this.restDuration += 30;
    },
    startRest() {
      const now = Date.now();
      const durationSeconds = this.restDuration;
      const {lineKey, phase} = this.restNowSetup ? {lineKey: this.currentLine.guidedLineKey, phase: guidedPhaseKey(this.currentLine)} : this.guidedWorkoutState.draft.preparedRest;
      if (this.restNowSetup) {
        this.currentLine.restSeconds = durationSeconds;
        this.restNowSetup = null;
      }
      if (!this.currentStep && this.guidedTimer && this.guidedWorkoutState.draft.preparedRest.phaseWasRunning) {
        switchPhaseTimer(this.guidedTimer, this.guidedWorkoutState.draft.preparedRest.phase, now);
      }
      const paused = !!this.guidedTimer && !this.guidedTimer.runningPhase;
      this.pauseExerciseTimer(now);
      this.guidedWorkoutState.draft.restTimer = {lineKey, phase, durationSeconds, endsAt: now + durationSeconds * 1000, paused, pausedRemainingMilliseconds: paused ? durationSeconds * 1000 : null};
      this.now = now;
      saveGuidedWorkoutDraft();
    },
    pauseRestTimer(now) {
      this.restTimer.pausedRemainingMilliseconds = this.restTimer.endsAt - now;
      this.restTimer.paused = true;
    },
    resumeRestTimer(now) {
      this.restTimer.endsAt = now + this.restTimer.pausedRemainingMilliseconds;
      this.restTimer.pausedRemainingMilliseconds = null;
      this.restTimer.paused = false;
    },
    toggleRestPause() {
      const now = Date.now();
      if (this.restTimer.paused) {
        if (!this.currentStep && this.guidedTimer) {
          const phase = this.restTimer.phase || this.guidedWorkoutState.draft.preparedRest?.phase;
          if (phase) switchPhaseTimer(this.guidedTimer, phase, now);
        }
        this.resumeRestTimer(now);
      } else {
        if (!this.currentStep && this.guidedTimer) pausePhaseTimer(this.guidedTimer, now);
        this.pauseRestTimer(now);
      }
      this.now = now;
      saveGuidedWorkoutDraft();
    },
    continueRest() {
      const now = Date.now();
      const draft = this.guidedWorkoutState.draft;
      const rested = !!draft.restTimer;
      const prepare = needsPreparationAfterRest(draft, this.currentLine);
      draft.restTimer = null;
      draft.preparedRest = null;
      this.restDialog = false;
      if (!this.currentStep) {
        if (this.guidedTimer?.runningPhase) pausePhaseTimer(this.guidedTimer, now);
        if (!draft.workout.saunaSession && (rested || !draft.workout.endTime)) draft.workout.endTime = new Date(now).toISOString();
      }
      else if (prepare) beginGuidedPreparation(draft, now);
      else if (this.guidedTimer?.runningPhase) draft.exerciseTimer.startedAt = now;
      this.now = now;
      saveGuidedWorkoutDraft();
    },
    startReview() {
      this.guidedWorkoutState.draft.preparation = null;
      this.discardPendingExerciseTime();
      this.guidedWorkoutState.draft.reviewing = true;
      saveGuidedWorkoutDraft();
    },
    completeSet() {
      const line = this.currentLine;
      const segment = this.currentSegment;
      const durationRequired = line.trackingMode === 'CARDIO' || (line.trackingMode === 'SECONDS' && line.stretchingUnit !== 'BREATHS');
      if (line.trackingMode === 'REPS' && !(segment.repetitions > 0)) { this.saveError = i18nText('Enter the completed repetitions.'); return false; }
      if (line.stretchingUnit === 'BREATHS' && !(segment.breaths > 0)) { this.saveError = i18nText('Enter the completed breaths.'); return false; }
      if (durationRequired && (segment.guidedMinutes * 60 + segment.guidedSeconds <= 0)) { this.saveError = i18nText('Enter the completed duration.'); return false; }
      if (durationRequired) segment.durationSeconds = segment.guidedMinutes * 60 + segment.guidedSeconds;
      this.saveError = '';
      const draft = this.guidedWorkoutState.draft;
      const now = Date.now();
      const exerciseTimer = draft.exerciseTimer;
      const elapsed = exerciseTimer.pendingMilliseconds + (exerciseTimer.startedAt == null ? 0 : Math.max(0, now - exerciseTimer.startedAt));
      this.currentLine.exerciseElapsedBySegment[this.currentStep.segmentIndex] = elapsed;
      this.currentLine.exerciseDurationMilliseconds = exerciseDurationMilliseconds(this.currentLine);
      draft.completedSegmentKeys ||= [];
      if (!draft.completedSegmentKeys.includes(segment.guidedSegmentKey)) draft.completedSegmentKeys.push(segment.guidedSegmentKey);
      this.advanceToUnfinishedSet(now, this.currentStep, true);
      if (!this.currentStep) this.wakeLockController.setActive(false);
      return true;
    },
    advanceToUnfinishedSet(now, previousStep, setCompleted = false) {
      const draft = this.guidedWorkoutState.draft;
      const nextStep = this.unfinishedSteps[0];
      const transition = guidedStepTransition(draft.workout, previousStep, nextStep, draft.defaultRestSeconds);
      draft.currentStep = nextStep ? this.steps.indexOf(nextStep) : this.steps.length;
      if (draft.timer?.runningPhase) {
        if (nextStep) switchPhaseTimer(draft.timer, guidedPhaseKey(draft.workout.lines[nextStep.lineIndex]), now);
        else pausePhaseTimer(draft.timer, now);
      }
      draft.preparation = null;
      this.startExerciseTimer(nextStep, now);
      if (setCompleted && transition.restSeconds > 0) {
        const owner = draft.workout.lines[previousStep.lineIndex];
        draft.preparedRest = {lineKey: owner.guidedLineKey, phase: guidedPhaseKey(owner),
          phaseWasRunning: !!draft.timer?.runningPhase, durationSeconds: transition.restSeconds};
        if (transition.betweenRounds) draft.preparedRest.betweenRounds = true;
        draft.exerciseTimer.startedAt = null;
        this.restDialog = !transition.betweenRounds;
      } else if (transition.preparationSeconds) beginGuidedPreparation(draft, now);
      if (!nextStep && !draft.workout.saunaSession) draft.workout.endTime = new Date(now).toISOString();
      this.now = now;
      saveGuidedWorkoutDraft();
    },
    backToLastSet() {
      this.guidedWorkoutState.draft.reviewing = false;
      this.guidedWorkoutState.draft.currentStep = Math.max(0, this.guidedWorkoutState.draft.currentStep - 1);
      const previousStep = this.steps[this.guidedWorkoutState.draft.currentStep];
      const previousSegment = this.guidedWorkoutState.draft.workout.lines[previousStep.lineIndex].segments[previousStep.segmentIndex];
      this.guidedWorkoutState.draft.completedSegmentKeys = this.guidedWorkoutState.draft.completedSegmentKeys.filter(key => key !== previousSegment.guidedSegmentKey);
      this.guidedWorkoutState.draft.workout.endTime = null;
      if (this.guidedTimer) { this.now = Date.now(); switchPhaseTimer(this.guidedTimer, guidedPhaseKey(this.currentLine), this.now); this.startExerciseTimer(this.currentStep, this.now); }
      this.wakeLockController.setActive(this.visible && guidedWorkoutState.editor === this.editor);
    },
    backOneStep() {
      const draft = this.guidedWorkoutState.draft;
      const index = this.backStepIndex;
      const now = Date.now();
      draft.preparation = null;
      draft.restTimer = null;
      draft.preparedRest = null;
      this.discardPendingExerciseTime();
      draft.currentStep = index;
      const previousStep = this.steps[draft.currentStep];
      const previousSegment = draft.workout.lines[previousStep.lineIndex].segments[previousStep.segmentIndex];
      draft.completedSegmentKeys = draft.completedSegmentKeys.filter(key => key !== previousSegment.guidedSegmentKey);
      draft.workout.endTime = null;
      if (draft.timer?.runningPhase) switchPhaseTimer(draft.timer, guidedPhaseKey(this.currentLine), now);
      this.startExerciseTimer(this.currentStep, now);
      saveGuidedWorkoutDraft();
    },
    pauseExerciseTimer(now) {
      const timer = this.guidedWorkoutState.draft.exerciseTimer;
      if (timer.startedAt != null) timer.pendingMilliseconds += Math.max(0, now - timer.startedAt);
      timer.startedAt = null;
    },
    discardPendingExerciseTime() {
      const timer = this.guidedWorkoutState.draft.exerciseTimer;
      timer.pendingMilliseconds = 0;
      timer.startedAt = null;
    },
    startExerciseTimer(step, now) {
      const timer = this.guidedWorkoutState.draft.exerciseTimer;
      timer.lineIndex = step?.lineIndex ?? null;
      timer.segmentIndex = step?.segmentIndex ?? null;
      timer.pendingMilliseconds = step ? this.guidedWorkoutState.draft.workout.lines[step.lineIndex].exerciseElapsedBySegment[step.segmentIndex] || 0 : 0;
      timer.startedAt = step && this.guidedTimer?.runningPhase ? now : null;
    },
    movePastExercise(markSkipped) {
      const draft = this.guidedWorkoutState.draft;
      const previousStep = this.currentStep;
      const lineIndex = previousStep.lineIndex;
      const line = this.currentLine;
      const affected = new Set(this.unfinishedLineSteps.map(step => line.segments[step.segmentIndex].guidedSegmentKey));
      const now = Date.now();
      draft.restTimer = null;
      draft.preparedRest = null;
      this.discardPendingExerciseTime();
      if (markSkipped) {
        line.segments.forEach((segment, index) => {
          if (affected.has(segment.guidedSegmentKey)) {
            line.segments[index] = {guidedSegmentKey: segment.guidedSegmentKey, skipped: true};
            line.exerciseElapsedBySegment[index] = 0;
          }
        });
      } else {
        const retained = line.segments.map((segment, index) => index).filter(index => !affected.has(line.segments[index].guidedSegmentKey));
        line.exerciseElapsedBySegment = retained.map(index => line.exerciseElapsedBySegment[index] || 0);
        draft.estimatedSecondsByLine[lineIndex] = retained.map(index => draft.estimatedSecondsByLine[lineIndex][index]);
        line.segments = retained.map(index => line.segments[index]);
        line.omitFromActual = !line.segments.length;
      }
      line.exerciseDurationMilliseconds = exerciseDurationMilliseconds(line);
      this.advanceToUnfinishedSet(now, previousStep);
    },
    markExerciseSkipped() { this.movePastExercise(true); },
    moveOnWithoutLogging() { this.movePastExercise(false); },
    completeWorkout() {
      if (!this.validateSaunaRounds()) return;
      this.guidedWorkoutState.draft.workout.endTime = new Date().toISOString();
      saveGuidedWorkoutDraft();
    },
    validateSaunaRounds() {
      const rounds = this.guidedWorkoutState.draft.workout.saunaRoundsMinutes;
      if (this.guidedWorkoutState.draft.workout.saunaSession && (!rounds.length || rounds.some(minutes => !Number.isInteger(minutes) || minutes <= 0) || this.saunaDuration > 2147483647 - this.savedDurationMinutes)) {
        this.saveError = i18nText('Enter at least one sauna round with positive whole minutes');
        return false;
      }
      this.saveError = '';
      return true;
    },
    async save() {
      if (!this.validateSaunaRounds()) return;
      this.saving = true;
      this.saveError = '';
      const draft = this.guidedWorkoutState.draft;
      const email = this.state.user.mail;
      const generation = this.openGeneration;
      try {
        const timing = draft.timer ? roundedPhaseMinutes(draft.timer) : {};
        const lines = draft.workout.lines.filter(line => !line.omitFromActual && line.segments.length).map(line => ({...line, exerciseDurationSeconds: Math.floor(line.exerciseDurationMilliseconds / 1000)}));
        const saved = await workoutService.save({...draft.workout, lines, ...timing, ...(draft.timer ? {durationMinutes: Object.values(timing).reduce((sum, minutes) => sum + minutes, 0) + this.saunaDuration} : {}), recordingKey: draft.recordingKey});
        discardSavedGuidedWorkoutDraft(email, draft.recordingKey);
        if (generation !== this.openGeneration) return;
        this.saving = false;
        this.closeEditor();
        await openSavedWorkout(this.$router, saved);
      } catch (error) { this.saveError = error.message || i18nText('Could not save the workout.'); }
      finally { this.saving = false; }
    },
    leavePage() {
      if (this.handingOff) { this.manualTransfer = null; this.handingOff = false; }
      this.openGeneration += 1;
      this.opening = false;
      if (this.editDialog) this.finishSetEdit();
      this.workoutBeingEdited = null;
      this.restDialog = false;
      if (guidedWorkoutState.editor === this.editor && guidedWorkoutState.draft) { saveGuidedWorkoutDraft(); this.minimized = true; }
      this.visible = false;
    },
    minimize() { this.leavePage(); this.$router.push('/workouts'); },
    close() { this.closeEditor(); this.$router.push('/workouts'); },
    closeEditor() { if (this.handingOff) { this.manualTransfer = null; this.handingOff = false; } this.openGeneration += 1; this.opening = false; if (guidedWorkoutState.editor === this.editor && guidedWorkoutState.draft) saveGuidedWorkoutDraft(); closeGuidedWorkoutEditor(this.editor); this.minimized = false; this.visible = false; this.editDialog = false; this.workoutBeingEdited = null; this.restDialog = false; },
    async discard() {
      const expected = this.discardPrompt;
      this.discardPrompt = null;
      const generation = ++this.openGeneration;
      const alreadyOwned = guidedWorkoutState.editor === this.editor;
      const acquired = await openGuidedWorkoutEditor(this.editor);
      if (generation !== this.openGeneration) return;
      if (!acquired) { this.lockError = i18nText('This guided workout is open in another tab. Close it there first.'); this.visible = true; await this.$router.push('/workouts/guided'); return; }
      if (JSON.stringify(guidedWorkoutState.draft) !== expected) {
        if (!alreadyOwned) closeGuidedWorkoutEditor(this.editor);
        this.$toast.add({severity: 'info', summary: i18nText('The workout draft changed. Review it before discarding it.'), life: 6000});
        return;
      }
      discardGuidedWorkoutDraft();
      this.close();
    }
  }
};
</script>

<style scoped>
.guided-workout-minimized { position: fixed; z-index: 999; right: max(1rem, env(safe-area-inset-right)); bottom: max(1rem, env(safe-area-inset-bottom)); display: flex; flex-wrap: wrap; align-items: center; gap: .5rem 1rem; max-width: min(100% - 2rem, 520px); padding: .75rem; border: 1px solid #c8cdd2; border-radius: 8px; background: var(--surface-card, #fff); box-shadow: 0 2px 12px #0003; }
.guided-workout-minimized > div { display: grid; gap: .25rem; min-width: 0; overflow-wrap: anywhere; }
.guided-workout-minimized span { color: #59636e; }

.error { color: #c62828; }
</style>
