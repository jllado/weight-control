<template>
  <section class="weekly-plan" :aria-label="$t('Weekly workout plan')">
    <div class="plan-toolbar">
      <h2>{{ draft ? (creating ? $t('New weekly plan') : $t('Edit weekly plan')) : viewed ? $t('Previous weekly plan') : $t('Weekly plan') }}</h2>
      <div class="plan-actions action-group" v-if="!draft">
        <Button v-if="viewed" :label="$t('Current plan')" icon="pi pi-arrow-left" class="p-button-outlined" @click="showCurrent" />
        <Button v-else-if="current" :label="$t('Edit plan')" icon="pi pi-pencil" class="p-button-outlined" :disabled="loading" @click="edit" />
        <Button v-if="viewed" :label="$t('Plan progress')" icon="pi pi-chart-bar" class="p-button-outlined" @click="$router.push({path: '/plan/progress', query: {planId: viewed.id}})" />
        <Button v-if="viewed" :label="$t('Restore as new plan')" icon="pi pi-replay" :disabled="loading || !!loadError" @click="openPlanAction('restore')" />
        <Button v-else-if="current" :label="$t('Archive plan')" icon="pi pi-folder" class="p-button-outlined" :disabled="loading || !!loadError" @click="openPlanAction('archive')" />
        <Button :label="$t('New plan')" icon="pi pi-plus" :disabled="loading" @click="newDialog = true" />
        <Button :label="$t('Previous plans')" icon="pi pi-history" class="p-button-outlined" :disabled="loading" @click="showArchive" />
      </div>
    </div>
    <p v-if="loading" role="status">{{ $t('Loading workout plan…') }}</p>
    <p v-if="loadError" role="alert" class="error">{{ loadError }} <Button :label="$t('Retry')" class="p-button-text" @click="load" /></p>
    <p v-if="!loading && !displayed && !loadError">{{ $t('No weekly plan yet. Create a plan for your next commitment.') }}</p>
    <template v-if="displayed">
      <p>{{ periodLabel(displayWeek.start, displayWeek.end) }}</p>
      <SaveFields :saving="saving">
      <div v-if="draft" class="p-fluid p-formgrid p-grid">
        <div class="p-field p-col-12 p-md-6"><label for="workout-plan-start">{{ $t('Start date') }}</label><input id="workout-plan-start" v-model="draft.startDate" type="date" class="p-inputtext p-component" /></div>
        <div class="p-field p-col-12 p-md-6"><label for="workout-plan-review">{{ $t('Review date') }}</label><input id="workout-plan-review" v-model="draft.reviewDate" type="date" :min="draft.startDate" class="p-inputtext p-component" /></div>
        <div class="p-field p-col-12"><label for="workout-plan-notes">{{ $t('Notes (optional)') }}</label><textarea id="workout-plan-notes" v-model="draft.notes" rows="2" maxlength="500" class="p-inputtext p-component" /></div>
      </div>
      <template v-else>
        <p>{{ $t('Start') }} {{ date(displayed.startDate) }} {{ $t('· Review') }} {{ date(displayed.reviewDate) }} <Tag v-if="!viewed && reviewDue" value="Review due" severity="warning" /></p>
        <p v-if="viewed">{{ $t('Archived') }} {{ date(madridDate(new Date(viewed.archivedAt))) }}</p>
        <p v-if="displayed.notes" class="plan-note">{{ displayed.notes }}</p>
      </template>
      <p v-if="!draft && !viewed && !exercisesReady" class="plan-help" role="status">{{ exercisesLoading ? $t('Loading exercises…') : $t('Load exercises before starting a guided workout. Use Retry exercises above.') }}</p>
      <div class="plan-days">
        <article v-for="{day, index} in orderedDays" :key="day.day" :data-weekday="day.day" class="plan-day">
          <div class="plan-day-header">
            <button type="button" class="plan-day-toggle" :aria-expanded="expanded.includes(day.day)" :aria-controls="`planned-${day.day}`" @click="toggle(day.day)">
              <i :class="expanded.includes(day.day) ? 'pi pi-chevron-down' : 'pi pi-chevron-right'" aria-hidden="true" />
              <span><strong>{{ dayLabel(day.day) }}</strong><span class="plan-day-summary">{{ summary(day) }}</span></span>
            </button>
            <div v-if="draft" class="plan-actions action-group">
              <Button :label="$t('Add session')" icon="pi pi-plus" class="p-button-outlined p-button-sm" @click="addSession(index)" />
              <Button :label="$t('Rest')" icon="pi pi-pause" :class="day.rest === true ? 'p-button-secondary p-button-sm' : 'p-button-outlined p-button-sm'" @click="setRest(index)" />
              <Button :label="$t('Copy')" icon="pi pi-copy" class="p-button-outlined p-button-sm" @click="copyIndex = index; copySource = null" />
            </div>
          </div>
          <div v-show="expanded.includes(day.day)" :id="`planned-${day.day}`" class="plan-day-details">
            <p v-if="day.rest" class="plan-note">{{ $t('Rest day') }}<span v-if="day.note"> · {{ day.note }}</span></p>
            <section v-for="(session, sessionIndex) in day.sessions" :key="sessionIndex" class="planned-session" :aria-label="sessionTitle(session, sessionIndex)">
              <div class="planned-session-heading">
                <strong>{{ sessionTitle(session, sessionIndex) }}</strong>
                <Tag v-if="session.saunaSession" value="Sauna" class="sauna-tag" />
                <div v-if="draft" class="plan-actions action-group action-group--compact">
                  <CompactAction :aria-label="$t('Move up')" icon="pi pi-arrow-up" :disabled="sessionIndex === 0" @click="moveSession(index, sessionIndex, -1)" />
                  <CompactAction :aria-label="$t('Move down')" icon="pi pi-arrow-down" :disabled="sessionIndex === day.sessions.length - 1" @click="moveSession(index, sessionIndex, 1)" />
                  <CompactAction :aria-label="$t('Edit {0}', sessionTitle(session, sessionIndex))" icon="pi pi-pencil" @click="editDay(index, sessionIndex)" />
                  <CompactAction :aria-label="$t('Remove')" icon="pi pi-trash" destructive @click="removeSession(index, sessionIndex)" />
                </div>
              </div>
              <WorkoutForecast v-if="!draft && current && !viewed && day.day === todayDay && expanded.includes(day.day)"
                before :seconds="exercisesReady ? startDuration(session) : null">
                <Button :label="$t('Start guided')" icon="pi pi-play" class="p-button-outlined p-button-sm" :loading="exercisesLoading" :aria-busy="exercisesLoading" :disabled="!!guidedWorkoutState.draft || !exercisesReady" @click="startGuidedSession(session)" />
              </WorkoutForecast>
              <p v-if="session.note" class="plan-note">{{ session.note }}</p>
              <p v-if="session.saunaSession" class="plan-note">{{ saunaSummary(session.saunaRoundsMinutes) }} · {{ session.saunaRoundsMinutes.map((minutes, index) => `Round ${index + 1}: ${minutes} min`).join(' · ') }}</p>
              <div v-for="line in session.lines" :key="line.exerciseId" class="planned-exercise">
                <ExercisePicture :src="picture(line.exerciseId)" :name="line.exerciseName" :description="line.exerciseDescription" />
                <strong>{{ line.exerciseName }}</strong><small> · {{ exerciseTypeLabel(line.exerciseType) }}</small>
                <Tag v-if="line.supersetGroupId" value="Superset" severity="info" />
                <p v-if="line.exerciseDescription" class="plan-help">{{ line.exerciseDescription }}</p>
                <p v-if="line.restSeconds != null" class="plan-help">{{ $t('Rest between sets: {0} s', line.restSeconds) }}</p>
                <ol><li v-for="(segment, segmentIndex) in line.segments" :key="segmentIndex">{{ target(line, segment) }}</li></ol>
              </div>
            </section>
          </div>
        </article>
      </div>
      </SaveFields>
      <div v-if="draft" class="plan-footer">
        <p v-if="saveError" class="error plan-save-error" role="alert">{{ saveError }}</p>
        <div class="plan-actions action-group">
          <Button :label="saving ? $t('Saving…') : $t('Save plan')" icon="pi pi-check" :loading="saving" :disabled="saving" :aria-busy="saving" @click="save" />
          <Button :label="$t('Cancel')" class="p-button-secondary" :disabled="saving" @click="cancel" />
        </div>
      </div>
    </template>
    <Dialog :header="$t('New weekly plan')" appendTo="body" v-model:visible="newDialog" :modal="true" :style="{width: 'min(480px, 94vw)'}">
      <p v-if="current">{{ $t('Saving a new plan archives your current commitment. You can review it in Previous plans.') }}</p><p v-else>{{ $t('Choose a workout or rest for every weekday.') }}</p>
      <template #footer><div class="plan-actions action-group"><Button :label="$t('Start blank')" @click="create(false)" /><Button v-if="current" :label="$t('Copy current plan')" class="p-button-outlined" @click="create(true)" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="newDialog = false" /></div></template>
    </Dialog>
    <Dialog :header="planAction === 'archive' ? $t('Archive plan') : $t('Restore as new plan')" appendTo="body" :visible="!!planAction" :modal="true"
      :closable="!saving" :closeOnEscape="!saving" :style="{width: 'min(480px, 94vw)'}" @update:visible="planAction = null">
      <SaveFields :saving="saving">
        <p v-if="planAction === 'archive'">{{ $t('This moves your week to Previous plans and leaves you without an active workout plan.') }}</p>
        <template v-else-if="planAction === 'restore'">
          <div class="p-fluid p-formgrid p-grid">
            <div class="p-field p-col-12 p-md-6"><label for="restore-plan-start">{{ $t('Start date') }}</label><input id="restore-plan-start" v-model="restoreDates.startDate" type="date" class="p-inputtext p-component" /></div>
            <div class="p-field p-col-12 p-md-6"><label for="restore-plan-review">{{ $t('Review date') }}</label><input id="restore-plan-review" v-model="restoreDates.reviewDate" type="date" :min="restoreDates.startDate" class="p-inputtext p-component" /></div>
          </div>
          <p v-if="!exercisesReady" role="status">{{ exercisesLoading ? $t('Loading exercises…') : $t('Reload the exercise catalog before restoring this plan.') }}</p>
          <p v-else-if="unavailableExercises.length" role="alert" class="error plan-note">{{ $t('Unavailable exercises: {0}', unavailableExercises.join(', ')) }}</p>
          <p v-if="current">{{ $t('Restoring this week will archive your current plan.') }}</p>
        </template>
        <template v-if="current">
          <strong>{{ $t('Current plan') }}</strong>
          <p>{{ $t('Start') }} {{ date(current.startDate) }} {{ $t('· Review') }} {{ date(current.reviewDate) }}</p>
          <p v-if="current.notes" class="plan-note">{{ current.notes }}</p>
          <details>
            <summary>{{ $t('Weekly workout plan') }}</summary>
            <ul class="plan-note"><li v-for="day in current.days" :key="day.day"><strong>{{ dayLabel(day.day) }}</strong> · {{ summary(day) }}</li></ul>
          </details>
        </template>
      </SaveFields>
      <p v-if="actionError" class="error plan-note" role="alert">{{ actionError }}</p>
      <template #footer><div class="action-group">
        <Button :label="planAction === 'archive' ? $t('Archive plan') : current ? $t('Archive current and restore') : $t('Restore as new plan')" icon="pi pi-check" :loading="saving" :aria-busy="saving" :disabled="saving || (planAction === 'restore' && (!exercisesReady || unavailableExercises.length > 0))" @click="savePlanAction" />
        <Button :label="$t('Cancel')" class="p-button-secondary" :disabled="saving" @click="planAction = null" />
      </div></template>
    </Dialog>
    <Dialog :header="$t('Copy a day')" appendTo="body" :visible="copyIndex !== null" @update:visible="copyIndex = null" :modal="true" :style="{width: 'min(420px, 94vw)'}">
      <label for="plan-copy-source">{{ $t('Copy from') }}</label><Dropdown inputId="plan-copy-source" :aria-label="$t('Copy from')" v-model="copySource" :options="copyOptions" optionLabel="label" optionValue="value" :placeholder="$t('Select a day')" class="plan-copy-select" />
      <p>{{ $t('This replaces all sessions and notes on the destination day.') }}</p>
      <template #footer><div class="action-group"><Button :label="$t('Copy')" :disabled="copySource === null" @click="copyDay" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="copyIndex = null" /></div></template>
    </Dialog>
    <Dialog :header="$t('Previous plans')" appendTo="body" v-model:visible="archiveDialog" :modal="true" :style="{width: 'min(640px, 94vw)'}">
      <p v-if="archiveError" class="error" role="alert">{{ archiveError }} <Button :label="$t('Retry')" class="p-button-text" @click="loadArchive(archive.page)" /></p>
      <DataTable :value="archive.items" :loading="archiveLoading" :paginator="true" :lazy="true" :rows="10" :first="archive.page * 10" :totalRecords="archive.totalElements" @page="loadArchive($event.page)" responsiveLayout="scroll">
        <template #empty>{{ $t('No previous plans.') }}</template>
        <Column :header="$t('Start')"><template #body="{data}">{{ date(data.startDate) }}</template></Column>
        <Column :header="$t('Review')"><template #body="{data}">{{ date(data.reviewDate) }}</template></Column>
        <Column header=""><template #body="{data}"><CompactAction icon="pi pi-eye" :aria-label="$t('View')" @click="viewArchive(data.id)" /></template></Column>
      </DataTable>
    </Dialog>
    <WorkoutEditor v-if="dayIndex !== null" :show="true" :planning="true" :workout="dayWorkout" @onSave="saveDay" @onClose="dayIndex = null" />
  </section>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import dayjs from 'dayjs';
import Tag from 'primevue/tag';
import {planningWeek, weekdaysFrom, madridDate, dayLabel, periodLabel} from '../model/PlanningWeek';
import WorkoutPlan, {copyPlan} from '../model/WorkoutPlan';
import {saunaSummary} from '../model/Workout';
import service from '../services/WorkoutPlanService';
import {exerciseTypeLabel} from '../model/WorkoutExercise';
import ExercisePicture from './ExercisePicture.vue';
import WorkoutEditor from './WorkoutEditor.vue';
import {guidedDefaultRestSeconds, guidedWorkoutState, plannedWorkoutDurationSeconds, startGuidedWorkout} from '@/services/GuidedWorkoutService';
import {userState} from '@/state';
import WorkoutForecast from './WorkoutForecast.vue';

export default {
  name: 'WeeklyWorkoutPlan', components: {ExercisePicture, WorkoutEditor, Tag, WorkoutForecast},
  props: {exercises: {type: Array, required: true}, exercisesReady: {type: Boolean, required: true}, exercisesLoading: {type: Boolean, required: true}},
  data() { return {current: null, viewed: null, draft: null, guidedWorkoutState, creating: false, loading: false, saving: false, loadError: '', saveError: '', expanded: [], newDialog: false, dayIndex: null, sessionIndex: null, copyIndex: null, copySource: null, planAction: null, restoreDates: null, actionError: '', archiveDialog: false, archiveLoading: false, archiveError: '', archive: {items: [], page: 0, totalElements: 0}}; },
  computed: {
    unavailableExercises() {
      if (this.planAction !== 'restore') return [];
      const available = new Set(this.exercises.map(exercise => exercise.id));
      const missing = new Map();
      for (const day of this.viewed.days) for (const session of day.sessions) for (const line of session.lines) {
        if (!available.has(line.exerciseId)) missing.set(line.exerciseId, line.exerciseName);
      }
      return [...missing.values()];
    },
    displayed() { return this.draft || this.viewed || this.current; },
    displayWeek() {
      const date = this.viewed ? madridDate(new Date(this.viewed.archivedAt)) : madridDate();
      return planningWeek(!this.viewed && this.displayed.startDate > date ? this.displayed.startDate : date);
    },
    orderedDays() {
      return weekdaysFrom(this.displayWeek.firstDay).map(weekday => {
        const index = this.displayed.days.findIndex(day => day.day === weekday);
        return {day: this.displayed.days[index], index};
      });
    },
    todayDay() { return dayjs(madridDate()).format('dddd').toUpperCase(); },
    reviewDue() { return this.current && this.current.reviewDate <= madridDate(); },
    dayWorkout() { const day = this.draft.days[this.dayIndex], session = this.sessionIndex === null ? {name: null, note: '', lines: [], saunaSession: false, saunaRoundsMinutes: []} : day.sessions[this.sessionIndex]; return {workoutDate: this.draft.startDate, note: session.note || '', plannedSessionName: session.name, saunaSession: session.saunaSession, saunaRoundsMinutes: session.saunaRoundsMinutes, lines: session.lines.map(line => ({...line, sets: line.segments, intervals: line.segments}))}; },
    copyOptions() { return this.draft ? this.orderedDays.map(({day, index}) => ({label: dayLabel(day.day), value: index, ready: day.rest === true || day.sessions.length > 0})).filter(day => day.value !== this.copyIndex && day.ready) : []; }
  },
  watch: {
    '$route.query.planId'() { this.loadRouteArchive(); }
  },
  async created() { await this.load(); },
  methods: {
    dayLabel, exerciseTypeLabel, saunaSummary, periodLabel, madridDate,
    date(value) { return dayjs(value).format('DD/MM/YYYY'); },
    picture(id) { return this.exercises.find(exercise => exercise.id === id)?.imageUrl; },
    startDuration(session) {
      return plannedWorkoutDurationSeconds(session, this.exercises, guidedDefaultRestSeconds(userState().user.mail));
    },
    startGuidedSession(session) {
      const lines = session.lines.map(line => ({...line, imageUrl: this.picture(line.exerciseId), segments: line.segments.map(segment => ({...segment}))}));
      const targets = lines.map(line => ({exerciseName: line.exerciseName, exerciseDescription: line.exerciseDescription, trackingMode: line.trackingMode, exerciseType: line.exerciseType, cardioMetric: line.cardioMetric, stretchingUnit: line.stretchingUnit, supersetGroupId: line.supersetGroupId, segments: line.segments.map(segment => ({...segment}))}));
      startGuidedWorkout({workoutDate: dayjs().format('YYYY-MM-DD'), note: session.note || null, plannedSessionName: session.name || null, startTime: dayjs().format('HH:mm'), durationMinutes: null, warmUpMinutes: null, trainingMinutes: null, stretchingMinutes: null, cardioMinutes: null, plannedTargets: targets, estimatedSecondsPerSetByLine: lines.map(line => this.exercises.find(exercise => exercise.id === line.exerciseId)?.estimatedSecondsPerSet ?? null), saunaSession: !!session.saunaSession, saunaRoundsMinutes: [...(session.saunaRoundsMinutes || [])], plannedSaunaRoundsMinutes: session.saunaSession ? [...session.saunaRoundsMinutes] : null, lines});
    },
    sessionTitle(session, index) { return session.name || session.lines.find(line => (line.exerciseType || this.exercises.find(exercise => exercise.id === line.exerciseId)?.exerciseType) === 'TRAINING')?.exerciseName || session.lines[0]?.exerciseName || (session.saunaSession ? i18nText('Sauna') : i18nText('Session {0}', index + 1)); },
    summary(day) { if (day.rest === null) return i18nText('Choose workout or rest'); if (day.rest) return i18nText('Rest'); return day.sessions.map((session, index) => `${this.sessionTitle(session, index)}${session.saunaSession ? ` (${saunaSummary(session.saunaRoundsMinutes)})` : ''}`).join(' · '); },
    toggle(day) { this.expanded = this.expanded.includes(day) ? this.expanded.filter(value => value !== day) : [...this.expanded, day]; },
    async load() {
      this.loading = true; this.loadError = '';
      try { this.current = await service.current(); await this.loadRouteArchive(); }
      catch (e) { this.loadError = e.message; }
      finally { this.loading = false; }
    },
    async loadRouteArchive() {
      const id = this.$route.query.planId;
      if (id && String(this.viewed?.id) === id) return;
      this.planAction = null;
      this.viewed = null;
      this.expanded = [];
      if (!id) return;
      try {
        const plan = await service.get(id);
        if (this.$route.query.planId !== id) return;
        if (!plan.archivedAt) throw new Error(i18nText('This plan is not archived.'));
        this.viewed = plan;
      } catch (e) { if (this.$route.query.planId === id) this.loadError = e.message; }
    },
    showCurrent() {
      this.viewed = null;
      if (this.$route.query.planId) this.$router.replace({query: {...this.$route.query, planId: undefined}});
    },
    openPlanAction(action) {
      this.actionError = '';
      if (action === 'restore') {
        const startDate = madridDate();
        this.restoreDates = {startDate, reviewDate: dayjs(startDate).add(6, 'week').format('YYYY-MM-DD')};
      }
      this.planAction = action;
    },
    async savePlanAction() {
      if (this.saving) return;
      this.actionError = '';
      if (this.planAction === 'restore') {
        const {startDate, reviewDate} = this.restoreDates;
        if (!startDate || !reviewDate || reviewDate < startDate) {
          this.actionError = i18nText('Enter start and review dates, with review on or after start.');
          return;
        }
      }
      this.saving = true;
      try {
        if (this.planAction === 'archive') {
          await service.archiveCurrent(this.current);
          this.current = null;
        } else {
          this.current = await service.restore(this.viewed.id, this.restoreDates, this.current);
          this.showCurrent();
        }
        this.planAction = null;
        this.expanded = [];
      } catch (e) {
        this.actionError = e.message;
        if (e.status === 409) {
          this.planAction = null;
          this.loadError = e.message;
        }
      } finally { this.saving = false; }
    },
    edit() { this.draft = new WorkoutPlan(this.current); this.creating = false; this.saveError = ''; },
    create(copy) { this.draft = new WorkoutPlan(copy ? this.current : undefined); if (copy) { const dates = new WorkoutPlan(); this.draft.startDate = dates.startDate; this.draft.reviewDate = dates.reviewDate; } this.creating = true; this.showCurrent(); this.newDialog = false; this.saveError = ''; },
    cancel() { this.draft = null; this.saveError = ''; },
    editDay(index, sessionIndex) { this.dayIndex = index; this.sessionIndex = sessionIndex; },
    addSession(index) { this.dayIndex = index; this.sessionIndex = null; },
    saveDay(workout) { const day = this.draft.days[this.dayIndex], session = {name: workout.plannedSessionName || null, note: workout.note || null, lines: workout.lines, saunaSession: workout.saunaSession, saunaRoundsMinutes: workout.saunaRoundsMinutes}; if (this.sessionIndex === null) day.sessions.push(session); else day.sessions.splice(this.sessionIndex, 1, session); day.rest = false; day.note = null; this.dayIndex = null; this.sessionIndex = null; if (!this.expanded.includes(day.day)) this.expanded.push(day.day); },
    moveSession(dayIndex, sessionIndex, offset) { const sessions = this.draft.days[dayIndex].sessions, [session] = sessions.splice(sessionIndex, 1); sessions.splice(sessionIndex + offset, 0, session); },
    removeSession(dayIndex, sessionIndex) { const day = this.draft.days[dayIndex]; if (day.sessions.length === 1 && !confirm(i18nText('Remove the last session and mark this day as rest?'))) return; day.sessions.splice(sessionIndex, 1); if (!day.sessions.length) { day.rest = true; day.note = null; } },
    setRest(index) { const day = this.draft.days[index]; if (day.rest) { day.rest = false; day.note = null; return; } if (day.sessions.length && !confirm(i18nText('Replace all sessions with a rest day?'))) return; day.rest = true; day.sessions = []; day.note = null; },
    copyDay() { const destinationDay = this.draft.days[this.copyIndex]; if ((destinationDay.sessions.length || destinationDay.note) && !confirm(i18nText('Replace all sessions and notes on the destination day?'))) return; const destination = destinationDay.day; this.draft.days[this.copyIndex] = {...copyPlan(this.draft.days[this.copySource]), day: destination}; this.copyIndex = null; },
    reportSaveError(message) {
      this.saveError = message;
      this.$toast.add({severity: 'error', summary: i18nText('Workout plan not saved'), detail: message, life: 4000});
    },
    async save() {
      if (this.saving) return;
      this.saveError = '';
      if (!this.draft.startDate || !this.draft.reviewDate || this.draft.reviewDate < this.draft.startDate) { this.reportSaveError(i18nText('Enter start and review dates, with review on or after start.')); return; }
      if (this.draft.days.some(day => day.rest === null || (!day.rest && (!day.sessions.length || day.sessions.some(session => !session.lines.length && !session.saunaSession))))) { this.reportSaveError(i18nText('Choose a workout or rest for all seven days.')); return; }
      this.saving = true;
      try { this.current = await (this.creating ? service.create(this.draft) : service.update(this.draft)); this.draft = null; this.saveError = ''; this.$toast.add({severity: 'success', summary: i18nText('Workout plan saved'), life: 3000}); }
      catch (e) { this.reportSaveError(e.message); }
      finally { this.saving = false; }
    },
    async showArchive() { this.archiveDialog = true; await this.loadArchive(0); },
    async loadArchive(page) { this.archiveLoading = true; this.archiveError = ''; try { this.archive = await service.archive(page); } catch (e) { this.archiveError = e.message; } finally { this.archiveLoading = false; } },
    async viewArchive(id) {
      this.archiveLoading = true; this.archiveError = '';
      try {
        this.viewed = await service.get(id);
        this.archiveDialog = false; this.expanded = [];
        await this.$router.push({query: {...this.$route.query, planId: String(id)}});
      } catch (e) { this.archiveError = e.message; }
      finally { this.archiveLoading = false; }
    },
    target(line, segment) {
      const duration = seconds => `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
      if (line.stretchingUnit === 'BREATHS') return `${segment.breaths} ${segment.breaths === 1 ? 'breath' : 'breaths'}`;
      if (line.trackingMode === 'REPS') return `${segment.weight ?? 0} kg × ${segment.repetitions} reps`;
      if (line.trackingMode === 'SECONDS') return `${line.exerciseType === 'STRETCHING' ? '' : `${segment.weight ?? 0} kg × `}${duration(segment.durationSeconds)}`;
      const metric = line.cardioMetric || this.exercises.find(exercise => exercise.id === line.exerciseId)?.cardioMetric;
      const metricKey = metric === 'CADENCE_RPM' && segment.cadenceRpm == null ? 'speedKph' : metric === 'CADENCE_RPM' ? 'cadenceRpm' : 'speedKph';
      return [duration(segment.durationSeconds), ...[['distanceKm', 'km'], [metricKey, metric === 'CADENCE_RPM' ? 'RPM' : 'km/h'], ['inclinePercent', '% incline'], ['resistanceLevel', 'resistance']].filter(([key]) => segment[key] != null).map(([key, unit]) => `${segment[key]} ${unit}`)].join(' · ');
    }
  }
};
</script>

<style scoped>
.weekly-plan { min-width: 0; }
.plan-toolbar, .plan-day-header { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }

.plan-toolbar { justify-content: space-between; margin-bottom: 1rem; }
.plan-toolbar h2 { font-size: 1.2rem; margin: 0; }
.plan-days { display: grid; gap: .75rem; }
.plan-day { border: 1px solid #dee2e6; border-radius: 4px; padding: .75rem; min-width: 0; }
.plan-day-toggle { display: flex; align-items: center; gap: .75rem; flex: 1; min-width: 0; text-align: left; color: inherit; background: none; border: 0; font: inherit; padding: .3rem 0; cursor: pointer; }
.plan-day-toggle span { min-width: 0; }
.plan-day-summary { display: block; margin-top: .25rem; font-size: .9rem; overflow-wrap: anywhere; }
.plan-day-details { margin-top: .75rem; overflow-wrap: anywhere; }
.plan-note { white-space: pre-wrap; overflow-wrap: anywhere; }
.plan-help { color: var(--text-color-secondary); font-size: .9rem; }
.planned-exercise + .planned-exercise { margin-top: 1rem; }
.planned-session { border-top: 1px solid #dee2e6; padding-top: .75rem; margin-top: .75rem; min-width: 0; }
.planned-session-heading { display: flex; justify-content: space-between; align-items: center; gap: .5rem; flex-wrap: wrap; overflow-wrap: anywhere; }
.planned-exercise ol { padding-left: 1.5rem; margin: .4rem 0; }
.plan-footer { margin-top: 1rem; }
.plan-copy-select { width: 100%; margin-top: .5rem; }
textarea { resize: vertical; }
@media (max-width: 640px) { .plan-day-toggle { flex-basis: 100%; } .plan-toolbar > .plan-actions { width: 100%; } }
</style>
