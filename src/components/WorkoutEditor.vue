<template>
  <Dialog :header="$t('New workout')" appendTo="body" v-model:visible="starterVisible" :closeOnEscape="!starterSourceOverlayOpen" :modal="true" :style="{width: 'min(520px, 96vw)'}" @after-hide="starterHidden">
    <WorkoutSourcePicker idPrefix="workout-start" @overlay-change="starterSourceOverlays[$event.kind] = $event.visible" :modelValue="selectedWorkoutSource" :previousOptions="previousSourceOptions" :plannedOptions="plannedSourceOptions" :previousLoading="previousLoading" :plannedLoading="planLoading" :previousError="previousError" :plannedError="planError" @update:modelValue="chooseWorkoutSource" @retry="retryWorkoutSource" />
    <template #footer><div class="action-group"><Button :label="$t('Continue')" icon="pi pi-arrow-right" @click="continueStarter" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="starterVisible = false" /></div></template>
  </Dialog>
  <Dialog id="workout-form" appendTo="body" :header="planning ? $t('Planned workout') : $t('Workout')" v-model:visible="display_modal" :closeOnEscape="guided_edit && !handing_off && !saving && !groupRemoval && !stretchingPicker && !editorOverlayOpen && !editorPictureOpen" :closable="guided_edit && !handing_off && !saving" @update:visible="!$event && guided_edit && close_modal()" :modal="true" :style="{width: 'min(960px, 96vw)'}">
    <SaveFields :saving="saving || handing_off">
    <WorkoutForecast v-if="newManualWorkout && !timerDraft && (workout_form.lines.length || workout_form.saunaSession)" :seconds="estimateSeconds" before>
      <Button :label="$t('Start guided workout')" icon="pi pi-play" :disabled="saving || !!timerState.draft || !!guidedWorkoutState.draft" @click="startGuided" />
    </WorkoutForecast>
    <br v-else>
    <div class="p-fluid">
      <div v-if="!planning && !fixed_date" class="p-field p-mb-4">
        <span class="p-float-label">
          <Calendar inputId="workout-date" :inputProps="validationAttrs(workout_errors.workoutDate, 'workout-date-error')" :disabled="!!timerDraft" v-model="workout_form.workoutDate" dateFormat="dd/mm/yy" appendTo="body" :maxDate="max_date" />
          <label for="workout-date">{{ $t('Date') }}</label>
        </span>
        <span v-if="workout_errors.workoutDate" id="workout-date-error" class="error" data-workout-error data-error-target="workout-date">{{ workout_errors.workoutDate }}</span>
      </div>
      <div v-if="planning" class="p-field p-mb-4">
        <label for="planned-session-name" class="p-d-block p-mb-2">{{ $t('Session name (optional)') }}</label>
        <input id="planned-session-name" v-model="workout_form.plannedSessionName" maxlength="100" class="p-inputtext p-component" />
      </div>
      <div class="workout-sauna-toggle p-mb-3">
        <Checkbox inputId="workout-sauna-session" v-model="workout_form.saunaSession" :binary="true" @change="toggleSauna" />
        <label for="workout-sauna-session">{{ $t('Sauna session') }}</label>
      </div>
      <SaunaRoundsEditor :invalidRoundIndex="invalidSaunaRound" :validationError="workout_errors.saunaRoundsMinutes" errorId="workout-sauna-error" v-if="workout_form.saunaSession" idPrefix="workout-sauna-round" v-model="workout_form.saunaRoundsMinutes" :plannedRounds="planning ? null : workout_form.plannedSaunaRoundsMinutes" />
      <p v-if="workout_errors.saunaRoundsMinutes && invalidSaunaRound < 0" id="workout-sauna-error" tabindex="-1" role="alert" class="error" data-workout-error data-error-target="workout-sauna-error">{{ workout_errors.saunaRoundsMinutes }}</p>
      <div v-if="planning" class="p-field p-mb-4">
        <label for="planned-preload-workout" class="p-d-block p-mb-2">{{ $t('Use completed workout') }}</label>
        <Dropdown inputId="planned-preload-workout" :aria-label="$t('Use completed workout')" v-model="selected_preload_workout_id" :options="preload_options" optionLabel="label" optionValue="id" :placeholder="$t('Select a workout')" class="workout-preload" :disabled="planningPreloadsLoading || !!planningPreloadsError || !preload_options.length" @change="preloadWorkout">
          <template #option="{option}"><span class="workout-preload-option">{{ option.label }}</span></template>
        </Dropdown>
        <p v-if="planningPreloadsLoading" role="status">{{ $t('Loading completed workouts…') }}</p>
        <p v-else-if="planningPreloadsError" role="alert" class="error">{{ planningPreloadsError }} <Button :label="$t('Retry')" class="p-button-text" @click="loadPlanningPreloads" /></p>
        <p v-else-if="!preload_options.length">{{ $t('No completed workouts yet.') }}</p>
      </div>
      <p v-if="pendingGuidedSets" role="status">{{ $t('Review unfinished planned sets before saving.') }}</p>
      <section v-if="guided_edit && !guided_review" :aria-label="$t('Recorded workout timing')" class="p-mb-4"><strong>{{ $t('Recorded workout timing') }}</strong><p>{{ $t('Phase totals remain unchanged while editing exercise content.') }}</p><ul><li v-for="phase in durationPhases" :key="phase.key">{{ phase.label }}: {{ workout_form[phase.key] ?? 0 }} min</li><li>{{ $t('Total:') }} {{ sessionDuration ?? 0 }} min</li></ul></section>
      <WorkoutPhaseTimers v-if="!planning && !guided_edit" :draft="timerDraft" @start="startTimer" @stop="stopTimer" />
      <p v-if="timerError && !guided_edit" class="error" role="alert">{{ timerError }}</p>
      <p v-if="legacyTiming && !guided_edit" class="p-mb-3">{{ $t('Earlier training time may include cardio. New cardio time is recorded separately.') }}</p>
      <section v-if="!planning && (!guided_edit || guided_review)" :aria-label="$t('Workout timing')" class="p-mb-4">
        <div class="p-grid">
          <div class="p-col-12 p-md-6 p-field">
            <label for="workout-start-time">{{ $t('Start time (optional)') }}</label>
            <Calendar :pt="timingCalendarPassThrough" inputId="workout-start-time" @show="editorOverlays.startTime = true" @hide="editorOverlays.startTime = false" :disabled="timerRunning" v-model="workout_form.startTime" appendTo="body" :timeOnly="true" hourFormat="24" showButtonBar />
          </div>
          <div class="p-col-12 p-md-6 p-field">
            <label for="workout-duration">{{ $t('Duration (min)') }}{{ workout_form.breakdown ? '' : $t(' (optional)') }}</label>
            <InputNumber inputId="workout-duration" :inputProps="validationAttrs(!invalidDurationPhase && workout_errors.durationMinutes, 'workout-duration-error')" :modelValue="sessionDuration" @update:modelValue="workout_form.durationMinutes = $event; workout_errors.durationMinutes = null" :readonly="workout_form.breakdown" :min="1" :useGrouping="false" />
            <span v-if="workout_errors.durationMinutes && !invalidDurationPhase" id="workout-duration-error" class="error" role="alert" data-workout-error :data-error-target="durationErrorTarget">{{ workout_errors.durationMinutes }}</span>
          </div>
        </div>
        <div v-if="endTimeAvailable" class="p-field p-mb-3">
          <label for="workout-end-time">{{ $t('End time') }}</label>
          <Calendar :pt="timingCalendarPassThrough" inputId="workout-end-time" @show="editorOverlays.endTime = true" @hide="editorOverlays.endTime = false" :modelValue="effectiveEndTime" :inputProps="endTimeInputProps()" :disabled="timerRunning" appendTo="body" dateFormat="dd/mm/yy" :showTime="true" hourFormat="24" showButtonBar @update:modelValue="setEndTime" />
          <small id="workout-end-time-help">{{ $t('Calculated from the start time and duration by default. It must be at least the full duration after the start.') }}</small>
          <span v-if="workout_errors.endTime" id="workout-end-time-error" class="error" role="alert" data-workout-error data-error-target="workout-end-time">{{ workout_errors.endTime }}</span>
        </div>
        <div v-if="!guided_review" class="workout-breakdown-toggle">
          <Checkbox inputId="workout-breakdown" :disabled="!!timerDraft" v-model="workout_form.breakdown" :binary="true" @change="toggleDurationBreakdown" />
          <label for="workout-breakdown">{{ $t('Break down duration') }}</label>
        </div>
        <template v-if="workout_form.breakdown">
          <p class="p-mt-2 p-mb-2">{{ $t('Include rest in each phase. Enter zero for phases you skipped.') }}</p>
          <div class="p-grid">
            <div v-for="phase in durationPhases" :key="phase.key" class="p-col-12 p-md-3 p-field">
              <label :for="`workout-${phase.key}`">{{ phase.label }} {{ $t('(min)') }}</label>
              <InputNumber :inputId="`workout-${phase.key}`" :inputProps="validationAttrs(durationErrorTarget === `workout-${phase.key}` && workout_errors.durationMinutes, 'workout-duration-error')" :disabled="timerRunning" :modelValue="workout_form[phase.key]" @update:modelValue="changePhaseMinutes(phase.key, $event)" :min="0" :useGrouping="false" />
              <span v-if="workout_errors.durationMinutes && invalidDurationPhase === phase.key" id="workout-duration-error" class="error" role="alert" data-workout-error :data-error-target="`workout-${phase.key}`">{{ workout_errors.durationMinutes }}</span>
            </div>
          </div>
        </template>
      </section>
      <div class="p-field p-mb-4">
        <label for="workout-editor-note" class="p-d-block p-mb-2">{{ $t('Note') }}</label>
        <textarea id="workout-editor-note" v-bind="validationAttrs(workout_errors.note, 'workout-note-error')" v-model="workout_form.note" rows="3" class="p-inputtext p-component workout-textarea" maxlength="500"></textarea>
        <span v-if="workout_errors.note" id="workout-note-error" class="error" data-workout-error data-error-target="workout-editor-note">{{ workout_errors.note }}</span>
      </div>

      <div class="superset-controls">
        <Button :label="$t('Group as superset')" icon="pi pi-link" class="p-button-outlined" :disabled="selectedSupersetLines.length < 2 || !selectedSupersetIsContiguous || !selectedSupersetCountsMatch" @click="groupSelectedAsSuperset" />
        <span v-if="selectedSupersetLines.length >= 2 && !selectedSupersetCountsMatch" class="error" role="alert">{{ $t('Selected exercises need the same number of sets or intervals.') }}</span>
        <span v-if="selectedSupersetLines.length >= 2 && !selectedSupersetIsContiguous" class="error" role="alert">{{ $t('Move selected exercises together before grouping.') }}</span>
      </div>
      <section v-for="group in exerciseGroups" :key="group.key" class="workout-exercise-group" :class="{'workout-exercise-group--primary': group.primary, 'workout-exercise-group--superset': group.categoryKey === null}" :aria-labelledby="`workout-exercise-group-${group.key}-heading`">
        <div class="workout-phase-header">
          <h3 :id="`workout-exercise-group-${group.key}-heading`" class="workout-exercise-group-heading" :aria-label="group.label">
            <button type="button" :id="`workout-phase-toggle-${group.key}`" class="workout-exercise-group-toggle p-link" :aria-expanded="!collapsedExerciseGroups[group.collapseKey]" :aria-controls="`workout-exercise-group-${group.key}`" :aria-label="`${collapsedExerciseGroups[group.collapseKey] ? 'Expand' : 'Collapse'} ${group.label}, ${group.count ?? group.lines.length} ${(group.count ?? group.lines.length) === 1 ? group.countSingular : group.countPlural}`" @click="toggleExerciseGroup(group.collapseKey)">
              <span class="workout-exercise-group-identity">
                <i :class="group.icon" class="workout-exercise-group-icon" aria-hidden="true"></i>
                <span class="workout-exercise-group-label"><small v-if="group.primary && !group.parent">{{ $t('Training') }}</small><strong>{{ group.label }}</strong></span>
              </span>
              <span class="workout-exercise-group-count">{{ group.count ?? group.lines.length }}</span>
              <i :class="collapsedExerciseGroups[group.collapseKey] ? 'pi pi-chevron-right' : 'pi pi-chevron-down'" class="workout-exercise-group-chevron" aria-hidden="true"></i>
            </button>
          </h3>
          <CompactAction v-if="!planning && group.key === group.categoryKey && (group.count ?? group.lines.length)" :id="`workout-remove-${group.key}`" icon="pi pi-trash" :aria-label="$t('Remove all from {0}', group.label)" :tooltip="$t('Remove all')" destructive @click="requestGroupRemoval(group)" />
        </div>
        <div v-show="!collapsedExerciseGroups[group.collapseKey]" :id="`workout-exercise-group-${group.key}`" class="workout-exercise-group-lines">
          <template v-for="renderGroup in (group.parent ? group.children : [group])" :key="renderGroup.key">
            <component :is="group.parent ? 'section' : 'div'" class="workout-exercise-subgroup" :class="{'workout-exercise-subgroup--superset': renderGroup.categoryKey === null}" :aria-labelledby="group.parent ? `workout-exercise-group-${renderGroup.key}-heading` : undefined">
              <div v-if="group.parent" class="workout-subgroup-header">
                <h4 :id="`workout-exercise-group-${renderGroup.key}-heading`" class="workout-exercise-subgroup-heading" :aria-label="renderGroup.label">
                  <button type="button" class="workout-exercise-subgroup-toggle p-link" :aria-expanded="!collapsedExerciseGroups[renderGroup.collapseKey]" :aria-controls="`workout-exercise-group-${renderGroup.key}`" :aria-label="`${collapsedExerciseGroups[renderGroup.collapseKey] ? 'Expand' : 'Collapse'} ${renderGroup.label}, ${renderGroup.lines.length} ${renderGroup.lines.length === 1 ? renderGroup.countSingular : renderGroup.countPlural}`" @click="toggleExerciseGroup(renderGroup.collapseKey)">
                    <span class="workout-exercise-group-identity"><i :class="renderGroup.icon" class="workout-exercise-subgroup-icon" aria-hidden="true"></i><strong>{{ renderGroup.label }}</strong></span>
                    <span class="workout-exercise-subgroup-count">{{ renderGroup.lines.length }}</span>
                    <i :class="collapsedExerciseGroups[renderGroup.collapseKey] ? 'pi pi-chevron-right' : 'pi pi-chevron-down'" class="workout-exercise-group-chevron" aria-hidden="true"></i>
                  </button>
                </h4>
                <CompactAction v-if="guided_edit && renderGroup.categoryKey === null" :id="`workout-remove-${renderGroup.key}`" icon="pi pi-trash" :aria-label="$t('Remove superset')" destructive @click="requestGroupRemoval(renderGroup, group)" />
              </div>
            <div v-show="!group.parent || !collapsedExerciseGroups[renderGroup.collapseKey]" :id="`workout-exercise-group-${renderGroup.key}`" class="workout-exercise-subgroup-lines">
      <div v-for="({line, lineIndex}, groupIndex) in renderGroup.lines" :key="line.localId" class="workout-line-card p-mb-4">
        <p v-if="line.supersetGroupId" class="superset-label"><i class="pi pi-link" aria-hidden="true"></i> {{ $t('Superset') }} <span>{{ supersetRoundCount(line.supersetGroupId) }} {{ supersetRoundCount(line.supersetGroupId) === 1 ? $t('round') : $t('rounds') }}</span><CompactAction icon="pi pi-arrow-up" :aria-label="$t('Move superset up')" :disabled="!canMoveSuperset(line.supersetGroupId, -1)" @click="moveSuperset(line.supersetGroupId, -1)" /><CompactAction icon="pi pi-arrow-down" :aria-label="$t('Move superset down')" :disabled="!canMoveSuperset(line.supersetGroupId, 1)" @click="moveSuperset(line.supersetGroupId, 1)" /><Button :label="$t('Ungroup')" class="p-button-text p-button-sm" @click="ungroup(line.supersetGroupId)" /></p>
        <div class="workout-line-header">
          <button type="button" class="workout-line-toggle p-link" :aria-expanded="!line.collapsed" :aria-controls="`workout-line-${line.localId}`" :aria-label="`${line.collapsed ? 'Expand' : 'Collapse'} ${lineTitle(line, lineIndex)}`" @click="line.collapsed = !line.collapsed">
            <i :class="line.collapsed ? 'pi pi-chevron-right' : 'pi pi-chevron-down'" aria-hidden="true"></i>
            <strong>{{ lineTitle(line, lineIndex) }}</strong>
          </button>
          <div class="workout-line-actions action-group action-group--compact">
            <input v-model="selectedSupersetIds" type="checkbox" class="superset-select" :value="line.localId" :aria-label="$t('Select {0} for superset', lineTitle(line, lineIndex))" />
            <CompactAction icon="pi pi-arrow-up" :aria-label="$t('Move exercise {0} up', groupIndex + 1)" :disabled="!canMoveLine(lineIndex, -1) || !!line.supersetGroupId" @click="moveLine(lineIndex, renderGroup.categoryKey, -1)" />
            <CompactAction icon="pi pi-arrow-down" :aria-label="$t('Move exercise {0} down', groupIndex + 1)" :disabled="!canMoveLine(lineIndex, 1) || !!line.supersetGroupId" @click="moveLine(lineIndex, renderGroup.categoryKey, 1)" />
            <CompactAction icon="pi pi-trash" :aria-label="$t('Delete exercise {0}', lineIndex + 1)" @click="removeLine(lineIndex)" destructive />
          </div>
        </div>
        <div v-show="!line.collapsed" :id="`workout-line-${line.localId}`" class="workout-line-content">
          <div class="p-grid">
            <div class="p-col-12 p-md-6">
              <label :for="`exercise-${line.localId}`" class="p-d-block p-mb-2">{{ $t('Exercise') }}</label>
              <Dropdown :inputId="`exercise-${line.localId}`" @before-show="editorOverlays[`exercise-${line.localId}`] = true" @hide="editorOverlays[`exercise-${line.localId}`] = false" :inputProps="validationAttrs(line.errorField === 'exercise' && line.error, `line-error-${line.localId}`)" :aria-label="$t('Exercise')" v-model="line.exerciseId" :options="availableExercises(line)" optionLabel="name" optionValue="id" :placeholder="$t('Select exercise')" class="workout-exercise-picker" :panelStyle="{maxWidth: 'calc(100vw - 2rem)'}" @change="onExerciseChanged(line)">
                <template #option="{option}"><span class="workout-exercise-option"><img v-if="option.imageUrl" :src="option.imageUrl" alt="" loading="lazy" /><span>{{ option.name }}</span></span></template>
              </Dropdown>
              <span v-if="line.error" :id="`line-error-${line.localId}`" tabindex="-1" class="error" data-workout-error :data-error-target="line.errorField === 'exercise' ? `exercise-${line.localId}` : `line-error-${line.localId}`">{{ line.error }}</span>
            </div>
            <div class="p-col-12 p-md-6">
              <label :for="`mode-${line.localId}`" class="p-d-block p-mb-2">{{ $t('Mode') }}</label>
              <Dropdown v-if="line.exerciseType === ExerciseType.STRETCHING" :inputId="`mode-${line.localId}`" @before-show="editorOverlays[`mode-${line.localId}`] = true" @hide="editorOverlays[`mode-${line.localId}`] = false" v-model="line.stretchingUnit" :aria-label="$t('Mode')" :options="stretchingUnitOptions" optionLabel="label" optionValue="value" @change="changeStretchingUnit(line)" />
              <InputText v-else :id="`mode-${line.localId}`" :value="line.trackingMode ? trackingModeLabel(line.trackingMode) : ''" readonly />
            </div>
            <div class="p-col-12" v-if="line.exerciseDescription">
              <ExercisePicture @visibility-change="editorPictureOpen = $event" :src="exercises.find(exercise => exercise.id === line.exerciseId)?.imageUrl" :name="line.exerciseName" :description="line.exerciseDescription" />
              <small>{{ line.exerciseDescription }}</small>
            </div>
            <div v-if="planning" class="p-col-12 p-md-6">
              <label :for="`rest-${line.localId}`" class="p-d-block p-mb-2">{{ $t('Rest after each set (seconds)') }}</label>
              <InputNumber :inputId="`rest-${line.localId}`" v-model="line.restSeconds" :min="0" :max="2147483647" :maxFractionDigits="0" :useGrouping="false" :placeholder="defaultsToNoRest(line.exerciseType) ? $t('Default: no rest') : $t('Default: normal rest')" :aria-describedby="`rest-help-${line.localId}`" />
              <small :id="`rest-help-${line.localId}`" class="p-d-block">{{ $t('0 means no rest. Leave blank to use the default.') }}</small>
            </div>
            <div class="p-col-12 p-md-4" v-if="!planning && line.trackingMode === ExerciseTrackingMode.CARDIO">
              <label :for="`calories-${line.localId}`" class="p-d-block p-mb-2">{{ $t('Calories') }}</label>
              <InputNumber :inputId="`calories-${line.localId}`" v-model="line.calories" :min="0" />
              <div v-if="metricRecords(line, 'WORKOUT_CALORIES').length" class="field-record-context">
                <span v-for="record in metricRecords(line, 'WORKOUT_CALORIES')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
              </div>
            </div>
            <div class="p-col-12 p-md-4" v-if="!planning && line.trackingMode === ExerciseTrackingMode.CARDIO">
              <label :for="`heart-rate-${line.localId}`" class="p-d-block p-mb-2">{{ $t('Average heart rate (bpm)') }}</label>
              <InputNumber :inputId="`heart-rate-${line.localId}`" v-model="line.averageHeartRate" :min="0" :maxFractionDigits="0" />
              <div v-if="metricRecords(line, 'WORKOUT_AVERAGE_HEART_RATE').length" class="field-record-context">
                <span v-for="record in metricRecords(line, 'WORKOUT_AVERAGE_HEART_RATE')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
              </div>
            </div>
          </div>

          <div v-if="line.trackingMode" class="p-mt-3">
            <p v-if="line.stretchingUnit === 'BREATHS'" class="p-mt-0"><small>{{ $t('One breath means an inhale and exhale.') }}</small></p>
            <div class="workout-line-header p-mb-2">
              <strong>
                {{ line.trackingMode === ExerciseTrackingMode.CARDIO ? $t('Intervals') : $t('Sets') }}
                <span v-if="line.trackingMode === ExerciseTrackingMode.CARDIO" class="interval-timing-summary">{{ $t('· Total') }} {{ formatDuration(totalIntervalDuration(line)) }}</span>
              </strong>
            </div>

            <div v-for="(segment, segmentIndex) in line.segments" :key="segment.localId" class="segment-card p-mb-3">
              <div class="workout-line-header p-mb-2">
                <strong>
                  {{ line.trackingMode === ExerciseTrackingMode.CARDIO ? $t('Interval') : $t('Set') }} {{ segmentIndex + 1 }}
                  <span v-if="line.trackingMode === ExerciseTrackingMode.CARDIO" class="interval-timing-summary">· {{ formatDuration(intervalStartDuration(line, segmentIndex)) }}</span>
                </strong>
                <CompactAction icon="pi pi-arrow-up" :aria-label="$t('Move {0} {1} up', line.trackingMode === ExerciseTrackingMode.CARDIO ? 'interval' : 'set', segmentIndex + 1)" :disabled="segmentIndex === 0" @click="moveSegment(line, segmentIndex, -1)" />
                <CompactAction icon="pi pi-arrow-down" :aria-label="$t('Move {0} {1} down', line.trackingMode === ExerciseTrackingMode.CARDIO ? 'interval' : 'set', segmentIndex + 1)" :disabled="segmentIndex === line.segments.length - 1" @click="moveSegment(line, segmentIndex, 1)" />
                <CompactAction icon="pi pi-trash" :aria-label="$t('Delete set {0}', segmentIndex + 1)" @click="removeSegment(line, segmentIndex)" destructive />
              </div>
              <small v-if="segment.pendingGuided" class="p-d-block p-mb-2">{{ $t('Planned · review before saving') }}</small>
              <p v-if="segment.skipped" class="skipped-segment-label">{{ $t('Skipped · no time recorded') }}</p>
              <div v-else class="p-grid">
                <div class="p-col-12 p-md-4" v-if="line.stretchingUnit === 'BREATHS'">
                  <label :for="`breaths-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Breaths') }}</label>
                  <InputNumber :inputId="`breaths-${segment.localId}`" :inputProps="validationAttrs(segment.error, `segment-error-${segment.localId}`)" v-model="segment.breaths" :min="1" :maxFractionDigits="0" :useGrouping="false" />
                  <span v-if="segment.error" :id="`segment-error-${segment.localId}`" class="error" data-workout-error :data-error-target="`${segmentErrorField(line)}-${segment.localId}`">{{ segment.error }}</span>
                </div>
                <div class="p-col-12 p-md-4" v-if="line.trackingMode === ExerciseTrackingMode.REPS">
                  <label :for="`repetitions-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Repetitions') }}</label>
                  <InputNumber :inputId="`repetitions-${segment.localId}`" :inputProps="validationAttrs(segment.error, `segment-error-${segment.localId}`)" v-model="segment.repetitions" :min="1" />
                  <span v-if="segment.error" :id="`segment-error-${segment.localId}`" class="error" data-workout-error :data-error-target="`${segmentErrorField(line)}-${segment.localId}`">{{ segment.error }}</span>
                  <div v-if="segmentMetricRecords(line, segment, 'WORKOUT_REPETITIONS').length" class="field-record-context">
                    <span v-for="record in segmentMetricRecords(line, segment, 'WORKOUT_REPETITIONS')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                  </div>
                </div>
                <div class="p-col-12 p-md-4" v-if="line.stretchingUnit !== 'BREATHS' && (line.trackingMode === ExerciseTrackingMode.SECONDS || line.trackingMode === ExerciseTrackingMode.CARDIO)">
                  <label :for="`minutes-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Minutes') }}</label>
                  <InputNumber :inputId="`minutes-${segment.localId}`" :inputProps="validationAttrs(segment.error, `segment-error-${segment.localId}`)" v-model="segment.durationMinutes" :min="0" />
                  <span v-if="segment.error" :id="`segment-error-${segment.localId}`" class="error" data-workout-error :data-error-target="`${segmentErrorField(line)}-${segment.localId}`">{{ segment.error }}</span>
                  <div v-if="line.trackingMode === ExerciseTrackingMode.CARDIO && metricRecords(line, 'CARDIO_DURATION').length" class="field-record-context">
                    <span v-for="record in metricRecords(line, 'CARDIO_DURATION')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                  </div>
                </div>
                <div class="p-col-12 p-md-4" v-if="(line.trackingMode === ExerciseTrackingMode.SECONDS || !planning && line.trackingMode === ExerciseTrackingMode.CARDIO) && line.stretchingUnit !== 'BREATHS'">
                  <label :for="`seconds-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Seconds') }}</label>
                  <Dropdown :inputId="`seconds-${segment.localId}`" @before-show="editorOverlays[`seconds-${segment.localId}`] = true" @hide="editorOverlays[`seconds-${segment.localId}`] = false" :aria-label="$t('Seconds')" :inputProps="validationAttrs(segment.error, `segment-error-${segment.localId}`)" v-model="segment.durationRemainder" :options="secondsOptions(segment)" optionLabel="label" optionValue="value" />
                  <div v-if="segmentMetricRecords(line, segment, 'WORKOUT_DURATION').length" class="field-record-context">
                    <span v-for="record in segmentMetricRecords(line, segment, 'WORKOUT_DURATION')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                  </div>
                </div>
                <div class="p-col-12 p-md-4" v-if="line.trackingMode !== ExerciseTrackingMode.CARDIO && line.exerciseType !== ExerciseType.STRETCHING">
                  <label :for="`weight-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Weight') }}</label>
                  <InputNumber :inputId="`weight-${segment.localId}`" v-model="segment.weight" mode="decimal" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
                  <div v-if="loadMetricRecords(line).length" class="field-record-context">
                    <span v-for="record in loadMetricRecords(line)" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                  </div>
                </div>
                <template v-if="line.trackingMode === ExerciseTrackingMode.CARDIO">
                  <div class="p-col-12 p-md-4" v-if="line.cardioMetric !== 'CADENCE_RPM'">
                    <label :for="`speedKph-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Speed (km/h)') }}</label>
                    <InputNumber :inputId="`speedKph-${segment.localId}`" v-model="segment.speedKph" mode="decimal" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
                    <div v-if="metricRecords(line, 'CARDIO_SPEED').length" class="field-record-context">
                      <span v-for="record in metricRecords(line, 'CARDIO_SPEED')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                    </div>
                  </div>
                  <div class="p-col-12 p-md-4" v-else>
                    <label :for="`cadenceRpm-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Cadence (RPM)') }}</label>
                    <InputNumber :inputId="`cadenceRpm-${segment.localId}`" v-model="segment.cadenceRpm" :min="0" :maxFractionDigits="0" :useGrouping="false" />
                    <div v-if="metricRecords(line, 'CARDIO_CADENCE').length" class="field-record-context">
                      <span v-for="record in metricRecords(line, 'CARDIO_CADENCE')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                    </div>
                  </div>
                  <div class="p-col-12 p-md-4">
                    <label :for="`distanceKm-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Distance (km)') }}</label>
                    <InputNumber :inputId="`distanceKm-${segment.localId}`" v-model="segment.distanceKm" mode="decimal" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
                    <div v-if="metricRecords(line, 'CARDIO_DISTANCE').length" class="field-record-context">
                      <span v-for="record in metricRecords(line, 'CARDIO_DISTANCE')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                    </div>
                  </div>
                  <div class="p-col-12 p-md-4">
                    <label :for="`inclinePercent-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Incline (%)') }}</label>
                    <InputNumber :inputId="`inclinePercent-${segment.localId}`" v-model="segment.inclinePercent" mode="decimal" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
                    <div v-if="metricRecords(line, 'CARDIO_INCLINE').length" class="field-record-context">
                      <span v-for="record in metricRecords(line, 'CARDIO_INCLINE')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                    </div>
                  </div>
                  <div class="p-col-12 p-md-4">
                    <label :for="`resistanceLevel-${segment.localId}`" class="p-d-block p-mb-2">{{ $t('Resistance') }}</label>
                    <InputNumber :inputId="`resistanceLevel-${segment.localId}`" v-model="segment.resistanceLevel" :min="0" />
                    <div v-if="metricRecords(line, 'CARDIO_RESISTANCE').length" class="field-record-context">
                      <span v-for="record in metricRecords(line, 'CARDIO_RESISTANCE')" :key="record.metric">{{ record.metricLabel }}: {{ formatRecordValue(record) }}</span>
                    </div>
                  </div>
                </template>
              </div>
            </div>
            <div class="action-group">
              <Button icon="pi pi-plus" :label="line.trackingMode === ExerciseTrackingMode.CARDIO ? $t('Add interval') : $t('Add set')" class="p-button-outlined" @click="addSegment(line)" />
            </div>
          </div>
        </div>
      </div>
            </div>
            </component>
          </template>
        </div>
      </section>
    </div>
    <p v-if="workout_errors.lines" id="workout-lines-error" class="error" role="alert" data-workout-error data-error-target="workout-add-exercise">{{ workout_errors.lines }}</p>
    <div class="workout-add-line-actions action-group">
      <Button v-if="!workout_form.saunaSession" icon="pi pi-plus" :label="$t('Add warm-up')" class="p-button-outlined" @click="addLine(ExerciseType.WARM_UP)" />
      <Button id="workout-add-exercise" v-if="!workout_form.saunaSession" :aria-describedby="workout_errors.lines ? 'workout-lines-error' : null" icon="pi pi-plus" :label="$t('Add exercise')" class="p-button-outlined" @click="addLine(ExerciseType.TRAINING)" />
      <Button v-if="!workout_form.saunaSession" icon="pi pi-plus" :label="$t('Add cardio')" class="p-button-outlined" @click="addLine(ExerciseType.TRAINING, ExerciseTrackingMode.CARDIO)" />
      <Button icon="pi pi-plus" :label="$t('Add stretching')" class="p-button-outlined" @click="addLine(ExerciseType.STRETCHING)" />
      <Button icon="pi pi-plus" :label="$t('Add stretching set')" class="p-button-outlined" @click="openStretchingPicker" />
    </div>
    <Dialog v-if="groupRemoval" :visible="true" :header="groupRemoval.heading" appendTo="body" :modal="true" :style="{width: 'min(420px, 96vw)'}" @update:visible="closeGroupRemoval(false)">
      <p>{{ $t('This removes') }} {{ groupRemoval.ids.length }} {{ groupRemoval.ids.length === 1 ? $t('exercise') : $t('exercises') }} {{ $t('from this workout, including completed sets.') }}</p>
      <template #footer><div class="action-group">
        <Button :label="groupRemoval.action" class="p-button-danger" @click="closeGroupRemoval(true)" />
        <Button :label="$t('Cancel')" class="p-button-secondary" autofocus @click="closeGroupRemoval(false)" />
      </div></template>
    </Dialog>
    <Dialog :header="$t('Add stretching set')" appendTo="body" v-model:visible="stretchingPicker" :modal="true" :style="{width: 'min(560px, 96vw)'}">
      <p v-if="stretchingLoading" role="status">{{ $t('Loading stretching sets…') }}</p>
      <p v-else-if="stretchingError" role="alert" class="error">{{ stretchingError }} <Button :label="$t('Retry')" class="p-button-text" @click="openStretchingPicker" /></p>
      <div v-else class="p-fluid">
        <p v-if="!stretchingSets.length">{{ $t('No saved stretching sets yet. Create one in Workouts → Stretching.') }}</p>
        <template v-else>
          <label for="workout-stretching-set" class="p-d-block p-mb-2">{{ $t('Stretching set') }}</label>
          <Dropdown inputId="workout-stretching-set" v-model="selectedStretchingSet" :options="stretchingSets" optionLabel="name" optionValue="id" :placeholder="$t('Select a set')" />
          <ol v-if="selectedSet" class="stretching-notice"><li v-for="entry in selectedSet.entries" :key="entry.exerciseId">{{ stretchName(entry) }}: {{ (entry.stretchingUnit === 'BREATHS' ? entry.breaths.map(breaths => `${breaths} ${breaths === 1 ? 'breath' : 'breaths'}`) : entry.durations.map(formatDuration)).join(' + ') }}</li></ol>
        </template>
      </div>
      <template #footer><div class="action-group"><Button :label="$t('Add')" icon="pi pi-plus" :disabled="stretchingLoading || !!stretchingError || !selectedSet" @click="applyStretchingSet" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="stretchingPicker = false" /></div></template>
    </Dialog>
    </SaveFields>
    <template #footer>
      <p v-if="transfer_error" role="alert" class="error">{{ transfer_error }}</p>
      <div class="action-group workout-editor-actions" :class="{'workout-editor-actions--guided': guided_edit, 'workout-editor-actions--handoff': timerDraft?.form.recordingKey}"><Button v-if="guided_edit" :label="$t('Apply')" icon="pi pi-check" :disabled="!guidedEditReady || handing_off || saving" @click="submitGuidedEdit(false)" /><Button v-else :label="saving ? $t('Saving…') : $t('Save')" icon="pi pi-check" :loading="saving" :disabled="saving || returningToGuided || timerRunning" :aria-busy="saving" @click="saveWorkout" />
      <Button v-if="guided_edit" id="guided-continue-manually" :label="$t('Continue manually')" icon="pi pi-arrow-right" class="p-button-outlined" :disabled="!guidedEditReady || handing_off || saving" :loading="handing_off" :aria-busy="handing_off" @click="submitGuidedEdit(true)" />
      <Button v-if="timerDraft?.form.recordingKey" :label="$t('Return to guided mode')" icon="pi pi-play" class="p-button-outlined workout-editor-return-guided" :disabled="saving || returningToGuided" :loading="returningToGuided" @click="returnToGuided" />
      <Button :label="timerDraft ? $t('Close') : $t('Cancel')" :disabled="saving || handing_off || returningToGuided" icon="pi pi-times" @click="close_modal" class="p-button-secondary" />
    </div></template>
  </Dialog>
</template>

<script>
import {t as i18nText} from '../i18n/language.js';

import WorkoutForecast from './WorkoutForecast.vue';
import WorkoutPhaseTimers from './WorkoutPhaseTimers.vue';
import WorkoutSourcePicker from './WorkoutSourcePicker.vue';
import {copyPlan} from '@/model/WorkoutPlan';
import {dayLabel, planningWeek, weekdaysFrom} from '@/model/PlanningWeek';
import SaunaRoundsEditor from './SaunaRoundsEditor.vue';
import {timerState, workoutPhases, openTimerEditor, closeTimerEditor, createTimerDraft, createTransferredTimerDraft, saveTimerForm, startPhase, stopPhase, setPhaseMinutes, onTimerSaved, resumeTimer} from '@/services/WorkoutTimerService';
import ExercisePicture from './ExercisePicture.vue';
import stretchingSetService from '../services/StretchingSetService';
import dayjs from 'dayjs';
import workoutService from '../services/WorkoutService';
import {openSavedWorkout} from '../services/WorkoutSaveNavigation';
import workoutPlanService from '../services/WorkoutPlanService';
import exerciseService from '../services/WorkoutExerciseService';
import Workout from "@/model/Workout";
import {ExerciseTrackingMode, ExerciseType, defaultsToNoRest, exerciseTypeLabel, trackingModeLabel, stretchingUnitOptions} from "@/model/WorkoutExercise";
import {loadWorkoutRecordContext, recordsForLine, metricRecords, loadMetricRecords, segmentMetricRecords, formatRecordValue} from "@/services/WorkoutRecordContext";
import {guidedWorkoutState, startGuidedWorkout, returnManualWorkoutToGuided, resumeGuidedWorkout, plannedWorkoutDurationSeconds, guidedDefaultRestSeconds} from '@/services/GuidedWorkoutService';
import {userState} from '@/state';
import {madridInstant, madridWallDate} from '@/model/WorkoutTiming';

let nextLocalId = 1;

export default {
  name: "WorkoutEditor",
  components: {ExercisePicture, WorkoutForecast, WorkoutPhaseTimers, SaunaRoundsEditor, WorkoutSourcePicker},
  emits: ["onSave", "onClose", "onApply", "onContinueManually", "onTransfer", "onTransferFailed"],
  props: {
    show: Boolean,
    initial_date: Date,
    workout: Object,
    fixed_date: Boolean,
    planning: Boolean,
    resume_timer: Boolean,
    guided_edit: Boolean,
    guided_review: Boolean,
    guided_transfer: Object,
    handing_off: Boolean,
    transfer_error: String,
  },
  data() {
    return {
      state: userState(),
      ExerciseTrackingMode,
      ExerciseType,
      max_date: new Date(),
      duration_second_options: [
        {label: '00', value: 0},
        {label: '05', value: 5},
        {label: '10', value: 10},
        {label: '15', value: 15},
        {label: '20', value: 20},
        {label: '25', value: 25},
        {label: '30', value: 30},
        {label: '35', value: 35},
        {label: '40', value: 40},
        {label: '45', value: 45},
        {label: '50', value: 50},
        {label: '55', value: 55}
      ],
      stretchingUnitOptions,
      durationPhases: workoutPhases,
      timerState,
      timerEditor: Symbol('workout-editor'),
      timerError: '',
      legacyTiming: false,
      stretchingSets: [],
      stretchingPicker: false,
      stretchingLoading: false,
      stretchingError: '',
      selectedStretchingSet: null,
      exercises: [],
      exercise_records: {},
      display_modal: this.show && (this.planning || !!this.workout || this.resume_timer),
      starterVisible: this.show && !this.planning && !this.workout && !this.resume_timer && !this.guided_transfer,
      showEditorAfterStarter: false,
      starterTrigger: null,
      starterSourceOverlays: {previous: false, planned: false},
      editorOverlays: {},
      editorPictureOpen: false,
      selectedWorkoutSource: null,
      formGeneration: 0,
      preloadsGeneration: 0,
      preloadDate: null,
      previousLoading: false,
      previousError: '',
      planLoading: false,
      planError: '',
      saving: false,
      returningToGuided: false,
      guidedEditReady: false,
      selected_preload_workout_id: null,
      preload_workouts: [],
      active_plan: null,
      planningPreloadsLoading: false,
      planningPreloadsError: '',
      collapsedExerciseGroups: {
        [ExerciseType.WARM_UP]: true,
        TRAINING_STRENGTH: true,
        TRAINING_CARDIO: true,
        TRAINING_PARENT: false,
        [ExerciseType.STRETCHING]: true
      },
      workout_form: buildEmptyWorkoutForm(this.initial_date),
      workout_errors: {},
      selectedSupersetIds: [],
      groupRemoval: null,
      guidedWorkoutState
    };
  },
  computed: {
    timerDraft() { return this.timerState.editor === this.timerEditor ? this.timerState.draft : null; },
    pendingGuidedSets() { return this.workout_form.lines.some(line => line.segments.some(segment => segment.pendingGuided)); },
    timerRunning() { return !!this.timerDraft?.runningPhase; },
    timingCalendarPassThrough() {
      return {
        root: {onKeydown: event => { if (event.code === 'Escape' && event.defaultPrevented) event.stopPropagation(); }},
        panel: {onKeydown: event => { if (event.code === 'Escape') event.stopPropagation(); }}
      };
    },
    sessionDuration() {
      if (!this.workout_form.breakdown) return this.workout_form.durationMinutes ?? (this.workout_form.saunaSession ? this.saunaDuration : null);
      const values = this.durationPhases.map(phase => this.workout_form[phase.key]);
      return values.some(value => value === null) ? null : values.reduce((sum, value) => sum + value, this.saunaDuration);
    },
    reviewTimingChanged() {
      if (!this.guided_review) return false;
      const startTime = this.workout_form.startTime ? dayjs(this.workout_form.startTime).format('HH:mm') : null;
      return this.durationPhases.some(({key}) => this.workout_form[key] !== (this.workout[key] ?? 0))
          || this.sessionDuration !== this.workout.durationMinutes
          || startTime !== (this.workout.startTime?.slice(0, 5) ?? null)
          || this.workout_form.endTimeManual !== !!this.workout.endTime
          || this.workout_form.endTimeManual && !this.preservingSourceEndTime;
    },
    validateTiming() { return !this.guided_edit || this.reviewTimingChanged; },
    endTimeAvailable() { return !this.planning && !!this.workout_form.startTime && (this.sessionDuration > 0 || this.workout_form.endTimeManual); },
    preservingSourceEndTime() {
      const {endTime, endTimeManual, endTimeSource} = this.workout_form;
      return !!(endTime && endTimeManual && endTimeSource
          && endTime.getTime() === madridWallDate(endTimeSource).getTime());
    },
    calculatedEndTime() {
      if (!this.workout_form.startTime || !Number.isInteger(this.sessionDuration) || this.sessionDuration <= 0) return null;
      const start = this.startDateTime();
      const startInstant = madridInstant(start);
      return startInstant ? madridWallDate(new Date(new Date(startInstant).getTime() + this.sessionDuration * 60000)) : null;
    },
    effectiveEndTime() { return this.workout_form.endTimeManual ? this.workout_form.endTime : this.calculatedEndTime; },
    saunaDuration() { return this.workout_form.saunaSession ? this.workout_form.saunaRoundsMinutes.reduce((sum, minutes) => sum + (minutes || 0), 0) : 0; },
    recordedCardioMinutes() {
      const seconds = this.workout_form.lines
          .filter(line => line.trackingMode === ExerciseTrackingMode.CARDIO)
          .reduce((total, line) => total + this.totalIntervalDuration(line), 0);
      return seconds ? Math.ceil(seconds / 60) : null;
    },
    selectedSet() { return this.stretchingSets.find(set => set.id === this.selectedStretchingSet); },
    selectedSupersetLines() { return this.selectedSupersetIds.map(id => this.workout_form.lines.find(line => line.localId === id)).filter(Boolean); },
    selectedSupersetIsContiguous() { const indexes = this.selectedSupersetLines.map(line => this.workout_form.lines.indexOf(line)).sort((a, b) => a - b); return indexes.length < 2 || indexes.at(-1) - indexes[0] + 1 === indexes.length; },
    selectedSupersetCountsMatch() { return this.selectedSupersetLines.every(line => line.segments.length === this.selectedSupersetLines[0]?.segments.length); },
    exerciseGroups() {
      const categories = [
        [ExerciseType.WARM_UP, 'Warm-up', 'pi pi-sun', 'warm-up', 'warm-ups'],
        ['TRAINING_STRENGTH', i18nText('Strength'), 'pi pi-bolt', 'exercise', 'exercises'],
        ['TRAINING_CARDIO', i18nText('Cardio'), 'pi pi-heart', 'exercise', 'exercises'],
        [ExerciseType.STRETCHING, i18nText('Stretching'), 'pi pi-arrows-v', 'stretch', 'stretches']
      ];
      const groups = [];
      const usedCategoryKeys = new Set();
      const lines = this.workout_form.lines;
      for (let index = 0; index < lines.length;) {
        const line = lines[index];
        if (line.supersetGroupId) {
          const members = [];
          while (index < lines.length && lines[index].supersetGroupId === line.supersetGroupId) {
            members.push({line: lines[index], lineIndex: index});
            index += 1;
          }
          groups.push({key: `superset-${line.supersetGroupId}`, collapseKey: line.supersetGroupId, categoryKey: null, categoryRanks: [...new Set(members.map(entry => categories.findIndex(([key]) => key === this.lineGroupKey(entry.line))))], label: i18nText('Superset'), icon: 'pi pi-link', countSingular: 'exercise', countPlural: 'exercises', primary: true, lines: members});
          continue;
        }
        const categoryKey = this.lineGroupKey(line);
        const category = categories.find(([key]) => key === categoryKey);
        const members = [];
        while (index < lines.length && !lines[index].supersetGroupId && this.lineGroupKey(lines[index]) === categoryKey) {
          members.push({line: lines[index], lineIndex: index});
          index += 1;
        }
        const key = usedCategoryKeys.has(categoryKey) ? `${categoryKey}-${members[0].line.localId}` : categoryKey;
        usedCategoryKeys.add(categoryKey);
        groups.push({key, collapseKey: categoryKey, categoryKey, categoryRanks: [categories.findIndex(([candidate]) => candidate === categoryKey)], label: category[1], icon: category[2], countSingular: category[3], countPlural: category[4], primary: categoryKey.startsWith('TRAINING_'), lines: members});
      }
      categories.forEach(([categoryKey, label, icon, countSingular, countPlural], rank) => {
        if (this.workout_form.saunaSession && categoryKey !== ExerciseType.STRETCHING) return;
        if (lines.some(line => this.lineGroupKey(line) === categoryKey)) return;
        const placeholder = {key: categoryKey, collapseKey: categoryKey, categoryKey, categoryRanks: [rank], label, icon, countSingular, countPlural, primary: categoryKey.startsWith('TRAINING_'), lines: []};
        const nextGroup = groups.findIndex(group => group.categoryRanks.some(groupRank => groupRank > rank));
        groups.splice(nextGroup < 0 ? groups.length : nextGroup, 0, placeholder);
      });
      const trainingGroups = groups.filter(group => group.categoryKey?.startsWith('TRAINING_') || group.categoryKey === null);
      const trainingChildren = [
        ...trainingGroups.filter(group => group.lines.length),
        ...trainingGroups.filter(group => !group.lines.length)
      ];
      const supersetGroups = trainingChildren.filter(group => group.categoryKey === null);
      if (supersetGroups.length > 1) supersetGroups.forEach((group, index) => { group.label = i18nText('Superset {0}', index + 1); });
      const parent = {
        key: 'TRAINING_PARENT', collapseKey: 'TRAINING_PARENT', categoryKey: 'TRAINING_PARENT', label: i18nText('Training'), icon: 'pi pi-bolt',
        countSingular: 'exercise', countPlural: 'exercises', primary: true, parent: true, children: trainingChildren,
        count: trainingChildren.reduce((count, group) => count + group.lines.length, 0), lines: []
      };
      return [...groups.filter(group => group.categoryKey === ExerciseType.WARM_UP), ...(trainingChildren.length ? [parent] : []), ...groups.filter(group => group.categoryKey === ExerciseType.STRETCHING)];
    },
    saunaRoundsError() {
      const {saunaSession, saunaRoundsMinutes} = this.workout_form;
      if (!saunaSession) return null;
      if (!saunaRoundsMinutes.length) return i18nText('Add at least one sauna round');
      if (saunaRoundsMinutes.some(minutes => !Number.isInteger(minutes) || minutes <= 0)) return i18nText('Enter positive whole minutes for this sauna round');
      return this.saunaDuration > 2147483647 ? i18nText('Total sauna time is too long; reduce the round minutes') : null;
    },
    invalidSaunaRound() {
      if (!this.workout_errors.saunaRoundsMinutes || !this.workout_form.saunaRoundsMinutes.length) return -1;
      const index = this.workout_form.saunaRoundsMinutes.findIndex(minutes => !Number.isInteger(minutes) || minutes <= 0);
      return index < 0 ? 0 : index;
    },
    durationErrorTarget() { return this.workout_form.breakdown ? `workout-${this.invalidDurationPhase || this.durationPhases[0].key}` : 'workout-duration'; },
    invalidDurationPhase() {
      if (!this.workout_errors.durationMinutes || !this.workout_form.breakdown) return null;
      return this.durationPhases.find(phase => !Number.isInteger(this.workout_form[phase.key]) || this.workout_form[phase.key] < 0)?.key ?? null;
    },
    estimateSeconds() {
      const {lines, saunaSession, saunaRoundsMinutes} = this.workout_form;
      if (this.timerState.draft || this.guidedWorkoutState.draft || this.saunaRoundsError) return null;
      if (lines.some(line => !line.exerciseId || !line.segments.length || line.segments.some(segment => this.validateSegment(line, segment)))) return null;
      const session = {lines: this.guidedStartLines, saunaSession, saunaRoundsMinutes};
      return plannedWorkoutDurationSeconds(session, this.exercises, guidedDefaultRestSeconds(this.state.user.mail)) || null;
    },
    guidedStartLines() {
      return this.buildWorkoutLines().map((line, index) => {
        const {restSeconds, exerciseName, exerciseDescription, trackingMode, cardioMetric} = this.workout_form.lines[index];
        return {...line, restSeconds, exerciseName, exerciseDescription, trackingMode, cardioMetric,
          imageUrl: this.exercises.find(exercise => exercise.id === line.exerciseId)?.imageUrl};
      });
    },
    preload_options() {
      const formDate = dayjs(this.planning ? new Date() : this.workout_form.workoutDate).startOf('day');
      const workouts = this.preload_workouts
          .filter(workout => !dayjs(workout.workoutDate).isAfter(formDate, 'day'))
          .sort((left, right) => dayjs(right.workoutDate).valueOf() - dayjs(left.workoutDate).valueOf())
          .slice(0, this.planning ? 14 : 40)
          .map(workout => ({id: workout.id, label: this.preloadWorkoutLabel(workout)}));
      return workouts;
    },
    starterSourceOverlayOpen() { return Object.values(this.starterSourceOverlays).some(Boolean); },
    editorOverlayOpen() {
      return this.editorOverlays.startTime || this.editorOverlays.endTime
          || this.workout_form.lines.some(line => this.editorOverlays[`exercise-${line.localId}`] || this.editorOverlays[`mode-${line.localId}`] || line.segments.some(segment => this.editorOverlays[`seconds-${segment.localId}`]));
    },
    newManualWorkout() { return !this.planning && !this.workout && !this.resume_timer && !this.guided_transfer; },
    previousSourceOptions() {
      return this.preload_options.map(option => {
        const workout = this.preload_workouts.find(workout => workout.id === option.id);
        const label = workout.durationMinutes == null ? option.label : `${option.label} · ${workout.durationMinutes} min`;
        return {...option, label, workout};
      });
    },
    plannedSourceOptions() {
      if (!this.active_plan) return [];
      const defaultRest = guidedDefaultRestSeconds(this.state.user.mail);
      return weekdaysFrom(planningWeek(this.workout_form.workoutDate).firstDay).flatMap(weekday => {
        const day = this.active_plan.days.find(candidate => candidate.day === weekday);
        const titles = day.sessions.map((session, index) => this.planSessionTitle(session, index));
        return day.sessions.map((session, index) => {
          const duplicate = titles.filter(title => title === titles[index]).length > 1 ? ` · Session ${index + 1}` : '';
          const seconds = plannedWorkoutDurationSeconds(session, this.exercises, defaultRest);
          const duration = seconds > 0 ? ` · ~${Math.ceil(seconds / 60)} min` : '';
          return {id: `${this.active_plan.id}:${day.day}:${index}`, session,
            label: `${dayLabel(day.day)} · ${titles[index]}${duplicate}${duration}`};
        });
      });
    }
  },
  watch: {
    workout_form: {deep: true, handler() { if (this.timerDraft) saveTimerForm(this.workout_form); }},
    show(value) {
      if (value) this.load_form().catch(this.handleError);
      else {
        this.retireForm();
        this.starterVisible = false;
        this.display_modal = false;
        this.showEditorAfterStarter = false;
      }
    },
    workout() {
      if (this.display_modal) {
        this.load_form().catch(this.handleError);
      }
    },
    initial_date() {
      if (this.display_modal && !this.workout) {
        this.load_form().catch(this.handleError);
      }
    },
    'workout_form.workoutDate'(value) {
      if (this.newManualWorkout && this.starterVisible && value && dayjs(value).format('YYYY-MM-DD') !== this.preloadDate) {
        if (this.selectedWorkoutSource?.kind === 'previous') this.selectedWorkoutSource = null;
        this.loadPreloadWorkouts();
      }
    }
  },
  beforeUnmount() { this.retireForm(); closeTimerEditor(this.timerEditor); },
  async created() {
    if (this.show) await this.load_form().catch(this.handleError);
    else this.exercises = await exerciseService.get_all();
  },
    methods: {
    defaultsToNoRest,
    catalogSetEstimates(lines) {
      const estimates = new Map(this.exercises.map(exercise => [exercise.id, exercise.estimatedSecondsPerSet]));
      return lines.map(line => estimates.get(line.exerciseId) ?? null);
    },
    async returnToGuided() {
      if (this.returningToGuided || this.saving || !this.timerDraft?.form.recordingKey) return;
      this.returningToGuided = true;
      this.timerError = '';
      try {
        const form = {...this.workout_form, estimatedSecondsPerSetByLine: this.catalogSetEstimates(this.workout_form.lines)};
        if (await returnManualWorkoutToGuided(this.timerEditor, form, this.buildWorkoutTiming())) {
          this.close_modal();
          resumeGuidedWorkout();
        }
      } catch (error) {
        this.timerError = error instanceof DOMException
          ? i18nText('Your browser could not save the guided draft. Check your browser storage and try again. Your manual changes are still here.')
          : error.message;
      } finally {
        this.returningToGuided = false;
      }
    },
    startGuided() {
      if (this.saving || this.timerState.draft || this.guidedWorkoutState.draft) return;
      if (!this.validateWorkoutForm(i18nText('Workout not started'))) return;
      const source = this.buildWorkoutPayload(this.guidedStartLines);
      source.workoutDate = dayjs(this.workout_form.workoutDate).format('YYYY-MM-DD');
      source.estimatedSecondsPerSetByLine = this.catalogSetEstimates(source.lines);
      startGuidedWorkout(source);
      this.close_modal();
    },
    async openStretchingPicker() {
      this.stretchingPicker = true;
      this.stretchingLoading = true;
      this.stretchingError = '';
      this.selectedStretchingSet = null;
      try { [this.stretchingSets, this.exercises] = await Promise.all([stretchingSetService.get_all(), exerciseService.get_all()]); }
      catch (e) { this.stretchingError = e.message; }
      finally { this.stretchingLoading = false; }
    },
    stretchName(entry) { return this.exercises.find(exercise => exercise.id === entry.exerciseId).name; },
    applyStretchingSet() {
      const used = new Set(this.workout_form.lines.map(line => line.exerciseId));
      const skipped = this.selectedSet.entries.filter(entry => used.has(entry.exerciseId));
      const added = this.selectedSet.entries.filter(entry => !used.has(entry.exerciseId)).map(entry => {
        const exercise = this.exercises.find(exercise => exercise.id === entry.exerciseId);
        return {exerciseId: exercise.id, exerciseName: exercise.name, exerciseDescription: exercise.description, exerciseType: exercise.exerciseType, trackingMode: exercise.trackingMode, stretchingUnit: entry.stretchingUnit ?? 'SECONDS', sets: entry.stretchingUnit === 'BREATHS' ? entry.breaths.map(breaths => ({breaths})) : entry.durations.map(durationSeconds => ({durationSeconds}))};
      });
      this.insertLines(ExerciseType.STRETCHING, this.formFromWorkout({lines: added}, this.workout_form.workoutDate, '', null).lines);
      this.$toast.add({
        severity: added.length ? 'success' : 'info',
        summary: added.length ? i18nText('Stretching set added') : i18nText('No exercises added'),
        detail: skipped.length ? i18nText('Already present: {0}. Existing holds were kept.', skipped.map(this.stretchName).join(', ')) : undefined,
        life: 3000
      });
      this.stretchingPicker = false;
    },
    formatRecordValue,
    trackingModeLabel,
    toggleExerciseGroup(groupKey) {
      this.collapsedExerciseGroups[groupKey] = !this.collapsedExerciseGroups[groupKey];
    },
    lineGroupKey(line) { return line.exerciseType === ExerciseType.TRAINING ? (line.trackingMode === ExerciseTrackingMode.CARDIO ? 'TRAINING_CARDIO' : 'TRAINING_STRENGTH') : line.exerciseType; },
    lineTitle(line, index) {
      const label = `${line.exerciseType === ExerciseType.TRAINING ? i18nText('Exercise') : exerciseTypeLabel(line.exerciseType)} ${index + 1}`;
      return line.exerciseName ? `${label}: ${line.exerciseName}` : label;
    },
    secondsOptions(segment) {
      if (this.planning || this.duration_second_options.some(option => option.value === segment.durationRemainder)) return this.duration_second_options;
      return [...this.duration_second_options, {label: String(segment.durationRemainder).padStart(2, '0'), value: segment.durationRemainder}].sort((left, right) => left.value - right.value);
    },
    formatDuration(seconds) {
      return `${String(Math.floor(seconds / 60)).padStart(2, '0')}:${String(seconds % 60).padStart(2, '0')}`;
    },
    totalIntervalDuration(line) {
      return line.segments.reduce((total, segment) => total + this.toDurationSeconds(segment), 0);
    },
    intervalStartDuration(line, segmentIndex) {
      return line.segments.slice(0, segmentIndex).reduce((total, segment) => total + this.toDurationSeconds(segment), 0);
    },
    async load_form() {
      this.groupRemoval = null;
      const generation = ++this.formGeneration;
      this.selectedWorkoutSource = null;
      this.starterSourceOverlays = {previous: false, planned: false};
      this.showEditorAfterStarter = false;
      this.starterVisible = this.newManualWorkout;
      this.display_modal = !this.newManualWorkout && !this.guided_transfer;
      if (this.newManualWorkout) this.starterTrigger = document.activeElement;
      this.collapsedExerciseGroups = {
        [ExerciseType.WARM_UP]: true,
        TRAINING_STRENGTH: true,
        TRAINING_CARDIO: true,
        TRAINING_PARENT: false,
        [ExerciseType.STRETCHING]: true
      };
      this.selected_preload_workout_id = null;
      this.workout_errors = {};
      let sources;
      if (this.newManualWorkout) {
        const form = buildEmptyWorkoutForm(this.initial_date);
        this.preloadDate = dayjs(form.workoutDate).format('YYYY-MM-DD');
        this.workout_form = form;
        sources = Promise.all([this.loadPreloadWorkouts(generation), this.loadActivePlan(generation)]);
      }
      const exercises = await exerciseService.get_all();
      if (generation !== this.formGeneration) return;
      this.exercises = exercises;
      if (this.newManualWorkout) { await sources; return; }
      if (this.guided_transfer) {
        const acquired = await openTimerEditor(this.timerEditor);
        if (generation !== this.formGeneration) { closeTimerEditor(this.timerEditor); return; }
        if (!acquired || this.timerState.draft) {
          closeTimerEditor(this.timerEditor);
          this.$emit('onTransferFailed', i18nText('Close or finish the existing manual workout before switching. Your guided workout is unchanged.'));
          this.close_modal();
          return;
        }
        const {workout, timer, guidedResume, isCurrent} = this.guided_transfer;
        if (!isCurrent()) { this.close_modal(); return; }
        this.includeWorkoutExercises(workout);
        this.workout_form = this.formFromWorkout(workout, workout.workoutDate, workout.note || '', null);
        try { createTransferredTimerDraft(this.workout_form, timer, guidedResume); }
        catch (error) {
          closeTimerEditor(this.timerEditor);
          this.$emit('onTransferFailed', i18nText('The manual draft could not be stored. Your guided workout is unchanged.'));
          this.close_modal();
          return;
        }
        this.loadExerciseRecordContext();
        this.display_modal = true;
        this.$emit('onTransfer');
        return;
      }
      if (this.resume_timer) {
        if (!await openTimerEditor(this.timerEditor)) {
          this.timerError = i18nText('This timed workout is open in another tab. Close it there first.');
          return;
        }
        if (!this.timerState.draft) { this.close_modal(); return; }
        this.workout_form = JSON.parse(JSON.stringify(this.timerState.draft.form));
        this.workout_form.lines.forEach(line => { line.stretchingUnit ??= 'SECONDS'; });
        this.workout_form.workoutDate = new Date(this.workout_form.workoutDate);
        this.workout_form.startTime = this.workout_form.startTime ? new Date(this.workout_form.startTime) : null;
        this.workout_form.endTime = this.workout_form.endTime ? new Date(this.workout_form.endTime) : null;
        this.workout_form.endTimeManual ??= false;
        this.workout_form.endTimeSource ??= null;
        nextLocalId = Math.max(nextLocalId, ...this.workout_form.lines.flatMap(line => [line.localId + 1, ...line.segments.map(segment => segment.localId + 1)]));
        this.legacyTiming = !!this.workout_form.legacyTiming;
        if (this.workout_form.recordingKey) this.includeWorkoutExercises(this.workout_form);
        this.loadExerciseRecordContext();
        return;
      }
      if ((this.planning || this.guided_edit) && this.workout) this.includeWorkoutExercises(this.workout);
      if (this.workout) {
        this.legacyTiming = this.workout.warmUpMinutes != null && this.workout.cardioMinutes == null;
        this.workout_form = this.formFromWorkout(this.workout, this.workout.workoutDate, this.workout.note || '', this.workout.id);
        this.loadExerciseRecordContext();
        this.guidedEditReady = this.guided_edit;
        if (this.planning) await this.loadPlanningPreloads();
        return;
      }
      this.workout_form = buildEmptyWorkoutForm(this.initial_date);
      if (!this.planning) this.addLine(ExerciseType.TRAINING);
      if (this.planning) await this.loadPlanningPreloads();
    },
    includeWorkoutExercises(workout) {
      const catalog = new Map(this.exercises.map(exercise => [exercise.id, exercise]));
      workout.lines.forEach(line => catalog.set(line.exerciseId, {...catalog.get(line.exerciseId), id: line.exerciseId, name: line.exerciseName, description: line.exerciseDescription, exerciseType: line.exerciseType, trackingMode: line.trackingMode}));
      this.exercises = [...catalog.values()];
    },
    formFromWorkout(workout, workoutDate, note, id) {
      return {
        id,
        recordingKey: workout.recordingKey,
        workoutDate: new Date(workoutDate),
        note,
        plannedSessionName: workout.plannedSessionName ?? null,
        plannedTargets: workout.plannedTargets ?? null,
        saunaSession: workout.saunaSession ?? false,
        saunaRoundsMinutes: [...(workout.saunaRoundsMinutes ?? [])],
        plannedSaunaRoundsMinutes: workout.plannedSaunaRoundsMinutes ?? null,
        startTime: workout.startTime ? new Date(`2000-01-01T${workout.startTime}`) : null,
        endTime: workout.endTime ? madridWallDate(workout.endTime) : null,
        endTimeManual: !!workout.endTime,
        endTimeSource: workout.endTime ?? null,
        durationMinutes: workout.saunaSession && workout.warmUpMinutes == null
            && workout.durationMinutes === (workout.saunaRoundsMinutes ?? []).reduce((sum, minutes) => sum + minutes, 0)
            ? null : workout.durationMinutes ?? null,
        warmUpMinutes: workout.warmUpMinutes ?? (this.guided_review ? 0 : null),
        trainingMinutes: workout.trainingMinutes ?? (this.guided_review ? 0 : null),
        stretchingMinutes: workout.stretchingMinutes ?? (this.guided_review ? 0 : null),
        cardioMinutes: this.guided_review || workout.warmUpMinutes != null ? (workout.cardioMinutes ?? 0) : null,
        breakdown: this.guided_review || workout.warmUpMinutes != null,
        lines: workout.lines.map(line => {
          const exercise = this.exercises.find(candidate => candidate.id === line.exerciseId);
          const cardioMetric = line.cardioMetric || exercise?.cardioMetric || null;
          const exerciseType = line.exerciseType || exercise?.exerciseType || ExerciseType.TRAINING;
          return {
          localId: nextId(),
          collapsed: true,
          exerciseName: line.exerciseName,
          exerciseId: line.exerciseId,
          exerciseDescription: line.exerciseDescription,
          imageUrl: exercise?.imageUrl,
          trackingMode: line.trackingMode,
          cardioMetric,
          stretchingUnit: line.stretchingUnit ?? 'SECONDS',
          exerciseType,
          supersetGroupId: line.supersetGroupId ?? null,
          restSeconds: line.restSeconds ?? null,
          calories: this.planning ? null : line.calories ?? null,
          averageHeartRate: this.planning ? null : line.averageHeartRate ?? null,
          exerciseDurationSeconds: this.planning ? null : line.exerciseDurationSeconds ?? null,
          guidedLineKey: line.guidedLineKey,
          segments: this.segmentsFromWorkoutLine({...line, cardioMetric, exerciseType}),
          error: null
          };
        })
      };
    },
    segmentsFromWorkoutLine(line) {
      const sourceSegments = line.trackingMode === ExerciseTrackingMode.CARDIO ? line.intervals : line.sets;
      return sourceSegments.map(segment => ({
        localId: nextId(), guidedSegmentKey: segment.guidedSegmentKey,
        skipped: segment.skipped ?? false,
        pendingGuided: segment.pendingGuided ?? false,
        repetitions: segment.repetitions ?? null,
        breaths: segment.breaths ?? null,
        durationMinutes: segment.durationSeconds ? Math.floor(segment.durationSeconds / 60) : 0,
        durationRemainder: segment.durationSeconds ? segment.durationSeconds % 60 : 0,
        weight: segment.weight ?? null,
        speedKph: line.cardioMetric === 'CADENCE_RPM' ? null : segment.speedKph ?? null,
        cadenceRpm: line.cardioMetric === 'CADENCE_RPM' ? segment.cadenceRpm ?? segment.speedKph ?? null : segment.cadenceRpm ?? null,
        distanceKm: segment.distanceKm ?? null,
        inclinePercent: segment.inclinePercent ?? null,
        resistanceLevel: segment.resistanceLevel ?? null,
        error: null
      }));
    },
    retireForm() { this.formGeneration += 1; this.preloadsGeneration += 1; this.groupRemoval = null; },
    continueStarter() { this.showEditorAfterStarter = true; this.starterVisible = false; },
    starterHidden() {
      if (!this.show) return;
      this.starterSourceOverlays = {previous: false, planned: false};
      if (this.showEditorAfterStarter) {
        this.showEditorAfterStarter = false;
        if (this.selectedWorkoutSource) this.applyWorkoutSource(this.selectedWorkoutSource);
        this.display_modal = true;
        if (!this.selectedWorkoutSource) this.addLine(ExerciseType.TRAINING);
      } else {
        if (this.starterTrigger.isConnected) this.starterTrigger.focus();
        this.close_modal();
      }
    },
    chooseWorkoutSource(source) {
      this.selectedWorkoutSource = source?.kind === 'planned' ? {...source, session: copyPlan(source.session)} : source;
      if (!this.starterVisible && source) this.applyWorkoutSource(this.selectedWorkoutSource);
    },
    retryWorkoutSource(kind) { if (kind === 'previous') this.loadPreloadWorkouts(); else this.loadActivePlan(); },
    preloadWorkout() { this.applyWorkoutSource({kind: 'previous', workout: this.preload_workouts.find(workout => workout.id === this.selected_preload_workout_id)}); },
    applyWorkoutSource(source) {
      const targetDate = this.workout_form.workoutDate;
      if (source.kind === 'planned') {
        const session = source.session;
        this.workout_form.lines = this.planLines(targetDate, session);
        this.workout_form.plannedSessionName = session.name || null;
        this.workout_form.plannedTargets = copyPlan(session.lines.map(line => ({exerciseName: line.exerciseName, exerciseDescription: line.exerciseDescription, trackingMode: line.trackingMode, exerciseType: line.exerciseType, cardioMetric: line.cardioMetric, stretchingUnit: line.stretchingUnit, segments: line.segments, supersetGroupId: line.supersetGroupId || undefined})));
        this.workout_form.saunaSession = !!session.saunaSession;
        this.workout_form.saunaRoundsMinutes = [...(session.saunaRoundsMinutes || [])];
        this.workout_form.plannedSaunaRoundsMinutes = session.saunaSession ? [...session.saunaRoundsMinutes] : null;
      } else {
        this.workout_form.lines = this.formFromWorkout(source.workout, targetDate, '', null).lines;
        this.workout_form.plannedSessionName = null;
        this.workout_form.plannedTargets = null;
        this.workout_form.saunaSession = source.workout.saunaSession;
        this.workout_form.saunaRoundsMinutes = [...source.workout.saunaRoundsMinutes];
        this.workout_form.plannedSaunaRoundsMinutes = null;
      }
      this.collapsedExerciseGroups = {
        [ExerciseType.WARM_UP]: !this.workout_form.lines.some(line => line.exerciseType === ExerciseType.WARM_UP),
        TRAINING_STRENGTH: !this.workout_form.lines.some(line => this.lineGroupKey(line) === 'TRAINING_STRENGTH'),
        TRAINING_CARDIO: !this.workout_form.lines.some(line => this.lineGroupKey(line) === 'TRAINING_CARDIO'),
        [ExerciseType.STRETCHING]: !this.workout_form.lines.some(line => line.exerciseType === ExerciseType.STRETCHING)
      };
      if (!this.planning) this.workout_form.note = '';
      this.workout_errors = {};
      this.loadExerciseRecordContext();
    },
    preloadWorkoutLabel(workout) {
      const lines = [...workout.lines].sort((left, right) => left.position - right.position);
      const exerciseCount = lines.filter(line => line.exerciseType === ExerciseType.TRAINING).length;
      const date = `${dayjs(workout.workoutDate).format('ddd')}, ${workout.workoutDateFormat}`;
      const title = `${date} - ${workout.summary()}`;
      const sameDay = this.preload_workouts.filter(item => dayjs(item.workoutDate).isSame(workout.workoutDate, 'day'));
      const time = workout.startTime ? ` · ${workout.startTime.slice(0, 5)}` : '';
      const session = sameDay.length > 1 ? ` · Session ${sameDay.findIndex(item => item.id === workout.id) + 1}` : '';
      return `${title} (${exerciseCount} ${exerciseCount === 1 ? 'exercise' : 'exercises'})${time}${session}`;
    },
    async loadPlanningPreloads() {
      this.planningPreloadsLoading = true;
      this.planningPreloadsError = '';
      try { this.preload_workouts = await workoutService.get_preloads(new Date()); }
      catch (e) { this.planningPreloadsError = e.message; }
      finally { this.planningPreloadsLoading = false; }
    },
    async loadPreloadWorkouts(generation = this.formGeneration) {
      const request = ++this.preloadsGeneration;
      const date = this.workout_form.workoutDate;
      this.preloadDate = dayjs(date).format('YYYY-MM-DD');
      this.previousLoading = true;
      this.previousError = '';
      try {
        const workouts = await workoutService.get_preloads(date);
        if (generation === this.formGeneration && request === this.preloadsGeneration) this.preload_workouts = workouts;
      } catch (error) {
        if (generation === this.formGeneration && request === this.preloadsGeneration) this.previousError = error.message;
      } finally {
        if (generation === this.formGeneration && request === this.preloadsGeneration) this.previousLoading = false;
      }
    },
    async loadActivePlan(generation = this.formGeneration) {
      this.planLoading = true;
      this.planError = '';
      try {
        const plan = await workoutPlanService.current();
        if (generation === this.formGeneration) this.active_plan = plan;
      } catch (error) {
        if (generation === this.formGeneration) this.planError = error.message;
      } finally {
        if (generation === this.formGeneration) this.planLoading = false;
      }
    },
    planSessionTitle(session, index) { return session.name || session.lines.find(line => (line.exerciseType || this.exercises.find(exercise => exercise.id === line.exerciseId)?.exerciseType) === ExerciseType.TRAINING)?.exerciseName || session.lines[0]?.exerciseName || (session.saunaSession ? i18nText('Sauna') : i18nText('Session {0}', index + 1)); },
    toggleSauna() {
      if (this.workout_form.saunaSession) {
        if (!this.workout_form.saunaRoundsMinutes.length) this.workout_form.saunaRoundsMinutes = [null];
        if (this.workout_form.lines.length === 1 && !this.workout_form.lines[0].exerciseId) this.workout_form.lines = [];
      } else {
        this.workout_form.saunaRoundsMinutes = [];
        if (!this.workout_form.lines.length) this.addLine(ExerciseType.TRAINING);
      }
      this.workout_errors.saunaRoundsMinutes = null;
    },
    planLines(date, session) {
      return this.formFromWorkout({lines: session.lines.map(line => ({...line, sets: line.segments, intervals: line.segments}))}, date, '', null).lines;
    },
    addLine(exerciseType, trackingMode = null) {
      const line = {
        localId: nextId(),
        collapsed: false,
        exerciseName: '',
        exerciseId: null,
        exerciseDescription: '',
        trackingMode,
        stretchingUnit: exerciseType === ExerciseType.STRETCHING ? 'BREATHS' : 'SECONDS',
        exerciseType,
        calories: null,
        averageHeartRate: null,
        segments: [],
        error: null
      };
      this.insertLines(exerciseType, [line]);
    },
    insertLines(exerciseType, added) {
      const lines = this.workout_form.lines;
      const lastMatchingIndex = lines.findLastIndex(line => line.exerciseType === exerciseType);
      const types = [ExerciseType.WARM_UP, ExerciseType.TRAINING, ExerciseType.STRETCHING];
      const nextTypeIndex = lines.findIndex(line => types.indexOf(line.exerciseType) > types.indexOf(exerciseType));
      const index = lastMatchingIndex >= 0 ? lastMatchingIndex + 1 : nextTypeIndex >= 0 ? nextTypeIndex : lines.length;
      lines.splice(index, 0, ...added);
      if (added.length) {
        if (added[0].exerciseType === ExerciseType.TRAINING) this.collapsedExerciseGroups.TRAINING_PARENT = false;
        this.collapsedExerciseGroups[this.lineGroupKey(added[0])] = false;
        this.$nextTick(() => document.getElementById(`workout-line-${added[0].localId}`).scrollIntoView({behavior: 'smooth', block: 'center'}));
      }
    },
    requestGroupRemoval(group, phase = group) {
      const superset = group.categoryKey === null;
      const members = superset ? group.lines : this.exerciseGroups.filter(candidate => candidate.categoryKey === group.categoryKey)
          .flatMap(candidate => candidate.parent ? candidate.children.flatMap(child => child.lines) : candidate.lines);
      this.groupRemoval = {
        key: group.key, phaseKey: phase.key, ids: members.map(({line}) => line.localId),
        heading: i18nText(superset ? 'Remove {0}?' : 'Remove all from {0}?', group.label),
        action: i18nText(superset ? 'Remove superset' : 'Remove all')
      };
    },
    async closeGroupRemoval(remove) {
      const {key, phaseKey, ids} = this.groupRemoval;
      if (remove) {
        const removed = new Set(ids);
        this.workout_form.lines = this.workout_form.lines.filter(line => !removed.has(line.localId));
        this.selectedSupersetIds = this.selectedSupersetIds.filter(id => !removed.has(id));
      }
      this.groupRemoval = null;
      await this.$nextTick();
      const trigger = document.getElementById(`workout-remove-${key}`);
      const toggle = document.getElementById(`workout-phase-toggle-${phaseKey}`);
      (trigger || toggle || document.querySelector('#workout-form .workout-exercise-group-toggle'))?.focus();
    },
    removeLine(index) {
      const groupId = this.workout_form.lines[index].supersetGroupId;
      this.workout_form.lines.splice(index, 1);
      if (groupId && this.workout_form.lines.filter(line => line.supersetGroupId === groupId).length < 2) this.ungroup(groupId);
    },
    canMoveLine(index, offset) { const category = this.lineGroupKey(this.workout_form.lines[index]); const lines = this.workout_form.lines.filter(line => this.lineGroupKey(line) === category); return lines.indexOf(this.workout_form.lines[index]) + offset >= 0 && lines.indexOf(this.workout_form.lines[index]) + offset < lines.length; },
    moveLine(index, groupKey, offset) {
      const groupLines = this.workout_form.lines.filter(line => this.lineGroupKey(line) === groupKey);
      const current = groupLines.indexOf(this.workout_form.lines[index]);
      const neighbor = groupLines[current + offset];
      const [line] = this.workout_form.lines.splice(index, 1);
      const neighborIndex = this.workout_form.lines.indexOf(neighbor);
      this.workout_form.lines.splice(neighborIndex + (offset > 0 ? 1 : 0), 0, line);
    },
    async onExerciseChanged(line) {
      const exercise = this.exercises.find(item => item.id === line.exerciseId);
      line.guidedLineKey = undefined;
      line.exerciseDurationSeconds = null;
      line.stretchingUnit = exercise?.exerciseType === ExerciseType.STRETCHING ? 'BREATHS' : 'SECONDS';
      line.exerciseName = exercise?.name || '';
      line.trackingMode = exercise?.trackingMode || null;
      line.cardioMetric = exercise?.cardioMetric || null;
      line.exerciseType = exercise?.exerciseType || line.exerciseType;
      if (line.exerciseType === ExerciseType.TRAINING) this.collapsedExerciseGroups.TRAINING_PARENT = false;
      this.collapsedExerciseGroups[this.lineGroupKey(line)] = false;
      line.exerciseDescription = exercise?.description || '';
      line.calories = line.trackingMode === ExerciseTrackingMode.CARDIO ? line.calories : null;
      line.averageHeartRate = line.trackingMode === ExerciseTrackingMode.CARDIO ? line.averageHeartRate : null;
      line.segments = [];
      if (line.trackingMode) {
        this.addSegment(line);
        await this.ensureExerciseRecords(line.exerciseId);
      }
    },
    async loadExerciseRecordContext() {
      if (this.planning) return;
      const lines = this.workout_form.lines.filter(line => this.exercises.find(exercise => exercise.id === line.exerciseId)?.exerciseType === ExerciseType.TRAINING && this.exercise_records[line.exerciseId] === undefined);
      if (lines.length) this.exercise_records = {...this.exercise_records, ...await loadWorkoutRecordContext(lines.map(line => ({...line, exerciseType: ExerciseType.TRAINING})))};
    },
    async ensureExerciseRecords(exerciseId) {
      if (this.planning) return;
      const exercise = this.exercises.find(item => item.id === exerciseId);
      if (exercise?.exerciseType !== ExerciseType.TRAINING) {
        return;
      }
      if (this.exercise_records[exerciseId] === undefined) {
        const records = await loadWorkoutRecordContext([{exerciseId, exerciseType: exercise.exerciseType}]);
        this.exercise_records = {...this.exercise_records, ...records};
      }
    },
    recordsForLine(line) { return recordsForLine(this.exercise_records, line); },
    metricRecords(line, metric) { return metricRecords(this.exercise_records, line, metric); },
    loadMetricRecords(line) { return loadMetricRecords(this.exercise_records, line); },
    segmentMetricRecords(line, segment, metric) { return segmentMetricRecords(this.exercise_records, line, segment, metric); },
    changeStretchingUnit(line) {
      line.segments.forEach(segment => { segment.durationMinutes = 0; segment.durationRemainder = 0; segment.breaths = null; segment.error = null; });
    },
    addSegment(line) {
      if (line.supersetGroupId) {
        this.workout_form.lines.filter(member => member.supersetGroupId === line.supersetGroupId).forEach(member => this.addSingleSegment(member));
        return;
      }
      this.addSingleSegment(line);
    },
    addSingleSegment(line) {
      const previous = line.segments[line.segments.length - 1];
      line.segments.push({
        localId: nextId(),
        pendingGuided: !!this.timerDraft?.form.recordingKey,
        repetitions: previous?.repetitions ?? null,
        breaths: previous?.breaths ?? null,
        durationMinutes: previous?.durationMinutes ?? 0,
        durationRemainder: line.trackingMode === ExerciseTrackingMode.CARDIO ? 0 : (previous?.durationRemainder ?? 0),
        weight: line.trackingMode === ExerciseTrackingMode.CARDIO || line.exerciseType === ExerciseType.STRETCHING ? null : previous?.weight ?? null,
        speedKph: previous?.speedKph ?? null,
        cadenceRpm: previous?.cadenceRpm ?? null,
        distanceKm: previous?.distanceKm ?? null,
        inclinePercent: previous?.inclinePercent ?? null,
        resistanceLevel: previous?.resistanceLevel ?? null,
        error: null
      });
    },
    moveSegment(line, index, delta) {
      const members = line.supersetGroupId ? this.workout_form.lines.filter(member => member.supersetGroupId === line.supersetGroupId) : [line];
      const next = index + delta;
      members.forEach(({segments}) => {
        if (Math.max(index, next) < segments.length) [segments[index], segments[next]] = [segments[next], segments[index]];
      });
    },
    removeSegment(line, index) {
      if (line.supersetGroupId) this.workout_form.lines.filter(member => member.supersetGroupId === line.supersetGroupId).forEach(member => member.segments.splice(index, 1));
      else line.segments.splice(index, 1);
    },
    supersetRoundCount(groupId) {
      const members = this.workout_form.lines.filter(line => line.supersetGroupId === groupId);
      return Math.max(...members.map(line => line.segments.length));
    },
    groupSelectedAsSuperset() {
      const lines = this.selectedSupersetLines;
      if (lines.length < 2 || !this.selectedSupersetIsContiguous || !this.selectedSupersetCountsMatch) return;
      [...new Set(lines.map(line => line.supersetGroupId).filter(Boolean))].forEach(id => this.ungroup(id));
      const id = crypto.randomUUID();
      lines.forEach(line => { line.supersetGroupId = id; });
      this.selectedSupersetIds = [];
    },
    ungroup(groupId) { this.workout_form.lines.filter(line => line.supersetGroupId === groupId).forEach(line => { line.supersetGroupId = null; }); },
    supersetIndexes(groupId) { return this.workout_form.lines.map((line, index) => line.supersetGroupId === groupId ? index : -1).filter(index => index >= 0); },
    canMoveSuperset(groupId, offset) { const indexes = this.supersetIndexes(groupId); return offset < 0 ? indexes[0] > 0 : indexes.at(-1) < this.workout_form.lines.length - 1; },
    moveSuperset(groupId, offset) {
      const lines = this.workout_form.lines, indexes = this.supersetIndexes(groupId), start = indexes[0], size = indexes.length;
      const adjacentIndex = offset < 0 ? start - 1 : start + size;
      const adjacentGroupId = lines[adjacentIndex]?.supersetGroupId;
      const adjacentSize = adjacentGroupId ? this.supersetIndexes(adjacentGroupId).length : 1;
      const destination = offset < 0 ? start - adjacentSize : start + adjacentSize;
      const block = lines.splice(start, size);
      lines.splice(destination, 0, ...block);
    },
    availableExercises(line) {
      const usedIds = new Set(this.workout_form.lines.map(item => item.exerciseId).filter(Boolean));
      if (line.exerciseId) {
        usedIds.delete(line.exerciseId);
      }
      return this.exercises.filter(exercise => exercise.exerciseType === line.exerciseType
        && (!this.workout_form.saunaSession || exercise.exerciseType === ExerciseType.STRETCHING || exercise.id === line.exerciseId)
        && (!line.trackingMode || line.exerciseId || exercise.trackingMode === line.trackingMode)
        && !usedIds.has(exercise.id));
    },
    async startTimer(key) {
      this.timerError = '';
      try {
        if (this.workout_form.breakdown && this.durationPhases.some(phase => !Number.isInteger(this.workout_form[phase.key]) || this.workout_form[phase.key] < 0)) {
          this.timerError = i18nText('Enter all four phase durations, using zero for skipped phases.');
          return;
        }
        if (!this.timerDraft) {
          if (this.timerState.draft) { this.close_modal(); resumeTimer(); return; }
          if (this.workout_form.durationMinutes != null && (!this.workout_form.breakdown || this.sessionDuration !== this.workout_form.durationMinutes)) {
            this.timerError = i18nText('Split the existing total into phase minutes before starting a timer; keep the same total.');
            return;
          }
          if (!await openTimerEditor(this.timerEditor)) {
            this.timerError = i18nText('This timed workout is open in another tab. Close it there first.');
            return;
          }
          if (this.timerState.draft) { this.close_modal(); resumeTimer(); return; }
          if (!this.workout_form.id) {
            this.workout_form.workoutDate = new Date();
            this.workout_form.startTime = new Date();
          }
          this.workout_form.breakdown = true;
          this.durationPhases.forEach(phase => { this.workout_form[phase.key] ??= 0; });
          this.workout_form.legacyTiming = this.legacyTiming;
          createTimerDraft(this.workout_form);
        }
        startPhase(key);
        this.syncTimerMinutes();
      } catch (error) { this.timerError = error.message; }
    },
    stopTimer() { stopPhase(); this.syncTimerMinutes(); },
    syncTimerMinutes() {
      this.durationPhases.forEach(({key}) => { this.workout_form[key] = Math.ceil(this.timerDraft.elapsed[key] / 60000); });
    },
    changePhaseMinutes(key, value) {
      this.workout_form[key] = value;
      this.workout_errors.durationMinutes = null;
      if (this.timerDraft && Number.isInteger(value) && value >= 0) setPhaseMinutes(key, value);
    },
    startDateTime() {
      return new Date(this.workout_form.workoutDate.getFullYear(), this.workout_form.workoutDate.getMonth(), this.workout_form.workoutDate.getDate(), this.workout_form.startTime.getHours(), this.workout_form.startTime.getMinutes());
    },
    setEndTime(value) {
      this.workout_form.endTime = value;
      this.workout_form.endTimeManual = !!value;
      this.workout_errors.endTime = null;
    },
    endTimeInputProps() {
      return {'aria-invalid': !!this.workout_errors.endTime, 'aria-describedby': this.workout_errors.endTime ? 'workout-end-time-help workout-end-time-error' : 'workout-end-time-help'};
    },
    toggleDurationBreakdown() {
      this.workout_errors.durationMinutes = null;
      if (this.workout_form.breakdown) this.durationPhases.forEach(phase => { this.workout_form[phase.key] = 0; });
      if (!this.workout_form.breakdown) {
        const values = this.durationPhases.map(phase => this.workout_form[phase.key]);
        this.workout_form.durationMinutes = values.some(value => value === null) ? null : values.reduce((sum, value) => sum + value, this.saunaDuration);
        this.durationPhases.forEach(phase => { this.workout_form[phase.key] = null; });
      }
    },
    validationAttrs(error, id) { return {'aria-invalid': !!error, 'aria-describedby': error ? id : null}; },
    segmentErrorField(line) { return line.stretchingUnit === 'BREATHS' ? 'breaths' : line.trackingMode === ExerciseTrackingMode.REPS ? 'repetitions' : 'minutes'; },
    async showValidationFailure(summary) {
      await this.$nextTick();
      const error = document.getElementById('workout-form').querySelector('[data-workout-error]');
      this.$toast.add({severity: 'error', summary, detail: error.textContent, life: 6000});
      document.getElementById(error.dataset.errorTarget).focus({preventScroll: true});
      error.scrollIntoView({behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth', block: 'center'});
    },
    retainsGuidedSuperset(groupId, members) {
      const original = this.workout.lines.filter(line => line.supersetGroupId === groupId);
      return original.length === members.length && members.every(member => {
        const line = original.find(candidate => candidate.guidedLineKey === member.guidedLineKey);
        if (!line || line.exerciseId !== member.exerciseId || line.segments.length !== member.segments.length) return false;
        const segmentKeys = new Set(line.segments.map(set => set.guidedSegmentKey));
        return member.segments.every(set => segmentKeys.has(set.guidedSegmentKey));
      });
    },
    validateWorkoutForm(summary = i18nText('Workout not saved'), continueManually = false) {
      const errors = {};
      if (!this.planning && this.validateTiming) {
        if (this.workout_form.breakdown && this.durationPhases.some(phase => !Number.isInteger(this.workout_form[phase.key]) || this.workout_form[phase.key] < 0)) {
          errors.durationMinutes = i18nText('Enter all four duration values, using zero for phases you skipped');
        } else if ((this.workout_form.breakdown || this.sessionDuration !== null) && (!Number.isInteger(this.sessionDuration) || this.sessionDuration <= 0 || this.sessionDuration > 2147483647)) {
          errors.durationMinutes = i18nText('Duration must be a positive whole number of minutes');
        }
      }
      if (!this.planning && !this.guided_edit && !this.workout_form.workoutDate) {
        errors.workoutDate = i18nText('Date is required');
      }
      if ((this.workout_form.note || '').length > 500) {
        errors.note = i18nText('Note cannot be longer than 500 characters');
      }
      if (this.saunaRoundsError) errors.saunaRoundsMinutes = this.saunaRoundsError;
      if (!this.planning && this.validateTiming && this.sessionDuration !== null && this.sessionDuration < this.saunaDuration) errors.durationMinutes = i18nText('Duration cannot be shorter than sauna rounds');
      if (this.validateTiming && this.endTimeAvailable && this.workout_form.startTime) {
        const startInstant = madridInstant(this.startDateTime());
        const endInstant = this.preservingSourceEndTime ? this.workout_form.endTimeSource : this.effectiveEndTime && madridInstant(this.effectiveEndTime);
        if (!startInstant || !endInstant) errors.endTime = i18nText('Choose a valid end time for this date');
        else if (this.sessionDuration != null) {
          const shortfall = this.sessionDuration * 60000 - (new Date(endInstant).getTime() - new Date(startInstant).getTime());
          if (shortfall > 0 && !(this.preservingSourceEndTime && shortfall < 60000)) errors.endTime = i18nText('End time must be at least the full duration after the start');
        }
      }
      const canOmitAllExercises = !this.planning && (this.guided_edit || this.workout_form.plannedTargets != null);
      if (!this.workout_form.lines.length && !this.workout_form.saunaSession && !canOmitAllExercises) {
        errors.lines = i18nText('Add at least one exercise');
      }
      const usedIds = new Set();
      for (const line of this.workout_form.lines) {
        line.error = null;
        line.errorField = null;
        if (!line.exerciseId) {
          line.error = i18nText('Exercise is required');
          line.errorField = 'exercise';
          continue;
        }
        if (usedIds.has(line.exerciseId)) {
          line.error = i18nText('Exercise cannot be repeated in the same workout');
          line.errorField = 'exercise';
        }
        usedIds.add(line.exerciseId);
        if (line.segments.length === 0) {
          line.error = line.trackingMode === ExerciseTrackingMode.CARDIO ? i18nText('Add at least one interval') : i18nText('Add at least one set');
          line.errorField = null;
        }
        for (const segment of line.segments) {
          segment.error = this.validateSegment(line, segment);
        }
      }
      if (this.guided_edit && !this.guided_review || this.workout_form.plannedTargets == null) {
        const groupIds = new Set(this.workout_form.lines.map(line => line.supersetGroupId).filter(Boolean));
        for (const groupId of groupIds) {
          const members = this.workout_form.lines.filter(line => line.supersetGroupId === groupId);
          if (members.length >= 2 && members.every(line => line.segments.length === members[0].segments.length)) continue;
          if (continueManually && this.retainsGuidedSuperset(groupId, members)) continue;
          for (const line of members) {
            line.error = i18nText('Superset exercises need the same number of sets or intervals');
            line.errorField = null;
          }
        }
      }
      for (const line of this.workout_form.lines) {
        if (line.error || line.segments.some(segment => segment.error)) {
          line.collapsed = false;
          this.collapsedExerciseGroups[line.supersetGroupId || this.lineGroupKey(line)] = false;
          if (line.exerciseType === ExerciseType.TRAINING) this.collapsedExerciseGroups.TRAINING_PARENT = false;
        }
      }
      this.workout_errors = errors;
      const valid = Object.keys(errors).length === 0
          && this.workout_form.lines.every(line => !line.error)
          && this.workout_form.lines.every(line => line.segments.every(segment => !segment.error));
      if (!valid) this.showValidationFailure(summary);
      return valid;
    },
    validateSegment(line, segment) {
      if (segment.skipped) return null;
      if (line.stretchingUnit === 'BREATHS') return Number.isInteger(segment.breaths) && segment.breaths > 0 ? null : i18nText('Enter a positive breath count');
      const duration = this.toDurationSeconds(segment);
      if (line.trackingMode === ExerciseTrackingMode.REPS) {
        if (!segment.repetitions || segment.repetitions < 1) {
          return i18nText('Repetitions are required');
        }
      }
      if (line.trackingMode === ExerciseTrackingMode.SECONDS || line.trackingMode === ExerciseTrackingMode.CARDIO) {
        if (duration <= 0) {
          return i18nText('Duration is required');
        }
      }
      return null;
    },
    toDurationSeconds(segment) {
      return (segment.durationMinutes || 0) * 60 + (segment.durationRemainder || 0);
    },
    buildWorkoutTiming() {
      const workout = {};
      workout.startTime = this.workout_form.startTime ? dayjs(this.workout_form.startTime).format('HH:mm') : null;
      let {warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes} = this.workout_form;
      if (!this.guided_review && !this.workout_form.recordingKey && this.recordedCardioMinutes !== null) {
        if (!this.workout_form.breakdown) {
          warmUpMinutes = 0;
          trainingMinutes = Math.max(0, (this.workout_form.durationMinutes || 0) - this.recordedCardioMinutes);
          stretchingMinutes = 0;
        }
        cardioMinutes = Math.max(cardioMinutes || 0, this.recordedCardioMinutes);
      }
      workout.durationMinutes = warmUpMinutes === null ? this.sessionDuration : warmUpMinutes + trainingMinutes + stretchingMinutes + (cardioMinutes ?? 0) + this.saunaDuration;
      Object.assign(workout, {warmUpMinutes, trainingMinutes, stretchingMinutes, cardioMinutes});
      if (this.preservingSourceEndTime) {
        workout.endTime = this.workout_form.endTimeSource;
      } else {
        workout.endTime = this.effectiveEndTime ? madridInstant(this.effectiveEndTime) : null;
      }
      return workout;
    },
    buildWorkoutPayload(lines = this.buildWorkoutLines()) {
      const workout = new Workout();
      workout.id = this.workout_form.id;
      workout.plannedSessionName = this.workout_form.plannedSessionName || null;
      workout.plannedTargets = this.workout_form.plannedTargets;
      workout.saunaSession = this.workout_form.saunaSession;
      workout.saunaRoundsMinutes = this.workout_form.saunaSession ? [...this.workout_form.saunaRoundsMinutes] : [];
      workout.plannedSaunaRoundsMinutes = this.workout_form.plannedSaunaRoundsMinutes;
      workout.workoutDate = this.workout_form.workoutDate;
      workout.note = this.workout_form.note || null;
      if (!this.planning) Object.assign(workout, this.buildWorkoutTiming());
      workout.lines = lines;
      return {...workout.toObject(), recordingKey: this.workout_form.recordingKey};
    },
    buildWorkoutLines() {
      return this.workout_form.lines.map(line => ({
        exerciseId: line.exerciseId,
        exerciseType: line.exerciseType,
        supersetGroupId: line.supersetGroupId || undefined,
        ...(this.planning ? {restSeconds: line.restSeconds ?? null} : {}),
        stretchingUnit: line.stretchingUnit ?? 'SECONDS',
        calories: line.trackingMode === ExerciseTrackingMode.CARDIO ? line.calories : null,
        averageHeartRate: line.trackingMode === ExerciseTrackingMode.CARDIO ? line.averageHeartRate : null,
        exerciseDurationSeconds: this.planning ? null : line.exerciseDurationSeconds,
        segments: line.segments.map(segment => ({
          repetitions: segment.skipped ? null : line.trackingMode === ExerciseTrackingMode.REPS ? segment.repetitions : null,
          durationSeconds: segment.skipped || line.trackingMode === ExerciseTrackingMode.REPS || line.stretchingUnit === 'BREATHS' ? null : this.toDurationSeconds(segment),
          breaths: segment.skipped || line.stretchingUnit !== 'BREATHS' ? null : segment.breaths,
          weight: segment.skipped || line.trackingMode === ExerciseTrackingMode.CARDIO || line.exerciseType === ExerciseType.STRETCHING ? null : segment.weight,
          speedKph: segment.skipped || line.trackingMode !== ExerciseTrackingMode.CARDIO ? null : segment.speedKph,
          cadenceRpm: segment.skipped || line.trackingMode !== ExerciseTrackingMode.CARDIO ? null : segment.cadenceRpm,
          distanceKm: segment.skipped || line.trackingMode !== ExerciseTrackingMode.CARDIO ? null : segment.distanceKm,
          inclinePercent: segment.skipped || line.trackingMode !== ExerciseTrackingMode.CARDIO ? null : segment.inclinePercent,
          resistanceLevel: segment.skipped || line.trackingMode !== ExerciseTrackingMode.CARDIO ? null : segment.resistanceLevel,
          skipped: segment.skipped
        }))
      }));
    },
    async saveWorkout() {
      if (this.saving || this.returningToGuided || this.timerRunning) return;
      this.saving = true;
      try {
        if (!this.validateWorkoutForm()) {
          return;
        }
        if (this.planning) {
          const payload = this.buildWorkoutPayload();
          const lines = payload.lines.map((line, index) => ({...line, exerciseName: this.workout_form.lines[index].exerciseName, exerciseDescription: this.workout_form.lines[index].exerciseDescription, trackingMode: this.workout_form.lines[index].trackingMode}));
          this.$emit('onSave', {plannedSessionName: this.workout_form.plannedSessionName, note: payload.note, lines, saunaSession: payload.saunaSession, saunaRoundsMinutes: payload.saunaRoundsMinutes});
          this.close_modal();
          return;
        }
        const retireSavedTimer = onTimerSaved(this.timerEditor);
        const generation = this.formGeneration;
        const payload = this.buildWorkoutPayload();
        let saved;
        try {
          saved = await workoutService.save(payload);
        } catch (e) {
          this.$log.error(e);
          this.$toast.add({severity: 'error', summary: i18nText('Workout not saved'), detail: e.message, life: 6000});
          return;
        }
        retireSavedTimer();
        if (generation !== this.formGeneration) return;
        const created = !payload.id;
        this.$toast.add({severity:'success', summary: i18nText('Workout saved'), life: 3000});
        this.close_modal();
        this.$emit('onSave', saved, created);
        if (created) await openSavedWorkout(this.$router, saved);
      } finally {
        this.saving = false;
      }
    },
    submitGuidedEdit(continueManually) {
      if (!this.validateWorkoutForm(i18nText('Workout not applied'), continueManually)) return;
      const form = {...this.workout_form, estimatedSecondsPerSetByLine: this.catalogSetEstimates(this.workout_form.lines), timing: this.reviewTimingChanged ? this.buildWorkoutTiming() : null};
      this.$emit(continueManually ? 'onContinueManually' : 'onApply', JSON.parse(JSON.stringify(form)));
      if (!continueManually) this.close_modal();
    },
    close_modal() {
      this.retireForm();
      this.starterSourceOverlays = {previous: false, planned: false};
      this.showEditorAfterStarter = false;
      this.starterVisible = false;
      if (this.timerDraft) saveTimerForm(this.workout_form);
      closeTimerEditor(this.timerEditor);
      this.display_modal = false;
      this.workout_form = buildEmptyWorkoutForm(this.initial_date);
      this.selected_preload_workout_id = null;
      this.workout_errors = {};
      this.$emit('onClose');
    },
    handleError(e) {
      if (this.guided_transfer) {
        closeTimerEditor(this.timerEditor);
        this.$emit('onTransferFailed', i18nText('The manual editor could not be opened. Your guided workout is unchanged.'));
        this.close_modal();
        return;
      }
      this.$log.error(e);
      this.$toast.add({severity:'error', summary: i18nText('Failed'), detail: e.message || e, life: 4000});
    }
  }
}

function nextId() {
  nextLocalId += 1;
  return nextLocalId;
}

function buildEmptyWorkoutForm(initialDate) {
  return {
    workoutDate: initialDate ? new Date(initialDate) : new Date(),
    note: '',
    plannedSessionName: null,
    plannedTargets: null,
    saunaSession: false,
    saunaRoundsMinutes: [],
    plannedSaunaRoundsMinutes: null,
    startTime: null,
    endTime: null,
    endTimeManual: false,
    endTimeSource: null,
    durationMinutes: null,
    warmUpMinutes: null,
    trainingMinutes: null,
    stretchingMinutes: null,
    cardioMinutes: null,
    breakdown: false,
    lines: []
  };
}
</script>

<style scoped>
.workout-forecast + .p-fluid { padding-top: .85rem; }
.workout-breakdown-toggle { display: flex; align-items: center; gap: .5rem; }
.workout-sauna-toggle { display: flex; align-items: center; gap: .5rem; }
.superset-controls { display: grid; justify-items: start; gap: .4rem; margin-bottom: 1rem; }
.superset-label { display: flex; align-items: center; flex-wrap: wrap; gap: .5rem; margin: 0 0 .5rem; color: #075985; font-weight: 600; }
.superset-label > span { padding: .15rem .5rem; border-radius: 999px; background: #e0f2fe; }
.superset-select { width: 1.25rem; height: 1.25rem; margin: 0 .25rem; accent-color: var(--primary-color); }

.workout-preload { width: 100%; }
.workout-preload :deep(.p-dropdown-label), .workout-preload-option { white-space: normal; overflow-wrap: anywhere; }
.workout-exercise-picker { width: 100%; }
.workout-exercise-option { display: flex; align-items: center; gap: .5rem; min-width: 0; white-space: normal; }
.workout-exercise-option img { width: 64px; height: 64px; flex-shrink: 0; object-fit: contain; border: 1px solid #d6d6d6; border-radius: 4px; background: white; padding: 2px; }
.workout-exercise-option > span { overflow-wrap: anywhere; }

.workout-exercise-group { display: block; margin-bottom: 1.5rem; }
.workout-phase-header, .workout-subgroup-header { display: flex; align-items: center; gap: .5rem; }
.workout-phase-header { margin-bottom: .75rem; }
.workout-exercise-group-heading { flex: 1; min-width: 0; margin: 0; font-size: 1rem; }
.workout-exercise-group-toggle {
  display: flex;
  align-items: center;
  gap: .75rem;
  width: 100%;
  min-width: 0;
  padding: .6rem .75rem;
  color: inherit;
  text-align: left;
  border: 1px solid #d6d6d6;
  border-radius: 999px;
  background: #f8fafc;
}
.workout-exercise-group-toggle:focus-visible { outline: 2px solid var(--primary-color); outline-offset: 3px; }
.workout-exercise-group-identity { display: flex; align-items: center; gap: .6rem; min-width: 0; flex: 1; }
.workout-exercise-group-icon { display: grid; flex: 0 0 2rem; width: 2rem; height: 2rem; place-items: center; color: #4b5563; border-radius: 50%; background: #e5e7eb; }
.workout-exercise-group-label { display: grid; min-width: 0; }
.workout-exercise-group-label small { color: #6b7280; font-size: .7rem; font-weight: 700; letter-spacing: .08em; text-transform: uppercase; }
.workout-exercise-group-label strong { overflow-wrap: anywhere; }
.workout-exercise-group-count { flex: 0 0 auto; min-width: 2rem; padding: .25rem .5rem; color: #374151; font-size: .85rem; font-weight: 700; line-height: 1.2; text-align: center; border-radius: 999px; background: #e5e7eb; }
.workout-exercise-group-chevron { flex: 0 0 auto; color: #6b7280; }
.workout-exercise-group--primary .workout-exercise-group-toggle { min-height: 4rem; padding: .7rem .85rem; color: #075985; border: 1px solid #7dd3fc; border-left: 4px solid #007ad9; border-radius: 8px; background: #e0f2fe; }
.workout-exercise-group--primary .workout-exercise-group-icon { color: white; background: #007ad9; }
.workout-exercise-group--primary .workout-exercise-group-label small, .workout-exercise-group--primary .workout-exercise-group-chevron { color: #0369a1; }
.workout-exercise-group--primary .workout-exercise-group-count { color: #075985; border: 1px solid #7dd3fc; background: white; }
.workout-exercise-group-lines > :last-child { margin-bottom: 0 !important; }
.workout-exercise-subgroup { margin: .25rem 0 .75rem; }
.workout-exercise-subgroup-heading { flex: 1; min-width: 0; margin: 0; font-size: .95rem; }
.workout-exercise-subgroup-toggle { display: flex; align-items: center; gap: .65rem; width: 100%; min-width: 0; padding: .45rem .6rem; color: #374151; text-align: left; border: 1px solid #e5e7eb; border-radius: 6px; background: #f8fafc; }
.workout-exercise-subgroup-toggle:focus-visible { outline: 2px solid var(--primary-color); outline-offset: 2px; }
.workout-exercise-subgroup-icon { display: grid; flex: 0 0 1.6rem; width: 1.6rem; height: 1.6rem; place-items: center; color: #4b5563; border-radius: 50%; background: #e5e7eb; }
.workout-exercise-subgroup-count { flex: 0 0 auto; min-width: 1.75rem; padding: .2rem .45rem; color: #374151; font-size: .8rem; font-weight: 700; text-align: center; border-radius: 999px; background: #e5e7eb; }
.workout-exercise-subgroup-lines { padding-top: .6rem; }

.stretching-notice { overflow-wrap: anywhere; }
.workout-line-card {
  border: 1px solid #d6d6d6;
  border-radius: 6px;
  padding: 16px;
}
.segment-card {
  border: 1px solid #ececec;
  border-radius: 6px;
  padding: 12px;
  background: #fafafa;
}
.field-record-context {
  color: #075f46;
  display: grid;
  gap: 0.2rem;
  margin-top: 0.4rem;
  font-size: 0.85rem;
  font-weight: 600;
}
.workout-line-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.workout-line-card > .workout-line-header { flex-wrap: wrap; }
.workout-line-toggle {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1 1 12rem;
  text-align: left;
  color: inherit;
}
.workout-line-toggle strong {
  overflow-wrap: anywhere;
}
.workout-line-toggle:focus-visible {
  outline: 2px solid var(--primary-color);
  outline-offset: 3px;
}
.workout-line-content {
  margin-top: 12px;
}
.interval-timing-summary {
  white-space: nowrap;
}

.workout-line-actions {
  flex-shrink: 0;
}
.workout-textarea {
  width: 100%;
  resize: vertical;
}
.workout-editor-actions--guided { display: flex; flex-wrap: wrap; }
.workout-editor-actions--guided > .p-button { flex: 1 1 max-content; min-width: min-content; max-width: 100%; }
.workout-editor-actions--guided :deep(.p-button-label) { overflow-wrap: normal; }
.workout-add-line-actions {
  align-items: stretch;
  grid-template-columns: minmax(0, 1fr);
  max-width: none;
}
.workout-add-line-actions .p-button {
  justify-content: flex-start;
  width: 100%;
}
@media (max-width: 575px) {
  .workout-editor-actions--handoff { grid-template-columns: repeat(2, minmax(0, 1fr)); max-width: none; }
  .workout-editor-actions--handoff > .workout-editor-return-guided { grid-column: 1 / -1; grid-row: 1; }
  .workout-line-card {
    padding: 12px;
  }
  .segment-card {
    padding: 10px;
  }
}
</style>
