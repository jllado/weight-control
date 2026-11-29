<template>
  <section class="guided-workout-page" :aria-label="$t('Guided workout')">
    <header class="guided-page-header">
      <div><h1>{{ $t('Guided workout') }}</h1></div>
      <div class="guided-header-actions">
        <CompactAction v-if="session.visible && !session.lockError && session.guidedWorkoutState.draft" ref="workoutEditButton" icon="pi pi-pencil" :aria-label="$t('Edit workout')" :tooltip="$t('Edit workout')" :disabled="session.saving || session.guidedWorkoutState.editor !== session.editor" @click="session.openWorkoutEdit" />
        <CompactAction v-if="session.guidedWorkoutState.draft && !session.lockError" icon="pi pi-window-minimize" :aria-label="$t('Minimize')" aria-describedby="guided-minimize-description" :tooltip="actionHelp.minimize" :disabled="session.saving || session.guidedWorkoutState.editor !== session.editor" @click="session.minimize" />
        <CompactAction icon="pi pi-times" :aria-label="$t('Close')" aria-describedby="guided-close-description" :tooltip="actionHelp.close" :disabled="session.saving" @click="session.close" />
      </div>
      <span id="guided-minimize-description" class="p-hidden-accessible">{{ actionHelp.minimize }}</span>
      <span id="guided-close-description" class="p-hidden-accessible">{{ actionHelp.close }}</span>
    </header>
    <p v-if="!session.visible" role="status">{{ $t('Opening guided workout…') }}</p>
    <p v-else-if="session.lockError" role="alert" class="error">{{ session.lockError }}</p>
    <template v-else-if="session.guidedWorkoutState.draft">
      <div class="guided-screen-lock">
        <Checkbox inputId="guided-keep-screen-on" v-model="session.keepScreenOn" :binary="true" @change="session.updateKeepScreenOn" />
        <label for="guided-keep-screen-on">{{ $t('Keep screen on') }}</label>
        <Button id="guided-continue-manually" :label="$t('Continue manually')" icon="pi pi-pencil" class="p-button-text guided-manual-action" :loading="session.handingOff" :disabled="session.saving || session.handingOff || session.guidedWorkoutState.editor !== session.editor" @click="session.continueManually" />
        <span v-if="session.keepScreenOn && session.wakeLockMessage" role="status" aria-live="polite">{{ session.wakeLockMessage }}</span>
      </div>
      <p v-if="session.transferError" role="alert" class="error">{{ session.transferError }}</p>
      <p v-if="session.guidedWorkoutState.draft.workout.plannedSessionName" class="guided-session-name">{{ session.guidedWorkoutState.draft.workout.plannedSessionName }}</p>
      <WorkoutForecast v-if="session.finishAround" :seconds="session.remainingSeconds" :finish="session.finishAround" :finished="session.forecastFinished" />
      <section v-if="session.guidedTimer && session.steps.length" class="guided-timer" :aria-label="$t('Guided workout timer')">
        <div class="guided-status-row">
          <strong role="status" aria-live="polite">{{ session.currentStep ? session.phaseLabel : $t('Workout') }} · {{ session.timerStatus }}</strong>
          <span v-if="!session.reviewing" class="guided-progress" role="status">{{ session.progressLabel }}</span>
        </div>
      </section>
      <p v-else-if="!session.guidedTimer" class="guided-timing-note">{{ $t('This draft started before automatic timing. Finish it without phase times or start a new guided workout.') }}</p>
      <section v-else-if="!session.steps.length" class="guided-completion" :aria-label="$t('Guided workout completion')"><strong role="status">{{ session.timerStatus }}</strong></section>
      <p v-if="!session.reviewing && !session.guidedTimer" class="guided-progress" role="status">{{ session.progressLabel }}</p>
      <template v-if="!session.reviewing">
        <template v-if="session.currentStep">
          <p v-if="betweenRounds" class="guided-round-complete" role="status">{{ $t('Round complete') }}</p>
          <GuidedExerciseSummary :next="betweenRounds" :line="session.currentLine" :setIndex="session.currentStep.segmentIndex" :target="session.currentTarget" :plannedTarget="!!session.plannedSegment">
            <template #action><Button v-if="!betweenRounds" ref="editButton" :label="$t('Edit set')" class="p-button-outlined" @click="session.openEdit" /></template>
            <div v-if="(session.guidedTimer || session.restActive) && !session.preparationActive && !session.restDialog && !session.roundRestOffered" class="guided-clock-row">
              <div v-if="session.restActive || !session.restPrepared" class="guided-set-elapsed">
                <span>{{ session.actionClockLabel }}</span>
                <strong class="guided-set-clock" :class="clockStatus ? `guided-set-time-${clockStatus}` : null"
                  role="timer" aria-live="off" :aria-label="session.actionClock?.setElapsed ? $t('Set elapsed time') : session.actionClockLabel"
                  :aria-describedby="clockStatus ? 'guided-set-time-status' : null">{{ session.actionClockValue }}</strong>
                <small v-if="clockStatus" id="guided-set-time-status" role="status">{{ session.setTimeStatusLabel }}</small>
              </div>
              <span v-else role="status">{{ $t('Rest pending') }}</span>
              <Button v-if="session.guidedTimer" ref="phaseTimerButton" :label="session.guidedTimer.runningPhase ? $t('Pause') : $t('Resume')" :icon="session.guidedTimer.runningPhase ? 'pi pi-pause' : 'pi pi-play'" class="p-button-text" @click="session.toggleTimer" />
            </div>
          </GuidedExerciseSummary>
          <div v-if="session.roundRestOffered" class="guided-set-actions">
            <Button ref="restButton" :label="$t('Continue')" icon="pi pi-arrow-right" @click="continueRound" />
            <Button :label="$t('Rest 1 min')" icon="pi pi-clock" class="p-button-outlined" @click="startRoundRest" />
          </div>
          <div v-else-if="betweenRounds && session.restActive" class="guided-set-actions">
            <Button ref="restButton" :label="$t('End rest')" icon="pi pi-arrow-right" :disabled="session.restTimer.paused || (session.guidedTimer && !session.guidedTimer.runningPhase)" @click="continueRound" />
            <Button :label="$t('View rest timer')" icon="pi pi-clock" class="p-button-outlined" @click="openRest" />
          </div>
          <div v-else class="guided-set-actions">
            <Button ref="restButton" :label="session.restActive ? $t('View rest timer') : session.restPrepared ? $t('Choose rest') : $t('Complete set')" :icon="session.restActive || session.restPrepared ? 'pi pi-clock' : 'pi pi-check'" @click="openRest" />
            <Button v-if="!session.restActive" ref="restNowButton" :label="$t('Rest now')" icon="pi pi-clock" class="p-button-outlined" @click="restNow" />
          </div>
          <div class="guided-secondary-actions">
            <Button v-if="session.backStepIndex >= 0" :label="$t('Back')" class="p-button-outlined" @click="session.backOneStep" />
            <Button ref="moreActionsButton" :label="$t('More actions')" icon="pi pi-ellipsis-h" class="p-button-text" aria-haspopup="menu" :aria-expanded="moveMenuOpen" :aria-controls="moveMenuOpen ? 'guided-move-menu_list' : undefined" :disabled="session.restPrepared" @click="$refs.moveMenu.toggle($event)" />
            <Menu ref="moveMenu" id="guided-move-menu" :aria-label="$t('More actions')" :model="moveActions" popup @show="moveMenuOpen = true" @hide="moveMenuOpen = false" />
          </div>
          <GuidedExerciseSummary v-if="session.nextStep && !betweenRounds" next :line="session.nextLine" :setIndex="session.nextStep.segmentIndex" :target="session.describeSegment(session.nextPlannedSegment || session.nextLine.segments[session.nextStep.segmentIndex])" :plannedTarget="!!session.nextPlannedSegment" />
        </template>
        <div v-else-if="session.restPrepared || session.restActive" class="guided-final-rest-actions">
          <div v-if="session.restActive && !session.restDialog" class="guided-set-elapsed">
            <span>{{ session.actionClockLabel }}</span>
            <strong class="guided-set-clock" role="timer" aria-live="off" :aria-label="session.actionClockLabel">{{ session.actionClockValue }}</strong>
          </div>
          <span v-else>{{ $t('Rest after the completed workout') }}</span>
          <Button ref="restButton" :label="session.restActive ? $t('View rest timer') : $t('Choose rest')" icon="pi pi-clock" @click="openRest" />
        </div>
        <div v-else class="guided-review"><h2>{{ session.workoutComplete ? $t('Workout complete') : $t('Ready to complete') }}</h2><p>{{ $t('Review the recorded sets before saving.') }}</p><p v-for="line in session.guidedWorkoutState.draft.workout.lines" :key="line.exerciseId">{{ line.exerciseName }} · {{ line.segments.map(session.describeSegment).join(', ') }}</p></div>
      </template>
      <section v-else class="guided-review" :aria-label="$t('Review workout')">
        <h2>{{ $t('Review workout') }}</h2>
        <div v-if="session.guidedTimer && session.guidedWorkoutState.draft.workout.lines.length" class="guided-timer-review">
          <strong>{{ $t('Recorded phase times ·') }} {{ session.savedDurationMinutes }} min</strong>
          <ul><li v-for="phase in session.phases" :key="phase.key">{{ phase.label }}: {{ session.savedPhaseMinutes[phase.key] }} min</li></ul>
          <small>{{ $t('Each phase rounds up to whole minutes after its intervals are added.') }}</small>
        </div>
        <SaveFields :saving="session.saving"><SaunaRoundsEditor v-if="session.guidedWorkoutState.draft.workout.saunaSession" idPrefix="guided-sauna-round" v-model="session.guidedWorkoutState.draft.workout.saunaRoundsMinutes" :plannedRounds="session.guidedWorkoutState.draft.workout.plannedSaunaRoundsMinutes" :title="$t('Completed sauna rounds')" /></SaveFields>
        <p v-if="session.guidedWorkoutState.draft.workout.saunaSession">{{ $t('Session duration:') }} {{ session.savedDurationMinutes + session.saunaDuration }} {{ $t('min, including') }} {{ session.saunaDuration }} {{ $t('min in sauna.') }}</p>
        <article v-for="line in session.reviewLines" :key="line.exerciseId" class="guided-review-line">
          <ExercisePicture :src="line.imageUrl" :name="line.exerciseName" :description="line.exerciseDescription" />
          <div><strong>{{ line.exerciseName }}</strong><p v-if="line.exerciseDurationMilliseconds > 0">{{ $t('Exercise time') }} {{ session.formatElapsed(line.exerciseDurationMilliseconds) }}</p><p v-if="line.trackingMode === 'CARDIO' && (line.calories != null || line.averageHeartRate != null)">{{ [line.calories != null ? `${line.calories} kcal` : null, line.averageHeartRate != null ? `${line.averageHeartRate} bpm` : null].filter(value => value != null).join(' · ') }}</p></div>
          <ol><li v-for="(segment, index) in line.segments" :key="index">{{ session.describeSegment(segment) }}</li></ol>
        </article>
      </section>

      <details v-if="session.guidedTimer && session.steps.length" class="guided-timing-details">
        <summary>{{ $t('Timing details') }}</summary>
        <dl>
          <div><dt>{{ $t('Workout elapsed') }}</dt><dd role="timer" aria-live="off" :aria-label="$t('Total elapsed time')">{{ session.totalElapsed }}</dd></div>
          <div v-if="session.originalEstimateLabel"><dt>{{ $t('Original estimate') }}</dt><dd>{{ session.originalEstimateLabel }}</dd></div>
          <div v-if="session.guidedWorkoutState.draft.workout.startTime"><dt>{{ $t('Started') }}</dt><dd>{{ session.guidedWorkoutState.draft.workout.startTime }}</dd></div>
          <template v-if="session.currentStep && !session.reviewing">
            <div v-if="!session.actionClock?.setElapsed || session.restPrepared"><dt>{{ $t('Set elapsed') }}</dt><dd role="timer" aria-live="off" :aria-label="$t('Set elapsed time')">{{ session.setElapsed }}</dd></div>
            <div><dt>{{ $t('Phase elapsed · includes rest') }}</dt><dd role="timer" aria-live="off" :aria-label="$t('{0} elapsed time', session.phaseLabel)">{{ session.phaseElapsed }}</dd></div>
            <div><dt>{{ $t('Exercise time') }}</dt><dd>{{ session.exerciseElapsed }}</dd></div>
            <div><dt>{{ $t('Estimated exercise total') }}</dt><dd>{{ session.currentExerciseEstimate }}</dd></div>
            <div><dt>{{ session.currentDurationBased ? $t('Planned duration') : $t('Estimated set time') }}</dt><dd>{{ session.currentSetEstimate }}</dd></div>
            <div v-if="session.nextStep"><dt>{{ $t('Next ·') }} {{ session.nextDurationBased ? $t('Planned duration') : $t('Estimated set time') }}</dt><dd>{{ session.nextDurationBased ? session.formatElapsed(session.nextPlannedSegment.durationSeconds * 1000) : session.nextSetEstimate }}</dd></div>
          </template>
        </dl>
        <small>{{ $t('Active time excludes rest and pauses. Estimates are approximate.') }}</small>
      </details>
      <details v-if="session.currentStep && !session.reviewing" class="guided-progress-details"><summary>{{ $t('Exercise progress') }}</summary><table class="guided-exercise-progress"><caption>{{ $t('Exercises by phase') }}</caption><thead><tr><th scope="col">{{ $t('Type') }}</th><th scope="col">{{ $t('Done') }}</th><th scope="col">{{ $t('Now') }}</th><th scope="col">{{ $t('Ahead') }}</th></tr></thead><tbody><tr v-for="row in session.exerciseProgress" :key="row.key"><th scope="row">{{ row.label }}</th><td>{{ row.done }}</td><td>{{ row.now }}</td><td>{{ row.ahead }}</td></tr></tbody></table></details>
      <p v-if="session.saveError" role="alert" class="error">{{ session.saveError }}</p>
      <footer class="action-group guided-actions" :aria-busy="session.saving">      <template v-if="!session.lockError">
        <Button v-if="session.reviewing && session.steps.length" :label="$t('Back to last set')" class="p-button-outlined" :disabled="session.saving" @click="session.backToLastSet" />
        <Button v-else-if="!session.reviewing" ref="reviewButton" :label="$t('Review')" icon="pi pi-check" :disabled="!session.currentStep && (session.restPrepared || session.restActive)" @click="session.startReview" />
        <Button v-if="session.reviewing && session.guidedWorkoutState.draft.workout.saunaSession && !session.guidedWorkoutState.draft.workout.endTime" :label="$t('Complete workout')" icon="pi pi-check" @click="session.completeWorkout" />
        <Button v-else-if="session.reviewing" :label="$t('Save')" :aria-label="$t('Save workout')" icon="pi pi-save" :loading="session.saving" :disabled="session.saving" @click="session.save" />
      </template>
</footer>
    </template>
    <p v-else role="status">{{ $t('No guided workout draft. Start a workout from Workouts.') }}</p>
  </section>
  <Dialog :visible="session.visible && !session.lockError && session.preparationActive" :header="$t('Get ready')" aria-describedby="guided-preparation-exercise guided-preparation-help" appendTo="body" modal :closable="false" :closeOnEscape="false" :dismissableMask="false" :draggable="false" :style="{width: 'min(360px, 94vw)'}" :pt="{mask: {class: 'guided-preparation-mask'}}" @after-hide="restorePreparationFocus">
    <div class="guided-preparation">
      <p id="guided-preparation-exercise" class="guided-preparation-name">{{ session.currentLine?.exerciseName }}</p>
      <p id="guided-preparation-help">{{ preparationPaused ? $t('Preparation paused. Resume the countdown or start now and keep the exercise paused.') : session.guidedWorkoutState.draft.preparation?.keepExercisePaused ? $t('The exercise stays paused when the countdown ends.') : $t('The exercise starts when the countdown ends.') }}</p>
      <div class="guided-preparation-count"><strong role="timer" aria-live="off" :aria-label="$t('Preparation countdown')">{{ session.preparationSecondsRemaining }}</strong> s</div>
    </div>
    <template #footer><div class="action-group">
      <Button v-if="preparationPaused" :label="$t('Resume')" class="p-button-outlined" @click="resumePreparation" />
      <Button ref="startExerciseButton" :label="$t('Start now')" icon="pi pi-play" autofocus @click="session.startExerciseNow" />
    </div></template>
  </Dialog>
  <Dialog v-if="movePrompt" :visible="true" :header="`${movePrompt.label} ${movePrompt.exerciseName}?`" class="guided-move-dialog" appendTo="body" :modal="true" :style="{width: 'min(420px, 96vw)'}" @update:visible="cancelMove">
    <p>{{ movePrompt.message }}</p>
    <template #footer><div class="action-group">
      <Button :label="movePrompt.label" :class="movePrompt.action === 'remove' ? 'p-button-danger' : 'p-button-warning'" @click="confirmMove" />
      <Button :label="$t('Cancel')" class="p-button-secondary" autofocus @click="cancelMove" />
    </div></template>
  </Dialog>
  <Dialog :visible="session.editDialog" @update:visible="session.finishSetEdit()" :header="$t('Edit current set')" @after-hide="restoreFocus('editButton')" appendTo="body" :modal="true" :style="{width: 'min(520px, 96vw)'}">
    <template v-if="session.currentStep && session.editSegment"><h2 class="guided-edit-title">{{ session.currentLine.exerciseName }} {{ $t('· Set') }} {{ session.currentStep.segmentIndex + 1 }}</h2>
          <div class="guided-fields">
            <template v-if="session.currentLine.trackingMode === 'REPS'">
              <label :for="`guided-reps-${session.currentStep.segmentIndex}`">{{ $t('Repetitions') }}</label><InputNumber :inputId="`guided-reps-${session.currentStep.segmentIndex}`" v-model="session.editSegment.repetitions" :min="1" :useGrouping="false" />
              <div v-if="session.segmentMetricRecords(session.currentLine, session.editSegment, 'WORKOUT_REPETITIONS').length" class="field-record-context"><span v-for="record in session.segmentMetricRecords(session.currentLine, session.editSegment, 'WORKOUT_REPETITIONS')" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
            </template>
            <template v-if="session.currentLine.trackingMode === 'SECONDS' && session.currentLine.stretchingUnit === 'BREATHS'">
              <label :for="`guided-breaths-${session.currentStep.segmentIndex}`">{{ $t('Breaths') }}</label><InputNumber :inputId="`guided-breaths-${session.currentStep.segmentIndex}`" v-model="session.editSegment.breaths" :min="1" :useGrouping="false" />
            </template>
            <template v-else-if="session.currentLine.trackingMode === 'SECONDS' || session.currentLine.trackingMode === 'CARDIO'">
              <label :for="`guided-duration-${session.currentStep.segmentIndex}`">{{ $t('Duration (minutes)') }}</label><InputNumber :inputId="`guided-duration-${session.currentStep.segmentIndex}`" v-model="session.editSegment.guidedMinutes" :min="0" :useGrouping="false" />
              <div v-if="session.currentLine.trackingMode === 'CARDIO' && session.metricRecords(session.currentLine, 'CARDIO_DURATION').length" class="field-record-context"><span v-for="record in session.metricRecords(session.currentLine, 'CARDIO_DURATION')" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
              <label :for="`guided-seconds-${session.currentStep.segmentIndex}`">{{ $t('Seconds') }}</label><InputNumber :inputId="`guided-seconds-${session.currentStep.segmentIndex}`" v-model="session.editSegment.guidedSeconds" :min="0" :max="59" :useGrouping="false" />
              <div v-if="session.currentLine.trackingMode === 'SECONDS' && session.segmentMetricRecords(session.currentLine, session.editSegment, 'WORKOUT_DURATION').length" class="field-record-context"><span v-for="record in session.segmentMetricRecords(session.currentLine, session.editSegment, 'WORKOUT_DURATION')" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
            </template>
            <template v-if="session.currentLine.trackingMode === 'CARDIO'">
              <template v-for="field in session.cardioFields" :key="field.key">
                <label :for="`guided-${field.key}-${session.currentStep.segmentIndex}`">{{ field.label }}</label>
                <InputNumber :inputId="`guided-${field.key}-${session.currentStep.segmentIndex}`" v-model="session.editSegment[field.key]" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
                <div v-if="session.metricRecords(session.currentLine, field.metric).length" class="field-record-context"><span v-for="record in session.metricRecords(session.currentLine, field.metric)" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
              </template>
              <label for="guided-calories">{{ $t('Calories') }}</label><InputNumber inputId="guided-calories" v-model="session.editLine.calories" :min="0" />
              <div v-if="session.metricRecords(session.currentLine, 'WORKOUT_CALORIES').length" class="field-record-context"><span v-for="record in session.metricRecords(session.currentLine, 'WORKOUT_CALORIES')" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
              <label for="guided-heart-rate">{{ $t('Average heart rate (bpm)') }}</label><InputNumber inputId="guided-heart-rate" v-model="session.editLine.averageHeartRate" :min="0" :useGrouping="false" />
              <div v-if="session.metricRecords(session.currentLine, 'WORKOUT_AVERAGE_HEART_RATE').length" class="field-record-context"><span v-for="record in session.metricRecords(session.currentLine, 'WORKOUT_AVERAGE_HEART_RATE')" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
            </template>
            <template v-if="session.currentLine.trackingMode !== 'CARDIO' && session.currentLine.exerciseType !== 'STRETCHING'">
              <label :for="`guided-weight-${session.currentStep.segmentIndex}`">{{ $t('Weight (kg)') }}</label><InputNumber :inputId="`guided-weight-${session.currentStep.segmentIndex}`" v-model="session.editSegment.weight" :min="0" :minFractionDigits="0" :maxFractionDigits="2" />
              <div v-if="session.loadMetricRecords(session.currentLine).length" class="field-record-context"><span v-for="record in session.loadMetricRecords(session.currentLine)" :key="record.metric">{{ record.metricLabel }}: {{ session.formatRecordValue(record) }}</span></div>
            </template>
          </div>

      <p v-if="session.editError" role="alert" class="error">{{ session.editError }}</p>
    </template>
    <template #footer><div class="action-group"><Button :label="$t('Apply')" icon="pi pi-check" @click="applyEdit(false)" /><Button :label="$t('Restart')" class="p-button-outlined" @click="applyEdit(true)" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="session.finishSetEdit()" /></div></template>
  </Dialog>
  <Dialog :visible="session.restDialog" @update:visible="session.closeRest" :header="session.restNowSetup ? $t('Rest now') : session.restActive ? $t('Rest') : session.currentStep ? $t('Rest after this set?') : $t('Rest after this workout?')" @after-hide="restoreRestFocus" appendTo="body" :modal="true" :style="{width: 'min(460px, 96vw)'}">
    <section class="guided-rest" :aria-label="$t('Rest timer')">
      <template v-if="session.restActive">
        <p role="status">{{ $t('Rest ·') }} {{ session.restTimer.paused ? $t('Paused') : $t('Running') }}</p><strong class="guided-rest-countdown" role="timer" aria-live="off" :aria-label="$t('Rest timer {0}', session.restTimerLabel)">{{ session.restTimerLabel }}</strong>
        <div class="action-group"><Button :label="$t('+30 sec')" class="p-button-outlined" @click="session.addRestTime" /><Button v-if="session.guidedTimer && session.currentStep" :label="session.guidedTimer.runningPhase ? $t('Pause') : $t('Resume')" :icon="session.guidedTimer.runningPhase ? 'pi pi-pause' : 'pi pi-play'" class="p-button-outlined" @click="session.toggleTimer" /><Button v-else :label="session.restTimer.paused ? $t('Resume rest') : $t('Pause rest')" class="p-button-outlined" @click="session.toggleRestPause" /></div>
      </template>
      <div v-else class="guided-rest-settings"><label for="guided-rest-duration">{{ $t('Rest duration (seconds)') }}</label><InputNumber inputId="guided-rest-duration" v-model="session.restDuration" :min="0" :max="2147483647" :maxFractionDigits="0" :useGrouping="false" /><div v-if="!session.restNowSetup" class="action-group"><Button :label="$t('+30 sec')" class="p-button-outlined" @click="session.addRestTime" /><Button :label="$t('Start rest')" icon="pi pi-clock" @click="session.startRest" :disabled="!(session.restDuration > 0)" /></div></div>
      <p v-if="session.restNowSetup">{{ $t('This duration applies to the current exercise in this workout.') }}</p><p v-else-if="session.restActive">{{ $t('Rest is excluded from set time. Closing this dialog keeps the active countdown running.') }}</p><p v-else-if="session.currentStep">{{ $t('The set is recorded. Closing this dialog saves the rest choice for later.') }}</p><p v-else>{{ $t('The workout is recorded. Closing this dialog saves the rest choice for later.') }}</p>
    </section>
    <template #footer><div v-if="session.restNowSetup" class="action-group"><Button :label="$t('Start rest')" icon="pi pi-clock" :disabled="session.restDuration == null" @click="session.startRest" /><Button :label="$t('Cancel')" class="p-button-secondary" @click="session.closeRest" /></div><div v-else class="action-group"><Button v-if="session.restActive" :label="$t('Continue')" icon="pi pi-arrow-right" @click="session.continueRest" :disabled="session.restTimer.paused || (session.currentStep && session.guidedTimer && !session.guidedTimer.runningPhase)" /><Button v-else :label="$t('Continue without rest')" class="p-button-outlined" icon="pi pi-arrow-right" @click="session.continueRest" /><Button :label="session.restActive ? $t('Close') : $t('Decide later')" class="p-button-secondary" @click="session.closeRest" /></div></template>
  </Dialog>
  <WorkoutEditor v-if="session.editWorkoutDialog" :show="true" :guided_edit="true" :guided_review="session.reviewing || !session.currentStep" :fixed_date="true" :workout="session.editorWorkout" @onApply="session.applyWorkoutEdit" @onClose="closeWorkoutEdit" />
</template>
<script>
import {t as i18nText} from '../i18n/language.js';

import GuidedExerciseSummary from './GuidedExerciseSummary.vue';
import WorkoutForecast from './WorkoutForecast.vue';
import ExercisePicture from './ExercisePicture.vue';
import SaunaRoundsEditor from './SaunaRoundsEditor.vue';
import WorkoutEditor from './WorkoutEditor.vue';
export default {
  name: 'GuidedWorkoutPage',
  inject: ['guidedWorkout'],
  data() { return {removeRouteGuard: null, restFocusTarget: 'restButton', movePrompt: null, moveMenuOpen: false, actionHelp: {minimize: i18nText('Return to Workouts with the floating panel; timing and screen lock continue.'), close: i18nText('Return to Workouts and release editing and screen lock; the draft and timers remain.')}}; },
  components: {GuidedExerciseSummary, ExercisePicture, SaunaRoundsEditor, WorkoutEditor, WorkoutForecast},
  computed: {
    session() { return this.guidedWorkout; },
    betweenRounds() { return !!this.session.guidedWorkoutState.draft?.preparedRest?.betweenRounds; },
    clockStatus() { return this.session.restActive || this.session.restPrepared ? null : this.session.setTimeStatus; },
    preparationPaused() { return this.session.preparationActive && this.session.guidedWorkoutState.draft.preparation.endsAt == null; },
    moveActions() {
      return [
        {label: i18nText('Skip'), icon: 'pi pi-ban', command: () => this.requestMove('skip')},
        {label: i18nText('Remove'), icon: 'pi pi-trash', command: () => this.requestMove('remove')}
      ];
    }
  },
  methods: {
    requestMove(action) {
      const line = this.session.currentLine;
      const count = this.session.unfinishedLineSteps.length;
      const scope = count === 1 ? i18nText('{0} remaining set', count) : i18nText('{0} remaining sets', count);
      const message = action === 'skip' ? i18nText('Record {0} as skipped.', scope) : i18nText('Leave {0} out of this workout record.', scope);
      this.movePrompt = {action, label: action === 'skip' ? i18nText('Skip') : i18nText('Remove'), exerciseName: line.exerciseName, message};
    },
    async cancelMove() {
      this.movePrompt = null;
      await this.$nextTick();
      this.restoreFocus('moreActionsButton');
    },
    async confirmMove() {
      if (this.movePrompt.action === 'skip') this.session.markExerciseSkipped();
      else this.session.moveOnWithoutLogging();
      this.movePrompt = null;
      await this.$nextTick();
      this.restoreFocus(this.session.currentStep ? 'restButton' : 'reviewButton');
    },
    restNow() {
      this.restFocusTarget = 'restNowButton';
      this.session.restNow();
    },
    async startRoundRest() {
      this.session.startRest();
      await this.$nextTick();
      this.restoreFocus('restButton');
    },
    async continueRound() {
      this.session.continueRest();
      await this.$nextTick();
      this.restoreFocus('restButton');
    },
    async openRest() {
      this.restFocusTarget = 'restButton';
      this.session.openRest();
      if (this.session.roundRestOffered) {
        await this.$nextTick();
        this.restoreFocus('restButton');
      } else if (!this.session.currentStep && !this.session.restDialog) {
        await this.$nextTick();
        this.$refs.reviewButton.$el.focus();
      }
    },
    restoreFocus(name) { if (!this.session.preparationActive && this.$refs[name]) this.$refs[name].$el.focus(); },
    async resumePreparation() {
      this.session.toggleTimer();
      await this.$nextTick();
      if (this.session.preparationActive) this.$refs.startExerciseButton.$el.focus();
    },
    restorePreparationFocus() {
      this.restoreFocus(this.session.guidedTimer && !this.session.guidedTimer.runningPhase ? 'phaseTimerButton' : 'restButton');
    },
    async closeWorkoutEdit() {
      this.session.editWorkoutDialog = false;
      await this.$nextTick();
      this.restoreFocus('workoutEditButton');
    },
    restoreRestFocus() { if (!this.session.preparationActive) (this.$refs[this.restFocusTarget] || this.$refs.restButton || this.$refs.reviewButton).$el.focus(); },
    async applyEdit(restart) {
      if (this.session.applyEdit(restart)) return;
      await this.$nextTick();
      const segment = this.session.editSegment;
      const field = this.session.currentLine.trackingMode === 'REPS' ? 'reps' : this.session.currentLine.stretchingUnit === 'BREATHS' ? 'breaths' : !Number.isInteger(segment.guidedMinutes) || segment.guidedMinutes < 0 ? 'duration' : 'seconds';
      const input = document.getElementById(`guided-${field}-${this.session.currentStep.segmentIndex}`);
      input.scrollIntoView({block: 'center'});
      input.focus();
    }
  },
  mounted() {
    const session = this.session;
    this.removeRouteGuard = this.$router.beforeEach((to, from) => {
      if (from.name !== 'GuidedWorkoutPage' || to.name === 'GuidedWorkoutPage') return;
      if (session.saving) return false;
      session.leavePage();
    });
    if (!session.visible && !session.opening) session.open();
  },
  beforeUnmount() { this.removeRouteGuard(); }
};
</script>
<style scoped>
.guided-round-complete { margin: .85rem 0 .4rem; font-size: 1.2rem; font-weight: 700; }
.guided-workout-page { box-sizing: border-box; max-width: 44rem; margin: .5rem auto; padding: clamp(.85rem, 3vw, 1.65rem); border: 1px solid #d5e0e7; border-radius: .65rem; background: var(--surface-card, #fff); }
.guided-preparation { text-align: center; overflow-wrap: anywhere; }
.guided-preparation p { margin: 0 0 .5rem; }
.guided-preparation-name { font-size: 1.25rem; font-weight: 600; }
.guided-preparation-count { margin: .75rem 0 .25rem; font-variant-numeric: tabular-nums; }
.guided-preparation-count strong { font-size: 3.5rem; line-height: 1; }
@media (prefers-reduced-motion: reduce) {
  :global(.guided-preparation-mask), :global(.guided-preparation-mask > .p-dialog) { animation: none; transition: none; }
  :global(.guided-preparation-mask > .p-dialog) { transform: none; opacity: 1; }
}
.guided-move-dialog :deep(.p-dialog-title) { min-width: 0; overflow-wrap: anywhere; }
.guided-page-header { display: flex; align-items: flex-start; justify-content: space-between; gap: .5rem; }
.guided-page-header > div:first-child { min-width: 0; }
h1 { font-size: 1.5rem; margin: 0; overflow-wrap: anywhere; }
.guided-session-name { margin: 0 0 .75rem; color: #59636e; overflow-wrap: anywhere; }
.guided-header-actions { display: flex; align-items: center; gap: .5rem; flex: 0 0 auto; }
.guided-screen-lock { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; margin: .5rem 0 1rem; }
.guided-screen-lock span { flex-basis: 100%; font-size: .875rem; color: #59636e; }
.guided-manual-action { margin-left: auto; }
.guided-timer { margin: .5rem 0 .75rem; }
.guided-set-elapsed > span { color: #485f70; font-size: .875rem; }
.guided-status-row { display: flex; flex-wrap: wrap; justify-content: space-between; gap: .25rem 1rem; color: #506576; font-size: .875rem; }
.guided-clock-row { display: flex; align-items: center; justify-content: space-between; gap: .75rem; margin: .75rem 0; }
.guided-set-elapsed { display: grid; gap: .1rem; min-width: 0; }
.guided-set-clock { justify-self: start; color: #19364b; font-size: clamp(2.5rem, 9vw, 3.45rem); line-height: 1.12; font-weight: 650; letter-spacing: -.035em; font-variant-numeric: tabular-nums; border-radius: .22rem; }
.guided-set-time-warning { background-color: #ffba01; color: #333333; }
.guided-set-time-danger { background-color: #e91224; color: #ffffff; }
.guided-set-actions { display: flex; flex-wrap: wrap; gap: .5rem; margin-block: .5rem; }
.guided-set-actions :deep(.p-button) { min-height: 2.65rem; justify-content: center; white-space: nowrap; }
.guided-final-rest-actions { display: flex; align-items: center; justify-content: space-between; gap: .75rem; padding: .75rem 0; }
.guided-timing-details, .guided-progress-details { margin-top: .6rem; border-top: 1px solid #d4dfe6; }
.guided-timing-details summary, .guided-progress-details summary { width: fit-content; padding: .65rem .15rem; color: var(--primary-color, #006ea9); cursor: pointer; font-weight: 600; }
.guided-timing-details dl { display: grid; gap: .45rem; margin: .3rem 0; }
.guided-timing-details dl > div { display: flex; flex-wrap: wrap; align-items: baseline; justify-content: space-between; gap: .25rem 1rem; }
.guided-timing-details dd { margin: 0; font-variant-numeric: tabular-nums; }
.guided-timing-details small { color: #506576; }
.guided-exercise-progress { width: 100%; margin-top: .5rem; border-collapse: collapse; font-size: .875rem; text-align: center; }
.guided-exercise-progress th, .guided-exercise-progress td { padding: .2rem .35rem; border-bottom: 1px solid #e1e4e7; }
.guided-exercise-progress th:first-child { text-align: left; }
.guided-secondary-actions { display: flex; flex-wrap: wrap; align-items: center; gap: .5rem; margin: .25rem 0; }
.guided-actions { --action-min-width: 9rem; margin-top: 1rem; padding-top: .75rem; border-top: 1px solid #d6d6d6; }
.guided-workout-page :deep(.p-button-label) { word-break: normal; overflow-wrap: normal; }
.guided-fields { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); align-items: center; gap: .5rem .75rem; }
.guided-fields label { overflow-wrap: anywhere; }
.guided-fields :deep(.p-inputnumber), .guided-fields :deep(.p-inputnumber-input) { width: 100%; min-width: 0; }
.field-record-context { grid-column: 1 / -1; display: grid; gap: .2rem; font-size: .875rem; color: #59636e; }
.guided-edit-title { font-size: 1.1rem; margin: 0 0 1rem; overflow-wrap: anywhere; }
.guided-rest-countdown { display: block; font-size: 1.8rem; text-align: center; margin: 1rem 0; font-variant-numeric: tabular-nums; overflow-wrap: anywhere; }
.guided-rest-settings { display: grid; gap: .5rem; }
.guided-rest-settings :deep(.p-inputnumber), .guided-rest-settings :deep(.p-inputnumber-input) { min-width: 0; width: 100%; }
.guided-review-line { display: grid; grid-template-columns: auto minmax(0, 1fr); gap: .5rem; margin: 1rem 0; overflow-wrap: anywhere; }
.guided-review-line ol { grid-column: 2; margin: 0; padding-left: 1.25rem; }
.error { color: #c62828; }
@media (max-width: 575px) {
  .guided-workout-page { margin: 0 auto; padding: .75rem; }
  .guided-set-actions :deep(.p-button) { flex: 1 0 auto; }
  .guided-page-header { flex-wrap: wrap; }
  .guided-header-actions { margin-left: auto; }
}
</style>
