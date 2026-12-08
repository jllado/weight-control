<template>
  <div>
    <GuidedWorkoutResume />
    <p v-if="exercises_error" class="error" role="alert">{{ exercises_error }} <Button :label="$t('Retry exercises')" class="p-button-text" @click="loadExercises" /></p>
    <ScrollableTabView ref="workout_tabs" class="workout-tabs" v-model:activeIndex="active_tab" scrollable>
      <TabPanel :header="$t('Diary')">
        <div v-if="opened_tabs.includes(0)">
          <p v-if="diary_error" class="error" role="alert">{{ diary_error.message }} <Button :label="$t('Retry workouts')" class="p-button-text" @click="loadDiaryPage(diary_error)" /></p>
          <DataTable v-if="!mobile_diary" class="diary-desktop" :value="workouts" :paginator="true" :lazy="true" :rows="10" :totalRecords="total_workouts" :first="diary_page * 10" :loading="diary_loading" responsiveLayout="scroll" @page="loadDiaryPage"
                   paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                   :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
          <template #header>
            <div class="table-header">
              {{ $t('Workouts') }}
              <Button icon="pi pi-plus" :label="$t('New')" @click="createWorkout" />
            </div>
          </template>
          <Column :header="$t('Training day')" headerStyle="width: 240px" bodyStyle="vertical-align: top">
            <template #body="day">
              <strong>{{ day.data.workoutDateFormat }}</strong>
              <div v-if="day.data.assessment" class="p-mt-2"><WorkoutAssessment :assessment="day.data.assessment" :date="day.data.workoutDateFormat" compact /></div>
            </template>
          </Column>
          <Column :header="$t('Sessions')">
            <template #body="day">
              <article v-for="(workout, index) in day.data.sessions" :key="workout.id" :id="`diary-workout-${workout.id}`" class="diary-day-session">
                <strong>{{ $t('Session') }} {{ index + 1 }}</strong>
                <WorkoutTiming :workout="workout" />
                <div v-for="line in workout.lines" :key="line.position" class="diary-workout-line">
                  <div class="diary-exercise-heading"><ExercisePicture :src="exerciseImage(line.exerciseId)" :name="line.exerciseName" :description="line.exerciseDescription" /><div class="diary-exercise-heading-text"><strong>{{ line.exerciseName }}</strong><span v-if="line.exerciseType !== ExerciseType.TRAINING" class="workout-type-label">{{ exerciseTypeLabel(line.exerciseType) }}</span></div></div>
                  <div v-if="line.exerciseDurationSeconds != null" class="diary-exercise-time">{{ $t('Exercise time') }} {{ formatElapsed(line.exerciseDurationSeconds) }}</div>
                  <div v-for="segment in workoutSegments(line)" :key="segment.position" class="diary-workout-segment">
                    {{ formatWorkoutSegment(line, segment) }}<WorkoutRecordBadges :events="segment.recordEvents" />
                  </div>
                </div>
                <p v-if="workout.note">{{ workout.note }}</p>
                <div class="diary-row-actions action-group action-group--compact">
                  <CompactAction icon="pi pi-pencil" :aria-label="$t('Edit workout')" @click="editWorkout(workout)" />
                  <CompactAction icon="pi pi-trash" :aria-label="$t('Delete workout')" destructive :action="() => removeWorkout(workout)" :busyLabel="$t('Deleting…')" />
                </div>
              </article>
            </template>
          </Column>
          </DataTable>
          <div v-else class="diary-mobile">
          <div class="table-header">
            {{ $t('Workouts') }}
            <Button icon="pi pi-plus" :label="$t('New')" @click="createWorkout" />
          </div>
          <div v-if="diary_loading" class="mobile-diary-message">{{ $t('Loading workouts…') }}</div>
          <div v-else-if="!diary_error && workouts.length === 0" class="mobile-diary-message">{{ $t('No workouts recorded.') }}</div>
          <section v-for="day in workouts" :key="day.workoutDate" class="mobile-diary-day">
            <strong>{{ day.workoutDateFormat }}</strong>
            <div v-if="day.assessment" class="p-my-2"><WorkoutAssessment :assessment="day.assessment" :date="day.workoutDateFormat" compact /></div>
          <article v-for="workout in day.sessions" :key="workout.id" :id="`diary-workout-${workout.id}`" class="mobile-diary-workout">
            <button
                class="mobile-diary-summary"
                type="button"
                :aria-expanded="expanded_mobile_workout_id === workout.id"
                :aria-controls="`mobile-workout-details-${workout.id}`"
                @click="toggleMobileWorkout(workout.id)">
              <span>
                <strong>{{ mobileWorkoutTitle(workout) }}</strong><Tag v-if="workout.saunaSession" value="Sauna" class="sauna-tag" /><small v-if="workout.saunaSession">{{ saunaSummary(workout.saunaRoundsMinutes) }}</small>
                <span class="mobile-diary-date">{{ workout.workoutDateFormat }} · {{ workout.startTime || $t('Untimed') }}</span>
              </span>
              <i :class="expanded_mobile_workout_id === workout.id ? 'pi pi-chevron-up' : 'pi pi-chevron-down'" aria-hidden="true"></i>
            </button>
            <div v-if="expanded_mobile_workout_id === workout.id" :id="`mobile-workout-details-${workout.id}`" class="mobile-diary-details">
              <WorkoutTiming :workout="workout" class="p-mb-2" />
              <div v-for="line in workout.lines" :key="line.position" class="diary-workout-line">
                <div class="diary-exercise-heading"><ExercisePicture :src="exerciseImage(line.exerciseId)" :name="line.exerciseName" :description="line.exerciseDescription" /><div class="diary-exercise-heading-text"><strong>{{ line.exerciseName }}</strong><span v-if="line.exerciseType !== ExerciseType.TRAINING" class="workout-type-label">{{ exerciseTypeLabel(line.exerciseType) }}</span></div></div>
                <div v-if="line.exerciseDurationSeconds != null" class="diary-exercise-time">{{ $t('Exercise time') }} {{ formatElapsed(line.exerciseDurationSeconds) }}</div>
                <div v-for="segment in workoutSegments(line)" :key="segment.position" class="diary-workout-segment">
                  {{ formatWorkoutSegment(line, segment) }}<WorkoutRecordBadges :events="segment.recordEvents" />
                </div>
              </div>
              <p v-if="workout.note" class="mobile-diary-note">{{ workout.note }}</p>
              <div class="diary-row-actions mobile-diary-actions action-group action-group--compact">
                <CompactAction icon="pi pi-pencil" :aria-label="$t('Edit workout')" @click="editWorkout(workout)" />
                <CompactAction icon="pi pi-trash" :aria-label="$t('Delete workout')" destructive :action="() => removeWorkout(workout)" :busyLabel="$t('Deleting…')" />
              </div>
            </div>
          </article>
          </section>
            <div v-if="total_workouts > 10" class="mobile-diary-pagination">
              <Button :label="$t('Previous')" class="p-button-sm p-button-text" :disabled="diary_page === 0" @click="loadDiaryPage({page: diary_page - 1})" />
              <span>{{ diary_page + 1 }} {{ $t('of') }} {{ Math.ceil(total_workouts / 10) }}</span>
              <Button :label="$t('Next')" class="p-button-sm p-button-text" :disabled="(diary_page + 1) * 10 >= total_workouts" @click="loadDiaryPage({page: diary_page + 1})" />
            </div>
          </div>
        </div>
      </TabPanel>
      <TabPanel :header="$t('Exercises')">
        <ExerciseCatalogTable v-if="opened_tabs.includes(1)" :title="$t('Exercises')" :exercises="strengthExercises" :loading="exercises_loading" :emptyMessage="$t('No exercises yet.')" :remove-action="removeExercise" @create="createExercise(ExerciseType.TRAINING)" @edit="editExercise" />
      </TabPanel>
      <TabPanel :header="$t('Cardio')">
        <ExerciseCatalogTable v-if="opened_tabs.includes(2)" :title="$t('Cardio')" :exercises="cardioExercises" :loading="exercises_loading" :emptyMessage="$t('No cardio exercises yet.')" :remove-action="removeExercise" @create="createExercise(ExerciseType.TRAINING, ExerciseTrackingMode.CARDIO)" @edit="editExercise" />
      </TabPanel>
      <TabPanel :header="$t('Warm-ups')">
        <DataTable v-if="opened_tabs.includes(3)" :tableStyle="{tableLayout: 'fixed'}" :value="warmUpExercises" :paginator="true" :rows="10" :loading="this.exercises_loading" responsiveLayout="scroll"
                   paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                   :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
          <template #header><div class="table-header">{{ $t('Warm-ups') }}<Button icon="pi pi-plus" :label="$t('New')" @click="createExercise(ExerciseType.WARM_UP)" /></div></template>
          <Column :header="$t('Name')"><template #body="exercise"><div class="exercise-name-picture"><ExercisePicture :src="exercise.data.imageUrl" :name="exercise.data.name" :description="exercise.data.description" /><div class="exercise-name-details"><strong>{{ exercise.data.name }}</strong><small class="exercise-mobile-details">{{ exercise.data.description }}</small><small class="exercise-mobile-details">{{ exercise.data.exerciseType === ExerciseType.STRETCHING ? $t('Time or breaths') : trackingModeLabel(exercise.data.trackingMode) }}</small></div></div></template></Column>
          <Column :header="$t('Mode')" headerClass="exercise-desktop-column" bodyClass="exercise-desktop-column" headerStyle="width: 110px"><template #body="exercise">{{ exercise.data.exerciseType === ExerciseType.STRETCHING ? $t('Time or breaths') : trackingModeLabel(exercise.data.trackingMode) }}</template></Column>
          <Column :header="$t('Description')" field="description" headerClass="exercise-desktop-column" bodyClass="exercise-desktop-column" />
          <Column headerStyle="width: 120px"><template #body="exercise"><div class="diary-row-actions action-group action-group--compact"><CompactAction icon="pi pi-pencil" :aria-label="$t('Edit warm-up')" @click="editExercise(exercise.data)" /><CompactAction icon="pi pi-trash" :aria-label="$t('Delete warm-up')" :action="() => removeExercise(exercise.data)" :busyLabel="$t('Deleting…')" destructive /></div></template></Column>
        </DataTable>
      </TabPanel>
      <TabPanel :header="$t('Stretching')">
        <template v-if="opened_tabs.includes(4)">
        <StretchingSetList v-if="!exercises_loading" :exercises="stretchingExercises" class="p-mb-4" />
        <DataTable :tableStyle="{tableLayout: 'fixed'}" :value="stretchingExercises" :paginator="true" :rows="10" :loading="this.exercises_loading" responsiveLayout="scroll"
                   paginatorTemplate="CurrentPageReport FirstPageLink PrevPageLink PageLinks NextPageLink LastPageLink RowsPerPageDropdown"
                   :currentPageReportTemplate="$t('{first} to {last} of {totalRecords}')">
          <template #header><div class="table-header">{{ $t('Stretching') }}<Button icon="pi pi-plus" :label="$t('New')" @click="createExercise(ExerciseType.STRETCHING)" /></div></template>
          <template #empty>{{ $t('No stretching exercises yet.') }}</template>
          <Column :header="$t('Name')">
            <template #body="exercise"><div class="stretching-details"><ExercisePicture :src="exercise.data.imageUrl" :name="exercise.data.name" :description="exercise.data.description" /><strong>{{ exercise.data.name }}</strong><small>{{ exercise.data.description }}</small></div></template>
          </Column>
          <Column headerStyle="width: 120px"><template #body="exercise"><div class="diary-row-actions action-group action-group--compact"><CompactAction icon="pi pi-pencil" :aria-label="$t('Edit stretching exercise')" @click="editExercise(exercise.data)" /><CompactAction icon="pi pi-trash" :aria-label="$t('Delete stretching exercise')" :action="() => removeExercise(exercise.data)" :busyLabel="$t('Deleting…')" destructive /></div></template></Column>
        </DataTable>
        </template>
      </TabPanel>
      <TabPanel :header="$t('Plan')"><WeeklyWorkoutPlan v-if="opened_tabs.includes(5)" :exercises="exercises" :exercisesReady="!exercises_loading && !exercises_error" :exercisesLoading="exercises_loading" /></TabPanel>
      <TabPanel :header="$t('Training balance')"><TrainingBalance v-if="opened_tabs.includes(6)" :active="active_tab === 6" :revision="balance_revision" /></TabPanel>
    </ScrollableTabView>

    <WorkoutForm v-if="display_workout_modal" :workout="selected_workout" @onSave="saveWorkout" @onClose="closeWorkoutModal" v-model:show="display_workout_modal" />

    <Dialog id="exercise-form" appendTo="body" :header="exercise_form.exerciseType === ExerciseType.TRAINING ? $t('Exercise') : exerciseTypeLabel(exercise_form.exerciseType)" v-model:visible="display_exercise_modal" :closeOnEscape="false" :closable="false" :modal="true" :style="{width: 'min(640px, 96vw)'}">
    <SaveFields :saving="exercise_saving">
      <br>
      <div class="p-fluid">
        <div class="p-field p-mb-4">
          <span class="p-float-label">
            <InputText id="exercise-name" v-model="exercise_form.name" maxlength="255" />
            <label for="exercise-name">{{ $t('Name') }}</label>
          </span>
          <span class="error">{{ exercise_errors.name }}</span>
        </div>
        <div class="p-field p-mb-4">
          <label id="exercise-mode-label" for="exercise-mode" class="p-d-block p-mb-2">{{ $t('Mode') }}</label>
          <InputText v-if="exercise_form.exerciseType === ExerciseType.STRETCHING" id="exercise-mode" value="Time or breaths" readonly />
          <Dropdown v-else aria-labelledby="exercise-mode-label" inputId="exercise-mode" v-model="exercise_form.trackingMode" :options="tracking_mode_options" optionLabel="label" optionValue="value" />
          <span class="error">{{ exercise_errors.trackingMode }}</span>
        </div>
        <div v-if="exercise_form.trackingMode !== ExerciseTrackingMode.CARDIO" class="p-field p-mb-4">
          <label id="exercise-estimated-seconds-label" for="exercise-estimated-seconds" class="p-d-block p-mb-2">{{ $t('Estimated time per set') }}</label>
          <Dropdown inputId="exercise-estimated-seconds" aria-labelledby="exercise-estimated-seconds-label" v-model="exercise_form.estimatedSecondsPerSet" :options="estimateOptions" optionLabel="label" optionValue="value" :placeholder="estimateOptions[0].label" :inputProps="{'aria-describedby': 'exercise-estimated-seconds-help'}" />
          <small id="exercise-estimated-seconds-help" class="p-d-block p-mt-2">{{ $t('Used to forecast active time in new workouts. Timed holds count down for the duration you enter.') }}</small>
        </div>
        <div v-if="exercise_form.exerciseType === ExerciseType.TRAINING && exercise_form.trackingMode && exercise_form.trackingMode !== ExerciseTrackingMode.CARDIO" class="p-field p-mb-4">
          <label id="exercise-primary-muscle-groups-label" for="exercise-primary-muscle-groups" class="p-d-block p-mb-2">{{ $t('Primary muscle groups') }}</label>
          <MultiSelect aria-labelledby="exercise-primary-muscle-groups-label" aria-describedby="exercise-primary-muscle-groups-error" inputId="exercise-primary-muscle-groups" v-model="exercise_form.primaryMuscleGroups" :options="availablePrimaryMuscleGroupOptions" optionLabel="label" optionValue="value" :placeholder="$t('Choose primary groups')" :maxSelectedLabels="2" selectedItemsLabel="{0} primary groups selected" />
          <span id="exercise-primary-muscle-groups-error" class="error" role="alert">{{ exercise_errors.primaryMuscleGroups }}</span>
          <label id="exercise-secondary-muscle-groups-label" for="exercise-secondary-muscle-groups" class="p-d-block p-mb-2 p-mt-3">{{ $t('Secondary muscle groups') }}</label>
          <MultiSelect aria-labelledby="exercise-secondary-muscle-groups-label" inputId="exercise-secondary-muscle-groups" v-model="exercise_form.secondaryMuscleGroups" :options="availableSecondaryMuscleGroupOptions" optionLabel="label" optionValue="value" :placeholder="$t('Choose secondary groups')" :maxSelectedLabels="2" selectedItemsLabel="{0} secondary groups selected" />
          <small class="exercise-muscle-group-help">{{ $t('Primary assignments receive 1 equivalent set; secondary assignments receive 0.5. These are accounting weights, not measured muscle intensity. Changing assignments updates historical training balance.') }}</small>
        </div>
        <div class="p-field p-mb-4">
          <label for="exercise-description" class="p-d-block p-mb-2">{{ $t('Description') }}</label>
          <textarea id="exercise-description" v-model="exercise_form.description" rows="4" class="p-inputtext p-component workout-textarea" maxlength="500"></textarea>
          <span class="error">{{ exercise_errors.description }}</span>
        </div>
        <div class="p-field p-mb-4">
          <label for="exercise-picture-file" class="p-d-block p-mb-2">{{ $t('Picture') }}</label>
          <div class="exercise-picture-editor">
            <ExercisePicture v-if="!exercise_picture_remove && (exercise_picture_preview || exercise_form.imageUrl)" :src="exercise_picture_preview || exercise_form.imageUrl" :name="exercise_form.name" :description="exercise_form.description" />
            <span v-else>{{ exercise_picture_remove ? $t('Custom picture will be removed on Save.') : $t('No picture') }}</span>
            <input id="exercise-picture-file" ref="exercise_picture_input" type="file" accept="image/jpeg,image/png" :disabled="exercise_saving" @change="selectExercisePicture" />
            <Button v-if="!exercise_picture_remove && (exercise_form.hasCustomImage || exercise_picture_file)" :label="$t('Remove picture')" class="p-button-text p-button-danger" :disabled="exercise_saving" @click="removeExercisePicture" />
          </div>
          <small>{{ $t('JPEG or PNG, up to 10 MB and 40 megapixels. Removing a custom picture restores the built-in illustration when available.') }}</small>
          <div v-show="exercise_picture_error" class="error" role="alert">{{ exercise_picture_error }}</div>
        </div>
      </div>
      </SaveFields>
    <template #footer>
        <div class="action-group"><Button :label="(exercise_saving) ? $t('Saving…') : $t('Save')" icon="pi pi-check" :loading="exercise_saving" @click="saveExercise" :aria-busy="exercise_saving" :disabled="exercise_saving" />
        <Button :label="$t('Cancel')" icon="pi pi-times" :disabled="exercise_saving" @click="closeExerciseModal" class="p-button-secondary" />
      </div></template>
    </Dialog>
  </div>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import GuidedWorkoutResume from './GuidedWorkoutResume.vue';
import TrainingBalance from './TrainingBalance.vue';
import WorkoutTiming from './WorkoutTiming.vue';
import {saunaSummary} from '../model/Workout';
import Tag from 'primevue/tag';
import ScrollableTabView from './ScrollableTabView.vue';
import WeeklyWorkoutPlan from './WorkoutPlan.vue';
import ExercisePicture from './ExercisePicture.vue';
import ExerciseCatalogTable from './ExerciseCatalogTable.vue';
import StretchingSetList from './StretchingSetList.vue';
import workoutService from '../services/WorkoutService';
import exerciseService from '../services/WorkoutExerciseService';
import WorkoutForm from "@/components/WorkoutForm.vue";
import WorkoutExercise, { ExerciseTrackingMode, ExerciseType, exerciseTypeLabel, trackingModeLabel, primaryMuscleGroupOptions, defaultSetEstimateSeconds, setEstimatePresets } from "@/model/WorkoutExercise";
import WorkoutRecordBadges from "@/components/WorkoutRecordBadges.vue";
import WorkoutAssessment from './WorkoutAssessment.vue';

export default {
  components: {WorkoutAssessment, GuidedWorkoutResume, TrainingBalance, ScrollableTabView, WorkoutTiming, WeeklyWorkoutPlan, StretchingSetList, WorkoutForm, WorkoutRecordBadges, ExercisePicture, ExerciseCatalogTable, Tag},
  data() {
    return {
      active_tab: workoutTabIndex(this.$route.query.tab),
      opened_tabs: [workoutTabIndex(this.$route.query.tab)],
      balance_revision: 0,
      primaryMuscleGroupOptions,
      mobile_diary: window.matchMedia('(max-width: 575px)').matches,
      ExerciseType,
      ExerciseTrackingMode,
      tracking_mode_options: [
        {get label() { return i18nText('Reps'); }, value: ExerciseTrackingMode.REPS},
        {get label() { return i18nText('Seconds'); }, value: ExerciseTrackingMode.SECONDS},
        {get label() { return i18nText('Cardio'); }, value: ExerciseTrackingMode.CARDIO}
      ],
      workouts: [],
      diary_page: 0,
      diary_request: 0,
      total_workouts: 0,
      expanded_mobile_workout_id: null,
      exercises: [],
      diary_loading: false,
      diary_error: null,
      exercises_error: '',
      exercises_loading: false,
      exercise_saving: false,
      display_workout_modal: false,
      display_exercise_modal: false,
      selected_workout: null,
      exercise_form: buildEmptyExerciseForm(),
      exercise_picture_file: null,
      exercise_picture_preview: null,
      exercise_picture_remove: false,
      exercise_picture_error: '',
      exercise_errors: {}
    }
  },
  async created() {
    window.addEventListener('timed-workout-saved', this.refreshTimedWorkout);
    this.diary_media = window.matchMedia('(max-width: 575px)');
    this.diary_media.addEventListener('change', this.updateDiaryLayout);
    await Promise.all([this.active_tab === 0 ? this.openDiary() : Promise.resolve(), this.loadExercises()]);
  },
  mounted() { this.scrollSelectedTab(); },
  watch: {
    active_tab(value) {
      if (!this.opened_tabs.includes(value)) { this.opened_tabs.push(value); if (value === 0 && !window.history.state?.savedWorkout) this.loadDiaryPage({page: 0}); }
      const tab = workoutTabNames[value];
      if (this.$route.name === 'WorkoutDiary' && this.$route.query.tab !== tab) this.$router.push({query: {...this.$route.query, tab}});
      this.scrollSelectedTab();
    },
    $route(route) {
      if (route.name !== 'WorkoutDiary') return;
      this.active_tab = workoutTabIndex(route.query.tab);
      if (this.active_tab === 0 && window.history.state?.savedWorkout) this.openDiary();
    }
  },
  beforeUnmount() { this.diary_media.removeEventListener('change', this.updateDiaryLayout); window.removeEventListener('timed-workout-saved', this.refreshTimedWorkout); this.clearPictureDraft(); },
  computed: {
    estimateOptions() {
      const duration = seconds => this.formatDuration(seconds).replace(/^0/, '');
      const defaultTime = duration(defaultSetEstimateSeconds(this.exercise_form.exerciseType));
      return [{label: i18nText('Default ({0})', defaultTime), value: null}, ...setEstimatePresets.map(value => ({label: duration(value), value}))];
    },
    strengthExercises() {
      return this.exercises.filter(exercise => exercise.exerciseType === ExerciseType.TRAINING && exercise.trackingMode !== ExerciseTrackingMode.CARDIO);
    },
    cardioExercises() {
      return this.exercises.filter(exercise => exercise.exerciseType === ExerciseType.TRAINING && exercise.trackingMode === ExerciseTrackingMode.CARDIO);
    },
    stretchingExercises() {
      return this.exercises.filter(exercise => exercise.exerciseType === ExerciseType.STRETCHING);
    },
    warmUpExercises() {
      return this.exercises.filter(exercise => exercise.exerciseType === ExerciseType.WARM_UP);
    },
    availablePrimaryMuscleGroupOptions() { return primaryMuscleGroupOptions.filter(option => !this.exercise_form.secondaryMuscleGroups.includes(option.value)); },
    availableSecondaryMuscleGroupOptions() { return primaryMuscleGroupOptions.filter(option => !this.exercise_form.primaryMuscleGroups.includes(option.value)); }
  },
  methods: {
    scrollSelectedTab() {
      this.$nextTick(() => {
        const tabs = this.$refs.workout_tabs;
        // Navigation can unmount the diary before this queued scroll runs.
        if (!tabs) return;
        tabs.$el.querySelector('[role="tab"][aria-selected="true"]').scrollIntoView({block: 'nearest', inline: 'nearest'});
        if (this.active_tab === 6) { tabs.$refs.content.scrollLeft = tabs.$refs.content.scrollWidth; tabs.updateButtonState(); }
      });
    },
    saunaSummary,
    exerciseImage(id) { return this.exercises.find(exercise => exercise.id === id)?.imageUrl; },
    clearPictureDraft() {
      if (this.exercise_picture_preview) URL.revokeObjectURL(this.exercise_picture_preview);
      this.exercise_picture_file = null;
      this.exercise_picture_preview = null;
      this.exercise_picture_remove = false;
      this.exercise_picture_error = '';
    },
    selectExercisePicture(event) {
      const file = event.target.files[0];
      if (!file) return;
      if (!['image/jpeg', 'image/png'].includes(file.type) || file.size > 10 * 1024 * 1024) {
        this.exercise_picture_error = i18nText('Choose a JPEG or PNG picture up to 10 MB');
        event.target.value = '';
        return;
      }
      this.clearPictureDraft();
      this.exercise_picture_file = file;
      this.exercise_picture_preview = URL.createObjectURL(file);
    },
    removeExercisePicture() {
      this.clearPictureDraft();
      this.$refs.exercise_picture_input.value = '';
      this.exercise_picture_remove = true;
    },
    trackingModeLabel,
    exerciseTypeLabel,
    mobileWorkoutTitle(workout) {
      return (workout.lines.find(line => line.exerciseType === ExerciseType.TRAINING) || workout.lines[0])?.exerciseName || workout.summary();
    },
    toggleMobileWorkout(workoutId) {
      this.expanded_mobile_workout_id = this.expanded_mobile_workout_id === workoutId ? null : workoutId;
    },
    workoutSegments(line) {
      return line.trackingMode === ExerciseTrackingMode.CARDIO ? line.intervals : line.sets;
    },
    formatDuration(seconds) {
      return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
    },
    formatElapsed(seconds) {
      return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60].map(value => String(value).padStart(2, '0')).join(':');
    },
    formatWorkoutSegment(line, segment) {
      if (segment.skipped) return i18nText('Skipped · no time recorded');
      if (line.exerciseType === ExerciseType.STRETCHING) {
        return line.stretchingUnit === 'BREATHS' ? `${segment.breaths} ${segment.breaths === 1 ? 'breath' : 'breaths'}` : this.formatDuration(segment.durationSeconds);
      }
      if (line.trackingMode === ExerciseTrackingMode.REPS) {
        return `${segment.weight ?? 0} kg × ${segment.repetitions} reps`;
      }
      if (line.trackingMode === ExerciseTrackingMode.SECONDS) {
        return `${segment.weight ?? 0} kg × ${this.formatDuration(segment.durationSeconds)}`;
      }
      const details = [this.formatDuration(segment.durationSeconds)];
      if (segment.distanceKm !== null) details.push(`${segment.distanceKm} km`);
      if (segment.speedKph !== null) details.push(`${segment.speedKph} km/h`);
      if (segment.cadenceRpm !== null) details.push(`${segment.cadenceRpm} RPM`);
      if (segment.inclinePercent !== null) details.push(`${segment.inclinePercent}% incline`);
      if (segment.resistanceLevel !== null) details.push(`resistance ${segment.resistanceLevel}`);
      return details.join(' · ');
    },
    emptyExerciseForm() {
      return buildEmptyExerciseForm();
    },
    updateDiaryLayout(event) { this.mobile_diary = event.matches; },
    refreshTimedWorkout(event) { this.saveWorkout(null, event.detail?.created); },
    openDiary() { return this.loadDiaryPage({page: 0, savedWorkout: window.history.state?.savedWorkout}); },
    async loadDiaryPage({page, savedWorkout}) {
      const request = ++this.diary_request;
      this.diary_loading = true;
      this.diary_error = null;
      try {
        const data = await workoutService.get_diary(page, 10, savedWorkout?.date);
        if (request !== this.diary_request) return;
        if (page > 0 && data.items.length === 0) return await this.loadDiaryPage({page: Math.max(0, data.totalPages - 1)});
        this.workouts = data.items;
        this.diary_page = data.page;
        this.total_workouts = data.totalElements;
        this.expanded_mobile_workout_id = savedWorkout?.id ?? null;
      } catch (e) {
        if (request === this.diary_request) this.diary_error = {message: e.message, page, savedWorkout};
        return;
      } finally {
        if (request === this.diary_request) this.diary_loading = false;
      }
      if (savedWorkout) {
        await this.$nextTick();
        this.$el.querySelector(`#diary-workout-${savedWorkout.id}`)?.scrollIntoView({block: 'start'});
      }
    },
    async loadExercises() {
      this.exercises_loading = true;
      this.exercises_error = '';
      try {
        this.exercises = await exerciseService.get_all();
      } catch (e) {
        this.exercises_error = e.message;
      } finally {
        this.exercises_loading = false;
      }
    },
    createWorkout() {
      this.selected_workout = null;
      this.display_workout_modal = true;
    },
    editWorkout(workout) {
      this.selected_workout = workout;
      this.display_workout_modal = true;
    },
    async saveWorkout(workout, created) {
      this.balance_revision++;
      if (!created && this.opened_tabs.includes(0)) await this.loadDiaryPage({page: this.diary_page});
    },
    closeWorkoutModal() {
      this.display_workout_modal = false;
      this.selected_workout = null;
    },
    async removeWorkout(workout) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) return;
      try {
        await workoutService.delete(workout);
        this.balance_revision++;
        this.$toast.add({severity: 'success', summary: i18nText('Workout deleted'), life: 3000});
      } catch (error) {
        this.handleError(error);
        return;
      }
      await this.loadDiaryPage({page: this.diary_page});
    },
    createExercise(exerciseType, trackingMode = null) {
      this.clearPictureDraft();
      this.exercise_form = {...this.emptyExerciseForm(), exerciseType, trackingMode: trackingMode || (exerciseType === ExerciseType.STRETCHING ? ExerciseTrackingMode.SECONDS : null)};
      this.exercise_errors = {};
      this.display_exercise_modal = true;
    },
    editExercise(exercise) {
      this.clearPictureDraft();
      this.exercise_form = new WorkoutExercise(exercise).toObject();
      if (!setEstimatePresets.includes(this.exercise_form.estimatedSecondsPerSet)) this.exercise_form.estimatedSecondsPerSet = null;
      this.exercise_form.primaryMuscleGroups = this.exercise_form.muscleGroups.filter(item => item.role === 'PRIMARY').map(item => item.muscleGroup);
      this.exercise_form.secondaryMuscleGroups = this.exercise_form.muscleGroups.filter(item => item.role === 'SECONDARY').map(item => item.muscleGroup);
      this.exercise_errors = {};
      this.display_exercise_modal = true;
    },
    validateExerciseForm() {
      const errors = {};
      if (!this.exercise_form.name.trim()) {
        errors.name = i18nText('Name is required');
      }
      if (!this.exercise_form.trackingMode) {
        errors.trackingMode = i18nText('Mode is required');
      }
      if (this.exercise_form.exerciseType === ExerciseType.TRAINING && this.exercise_form.trackingMode && this.exercise_form.trackingMode !== ExerciseTrackingMode.CARDIO && this.exercise_form.primaryMuscleGroups.length === 0) errors.primaryMuscleGroups = i18nText('At least one primary muscle group is required');
      if (!this.exercise_form.description.trim()) {
        errors.description = i18nText('Description is required');
      }
      this.exercise_errors = errors;
      const invalidField = [['name', 'exercise-name'], ['trackingMode', 'exercise-mode'], ['primaryMuscleGroups', 'exercise-primary-muscle-groups'], ['description', 'exercise-description']].find(([key]) => errors[key]);
      if (invalidField) this.$nextTick(() => {
        const input = document.getElementById(invalidField[1]);
        input.focus();
        input.scrollIntoView({block: 'center'});
      });
      return Object.keys(errors).length === 0;
    },
    async saveExercise() {
      if (this.exercise_saving) return;
      if (!this.validateExerciseForm()) {
        return;
      }
      this.exercise_saving = true;
      try {
        const saved = await exerciseService.save(new WorkoutExercise(this.exercise_form).toObject());
        this.exercise_form = saved.toObject();
        try {
          if (this.exercise_picture_file) await exerciseService.uploadImage(saved.id, this.exercise_picture_file);
          else if (this.exercise_picture_remove) await exerciseService.removeImage(saved.id);
        } catch (e) {
          this.exercise_picture_error = i18nText('Exercise saved, but the picture could not be updated. Try Save again. {0}', e.message);
          return;
        }
        this.balance_revision++;
        this.$toast.add({severity: 'success', summary: i18nText('Exercise saved'), life: 3000});
        this.closeExerciseModal();
      } catch (e) {
        this.handleError(e);
      } finally {
        this.exercise_saving = false;
        await this.loadExercises();
      }
    },
    async removeExercise(exercise) {
      if (!confirm(i18nText('Are you sure you want to delete this?'))) {
        return;
      }
      await exerciseService.delete(exercise)
          .then(() => {
            this.$toast.add({severity:'success', summary: i18nText('Exercise deleted'), life: 3000});
          })
          .catch(e => {
            this.handleError(e);
          });
      await this.loadExercises();
      this.balance_revision++;
    },
    closeExerciseModal() {
      this.clearPictureDraft();
      this.display_exercise_modal = false;
      this.exercise_form = this.emptyExerciseForm();
      this.exercise_errors = {};
    },
    handleError(e) {
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e.message || e, life: 4000});
    }
  }
}

const workoutTabNames = ['diary', 'exercises', 'cardio', 'warm-ups', 'stretching', 'plan', 'training-balance'];
function workoutTabIndex(tab) { const index = workoutTabNames.indexOf(tab); return index < 0 ? 0 : index; }

function buildEmptyExerciseForm() {
  return {
    id: null,
    name: '',
    description: '',
    trackingMode: null,
    estimatedSecondsPerSet: null,
    exerciseType: ExerciseType.TRAINING,
    primaryMuscleGroup: null,
    muscleGroups: [],
    primaryMuscleGroups: [],
    secondaryMuscleGroups: []
  };
}
</script>

<style scoped>
.diary-day-session .diary-row-actions { justify-content: flex-start; margin-top: .5rem; }
.diary-day-session { min-width: 0; overflow-wrap: anywhere; }
.diary-day-session + .diary-day-session { border-top: 1px solid #d6d6d6; margin-top: 1rem; padding-top: 1rem; }
.mobile-diary-day { margin-bottom: 1rem; min-width: 0; }

.exercise-picture-editor { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.exercise-name-picture { display: flex; align-items: center; gap: .5rem; flex-wrap: wrap; }
.exercise-name-details { min-width: 0; overflow-wrap: anywhere; }
.exercise-mobile-details { display: none; }
@media (max-width: 640px) {
  :deep(.exercise-desktop-column) { display: none; }
  .exercise-mobile-details { display: block; margin-top: .4rem; }
}
.exercise-picture-editor input { max-width: 100%; min-width: 0; }

.stretching-details {
  display: grid;
  gap: 0.4rem;
  overflow-wrap: anywhere;
}
.workout-type-label {
  color: #64748b;
  font-size: 0.8rem;
  margin-left: 0.5rem;
}
.workout-textarea {
  width: 100%;
  resize: vertical;
}
.exercise-muscle-group-help { display: block; margin-top: .35rem; line-height: 1.4; }
.diary-exercise-heading { display: flex; align-items: center; }
.diary-exercise-heading-text { min-width: 0; overflow-wrap: anywhere; }
.diary-exercise-time { margin: .2rem 0 .2rem 3.25rem; color: #59636e; font-variant-numeric: tabular-nums; }
.diary-workout-line + .diary-workout-line {
  margin-top: 0.5rem;
}
.diary-workout-segment {
  color: #475569;
  font-size: 0.85rem;
}
.diary-mobile {
  display: none;
}
@media (max-width: 575px) {
  .diary-desktop {
    display: none;
  }
  .diary-mobile {
    display: block;
  }
  .mobile-diary-message {
    color: #475569;
    padding: 1rem 0;
  }
  .mobile-diary-workout {
    border-bottom: 1px solid #dee2e6;
  }
  .mobile-diary-summary {
    align-items: center;
    background: none;
    border: 0;
    color: inherit;
    cursor: pointer;
    display: flex;
    font: inherit;
    justify-content: space-between;
    padding: 0.8rem 0;
    text-align: left;
    width: 100%;
  }
  .mobile-diary-summary strong,
  .mobile-diary-date {
    display: block;
  }
  .mobile-diary-date {
    color: #64748b;
    font-size: 0.85rem;
    margin-top: 0.15rem;
  }
  .mobile-diary-details {
    padding: 0 0 0.85rem;
  }

  .mobile-diary-note {
    margin: 0.75rem 0;
    white-space: pre-wrap;
  }
  .mobile-diary-actions {
    justify-content: flex-start;
    margin-top: 0.75rem;
  }
  .mobile-diary-pagination {
    align-items: center;
    display: flex;
    justify-content: space-between;
    padding-top: 0.75rem;
  }
}
</style>
