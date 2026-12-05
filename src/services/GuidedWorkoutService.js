
import {t as i18nText} from '../i18n/language.js';
import {reactive} from 'vue';
import dayjs from 'dayjs';
import {defaultSetEstimateSeconds, defaultsToNoRest, setEstimatePresets} from '../model/WorkoutExercise';
import {readWorkoutDraft, loadLockedWorkoutDraft, moveWorkoutDraft, touchesWorkoutDraft} from './WorkoutDraftHandoff';
import {timerState, createPhaseTimer, pausePhaseTimer, switchPhaseTimer, workoutPhases, roundedPhaseMinutes} from './WorkoutTimerService';

export const guidedWorkoutState = reactive({draft: null, editor: null, resumeRequest: 0, discardRequest: 0, startRequest: 0, startSource: null});
let storageKey;
let accountGeneration = 0;
let pendingEditor;
let releaseEditor;
let editorReleased = Promise.resolve();

function persist() {
    if (guidedWorkoutState.draft) localStorage.setItem(storageKey, JSON.stringify(guidedWorkoutState.draft));
    else localStorage.removeItem(storageKey);
}

export function selectGuidedWorkoutAccount(email) {
    accountGeneration += 1;
    closeGuidedWorkoutEditor();
    storageKey = email ? `guided-workout-v1:${email}` : null;
    guidedWorkoutState.draft = storageKey ? readWorkoutDraft(storageKey) : null;
}

window.addEventListener('storage', event => {
    if (storageKey && !guidedWorkoutState.editor && touchesWorkoutDraft(storageKey, event.key)) guidedWorkoutState.draft = readWorkoutDraft(storageKey);
});

export async function openGuidedWorkoutEditor(editor) {
    if (guidedWorkoutState.editor === editor) return true;
    if (guidedWorkoutState.editor) return false;
    const key = storageKey;
    const generation = accountGeneration;
    if (pendingEditor) {
        if (pendingEditor.editor === editor && pendingEditor.key === key && pendingEditor.generation === generation) return pendingEditor.promise;
        await pendingEditor.promise;
        if (generation !== accountGeneration) return false;
        return openGuidedWorkoutEditor(editor);
    }
    const acquisition = (async () => {
        await editorReleased;
        if (generation !== accountGeneration) return false;
        return new Promise((resolve, reject) => {
            editorReleased = navigator.locks.request(`${key}:editor`, {ifAvailable: true}, async lock => {
                if (!lock || generation !== accountGeneration) { resolve(false); return; }
                const loaded = await loadLockedWorkoutDraft(key);
                if (loaded.busy || generation !== accountGeneration) { resolve(false); return; }
                guidedWorkoutState.draft = loaded.draft;
                guidedWorkoutState.editor = editor;
                await new Promise(release => { releaseEditor = release; resolve(true); });
            }).catch(reject);
        });
    })();
    pendingEditor = {editor, key, generation, promise: acquisition.finally(() => { pendingEditor = null; })};
    return pendingEditor.promise;
}

export function closeGuidedWorkoutEditor(editor) {
    if (editor && guidedWorkoutState.editor !== editor) return;
    if (releaseEditor) releaseEditor();
    releaseEditor = null;
    guidedWorkoutState.editor = null;
}

export function guidedPhaseKey(line) {
    if (line.exerciseType === 'WARM_UP') return 'warmUpMinutes';
    if (line.exerciseType === 'STRETCHING') return 'stretchingMinutes';
    return line.trackingMode === 'CARDIO' ? 'cardioMinutes' : 'trainingMinutes';
}

function estimatedSetSeconds(line, segment, catalogSeconds) {
    if (line.trackingMode === 'CARDIO') return segment.durationSeconds;
    return setEstimatePresets.includes(catalogSeconds) ? catalogSeconds : defaultSetEstimateSeconds(line.exerciseType);
}

function legacyEstimatedSetSeconds(line, segment, override) {
    if (override != null) return override;
    if (line.stretchingUnit === 'BREATHS') return 45;
    if (segment.durationSeconds > 0) return segment.durationSeconds;
    if (segment.repetitions > 0) return segment.repetitions * 3;
    return 45;
}

export function restoreLegacyGuidedEstimates(draft) {
    draft.estimatedSecondsByLine = draft.workout.plannedTargets.map(line => line.segments.map(segment => legacyEstimatedSetSeconds(line, segment)));
    draft.catalogSetSeconds = Object.fromEntries(draft.workout.lines.map(line => [line.exerciseId, null]));
}

export function guidedSetEstimateSeconds(draft, lineIndex, segmentIndex) {
    const snapshot = draft.estimatedSecondsByLine[lineIndex][segmentIndex];
    if (draft.estimateVersion !== 2) return snapshot;
    const line = draft.workout.lines[lineIndex];
    return estimatedSetSeconds(line, line.segments[segmentIndex], snapshot);
}

export function guidedWorkoutSteps(workout) {
    const lines = workout.lines;
    const steps = [];
    for (let index = 0; index < lines.length;) {
        const line = lines[index];
        if (!line.supersetGroupId) {
            line.segments.forEach((segment, segmentIndex) => { if (!segment.skipped && !line.omitFromActual) steps.push({lineIndex: index, segmentIndex}); });
            index += 1;
            continue;
        }
        const members = [];
        while (index < lines.length && lines[index].supersetGroupId === line.supersetGroupId) { members.push(index); index += 1; }
        const rounds = Math.max(...members.map(lineIndex => lines[lineIndex].segments.length));
        for (let round = 0; round < rounds; round += 1) members.forEach(lineIndex => {
            const segment = lines[lineIndex].segments[round];
            if (segment && !segment.skipped && !lines[lineIndex].omitFromActual) steps.push({lineIndex, segmentIndex: round});
        });
    }
    return steps;
}

export function unfinishedGuidedSteps(draft, steps = guidedWorkoutSteps(draft.workout)) {
    // Older unopened drafts have only a cursor until ensureGuidedDraftIdentity migrates them.
    if (!draft.completedSegmentKeys) return steps.slice(draft.currentStep || 0);
    const completed = new Set(draft.completedSegmentKeys);
    return steps.filter(step => !completed.has(draft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey));
}

export function sameGuidedExercise(first, second) {
    if (first.exerciseId != null && second.exerciseId != null) return String(first.exerciseId) === String(second.exerciseId);
    if (first.exerciseName && second.exerciseName) return first.exerciseName === second.exerciseName;
    return first.guidedLineKey === second.guidedLineKey;
}

export function needsPreparationAfterRest(draft, currentLine) {
    const rest = draft.preparedRest;
    if (!rest || !currentLine) return false;
    if (rest.lineKey) {
        const owner = draft.workout.lines.find(line => line.guidedLineKey === rest.lineKey);
        return !!owner && !sameGuidedExercise(owner, currentLine);
    }
    // Older rest choices kept the completed phase. Edits can reorder or remove completed sets.
    if (rest.phase && rest.phase !== guidedPhaseKey(currentLine)) return true;
    const previous = guidedWorkoutSteps(draft.workout)[draft.currentStep - 1];
    if (!previous) return false;
    const line = draft.workout.lines[previous.lineIndex];
    return guidedPhaseKey(line) === rest.phase && line.segments[previous.segmentIndex].guidedSegmentKey === draft.completedSegmentKeys.at(-1)
        && !sameGuidedExercise(line, currentLine);
}

export function waitsForRestChoice(draft, currentLine) {
    return draft.preparedRest?.betweenRounds || needsPreparationAfterRest(draft, currentLine);
}

export function preparationMilliseconds(preparation, now) {
    return preparation.endsAt == null ? preparation.pausedRemainingMilliseconds : Math.max(0, preparation.endsAt - now);
}

export function setPreparationPaused(preparation, paused, now) {
    const remaining = preparationMilliseconds(preparation, now);
    preparation.endsAt = paused ? null : now + remaining;
    preparation.pausedRemainingMilliseconds = paused ? remaining : null;
}

const preparationSeconds = 5;

export function beginGuidedPreparation(draft, now, {resumeAfterEdit} = {}) {
    const paused = resumeAfterEdit === undefined && draft.timer && !draft.timer.runningPhase;
    draft.exerciseTimer.startedAt = null;
    draft.preparation = {endsAt: paused ? null : now + preparationSeconds * 1000, pausedRemainingMilliseconds: paused ? preparationSeconds * 1000 : null};
    if (resumeAfterEdit === false) draft.preparation.keepExercisePaused = true;
}

export function finishGuidedPreparation(draft, now, startNow = false) {
    const preparation = draft.preparation;
    if (!preparation || (!startNow && (preparation.endsAt == null || now < preparation.endsAt))) return;
    if (draft.timer?.runningPhase && !preparation.keepExercisePaused) draft.exerciseTimer.startedAt = Math.min(now, preparation.endsAt ?? now);
    draft.preparation = null;
}

export function guidedDefaultRestSeconds(email) {
    const stored = email ? localStorage.getItem(`guided-workout-rest-duration-v1:${email}`) : null;
    return Number(stored ?? 60);
}

function legacyGuidedForecastSeconds(draft, line, step) {
    const segment = line.segments[step.segmentIndex];
    const timed = line.trackingMode === 'CARDIO' || line.trackingMode === 'SECONDS';
    if (timed && line.stretchingUnit !== 'BREATHS' && segment.durationSeconds > 0) return segment.durationSeconds;
    const catalogSeconds = draft.catalogSetSeconds?.[line.exerciseId];
    // Before catalog overrides were captured separately, drafts stored only the resulting estimates.
    const estimate = catalogSeconds === undefined ? draft.estimatedSecondsByLine?.[step.lineIndex]?.[step.segmentIndex] : catalogSeconds;
    return legacyEstimatedSetSeconds(line, segment, estimate);
}

export function guidedStepTransition(workout, step, nextStep, defaultRestSeconds) {
    if (!nextStep) return {restSeconds: 0, preparationSeconds: 0, betweenRounds: false};
    const line = workout.lines[step.lineIndex];
    const nextLine = workout.lines[nextStep.lineIndex];
    const sameSuperset = line.supersetGroupId && line.supersetGroupId === nextLine.supersetGroupId;
    const betweenRounds = !!sameSuperset && step.segmentIndex !== nextStep.segmentIndex;
    const configuredRest = line.restSeconds ?? (defaultsToNoRest(line.exerciseType) ? 0 : defaultRestSeconds);
    return {
        restSeconds: sameSuperset ? (betweenRounds ? 60 : 0) : configuredRest,
        preparationSeconds: sameGuidedExercise(line, nextLine) ? 0 : preparationSeconds,
        betweenRounds
    };
}

function workoutDurationSeconds(workout, steps, defaultRestSeconds, setSeconds) {
    let total = workout.saunaSession ? workout.saunaRoundsMinutes.reduce((sum, minutes) => sum + minutes * 60, 0) : 0;
    for (const [index, step] of steps.entries()) {
        const line = workout.lines[step.lineIndex];
        const transition = guidedStepTransition(workout, step, steps[index + 1], defaultRestSeconds);
        total += setSeconds(line, step) + transition.restSeconds + transition.preparationSeconds;
    }
    return total;
}

export function plannedWorkoutDurationSeconds(session, exerciseCatalog, defaultRestSeconds = 60) {
    const estimates = new Map(exerciseCatalog.map(exercise => [exercise.id, exercise.estimatedSecondsPerSet]));
    return workoutDurationSeconds(session, guidedWorkoutSteps(session), defaultRestSeconds, (line, step) =>
        estimatedSetSeconds(line, line.segments[step.segmentIndex], estimates.get(line.exerciseId)));
}

export function guidedWorkoutFinished(draft, unfinished) {
    return !!draft.workout.endTime && !unfinished.length && !draft.preparedRest && !draft.restTimer;
}

export function remainingGuidedWorkoutSeconds(draft, now = Date.now()) {
    const steps = guidedWorkoutSteps(draft.workout);
    const current = steps[draft.currentStep ?? 0];
    const unfinished = unfinishedGuidedSteps(draft, steps);
    if (guidedWorkoutFinished(draft, unfinished)) return 0;
    // Edits can move the current set behind other unfinished work. It still executes first.
    const ordered = unfinished.indexOf(current) > 0 ? [current, ...unfinished.filter(step => step !== current)] : unfinished;
    const defaultRest = draft.defaultRestSeconds ?? 60;
    const work = workoutDurationSeconds(draft.workout, ordered, defaultRest, (line, step) => {
        const seconds = draft.estimateVersion === 2 ? guidedSetEstimateSeconds(draft, step.lineIndex, step.segmentIndex)
            : legacyGuidedForecastSeconds(draft, line, step);
        if (step !== current || !draft.exerciseTimer) return seconds;
        const {pendingMilliseconds, startedAt} = draft.exerciseTimer;
        const elapsed = (pendingMilliseconds ?? 0) + (startedAt == null ? 0 : Math.max(0, now - startedAt));
        return Math.max(0, seconds - elapsed / 1000);
    });
    const rest = draft.restTimer;
    const restRemaining = rest ? Math.max(0, rest.paused ? rest.pausedRemainingMilliseconds : rest.endsAt - now) / 1000
        : draft.preparedRest ? draft.preparedRest.durationSeconds ?? defaultRest : 0;
    // A post-set rest belongs to the completed step; its incoming preparation is outside the unfinished sequence.
    const preparationRemaining = draft.preparation ? preparationMilliseconds(draft.preparation, now) / 1000
        : current && needsPreparationAfterRest(draft, draft.workout.lines[current.lineIndex]) ? preparationSeconds : 0;
    return work + restRemaining + preparationRemaining;
}

export function guidedWorkoutProgressLabel(draft) {
    const steps = guidedWorkoutSteps(draft.workout);
    if (!steps.length) return draft.workout.saunaSession ? i18nText('Sauna rounds · Ready to review') : i18nText('Ready to review');
    const completed = steps.length - unfinishedGuidedSteps(draft, steps).length;
    return i18nText('{0} of {1} sets', Math.min(completed + 1, steps.length), steps.length);
}

export function guidedWorkoutExerciseProgress(draft) {
    const rows = [
        {key: 'warmUp', label: i18nText('Warm-up'), phase: 'warmUpMinutes', done: 0, now: 0, ahead: 0},
        {key: 'training', label: i18nText('Training'), phase: 'trainingMinutes', done: 0, now: 0, ahead: 0},
        {key: 'cardio', label: i18nText('Cardio'), phase: 'cardioMinutes', done: 0, now: 0, ahead: 0},
        {key: 'stretching', label: i18nText('Stretching'), phase: 'stretchingMinutes', done: 0, now: 0, ahead: 0}
    ];
    const steps = guidedWorkoutSteps(draft.workout);
    const unfinishedLines = new Set(unfinishedGuidedSteps(draft, steps).map(step => step.lineIndex));
    const currentLine = steps[draft.currentStep || 0]?.lineIndex;
    for (const lineIndex of new Set(steps.map(step => step.lineIndex))) {
        const phase = guidedPhaseKey(draft.workout.lines[lineIndex]);
        const row = rows.find(candidate => candidate.phase === phase);
        if (lineIndex === currentLine) row.now += 1;
        else if (unfinishedLines.has(lineIndex)) row.ahead += 1;
        else row.done += 1;
    }

    return rows;
}

export function createGuidedWorkoutDraft(workout, now = Date.now(), defaultRestSeconds = 60) {
    const overrides = workout.estimatedSecondsPerSetByLine ?? [];
    const estimatedSecondsByLine = workout.lines.map((line, index) => line.segments.map(segment => estimatedSetSeconds(line, segment, overrides[index])));
    const catalogSetSeconds = {};
    delete workout.estimatedSecondsPerSetByLine;
    Object.assign(workout, {startTime: dayjs(now).format('HH:mm'), endTime: null, durationMinutes: null,
        warmUpMinutes: null, trainingMinutes: null, cardioMinutes: null, stretchingMinutes: null});
    workout.lines.forEach((line, index) => {
        catalogSetSeconds[line.exerciseId] = overrides[index] ?? null;
        line.exerciseDurationMilliseconds = 0;
        line.exerciseElapsedBySegment = [];
        line.omitFromActual = false;
    });
    const timer = createPhaseTimer({});
    if (workout.lines.length) switchPhaseTimer(timer, guidedPhaseKey(workout.lines[0]), now);
    guidedWorkoutState.draft = {
        workout,
        defaultRestSeconds,
        estimateVersion: 2,
        estimatedSecondsByLine,
        catalogSetSeconds,
        currentStep: 0,
        timer,
        exerciseTimer: {lineIndex: workout.lines.length ? 0 : null, segmentIndex: workout.lines.length ? 0 : null, pendingMilliseconds: 0, startedAt: workout.lines.length && timer.runningPhase ? now : null},
        restTimer: null,
        preparation: null,
        recordingKey: crypto.randomUUID()
    };
    ensureGuidedDraftIdentity(guidedWorkoutState.draft);
    guidedWorkoutState.draft.originalEstimateSeconds = remainingGuidedWorkoutSeconds(guidedWorkoutState.draft, now);
    persist();
}

const keyForGuidedEdit = () => crypto.randomUUID();

export function ensureGuidedDraftIdentity(draft) {
    draft.workout.lines.forEach(line => {
        line.guidedLineKey ||= keyForGuidedEdit();
        line.segments.forEach(segment => { segment.guidedSegmentKey ||= keyForGuidedEdit(); });
    });
    if (!draft.plannedTargetsBySegmentKey) {
        draft.plannedTargetsBySegmentKey = {};
        draft.workout.lines.forEach((line, lineIndex) => line.segments.forEach((segment, segmentIndex) => {
            const target = draft.workout.plannedTargets[lineIndex]?.segments[segmentIndex];
            if (target) draft.plannedTargetsBySegmentKey[segment.guidedSegmentKey] = {...target};
        }));
    }
    if (!draft.completedSegmentKeys) {
        const steps = guidedWorkoutSteps(draft.workout);
        draft.completedSegmentKeys = steps.slice(0, draft.currentStep || 0).map(step => draft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey);
    }
    draft.preparedRest ??= null;
    if (draft.preparedRest?.completedStep != null) {
        const step = guidedWorkoutSteps(draft.workout)[draft.preparedRest.completedStep];
        const line = draft.workout.lines[step.lineIndex];
        draft.preparedRest = {lineKey: line.guidedLineKey, phase: guidedPhaseKey(line), phaseWasRunning: draft.preparedRest.phaseWasRunning ?? true};
    }
}

function legacyGuidedEditEstimate(line, segment, planned) {
    if (planned?.durationSeconds > 0) return planned.durationSeconds;
    if (planned?.repetitions > 0) return planned.repetitions * 3;
    return legacyEstimatedSetSeconds(line, segment);
}

function editedCatalogSetSeconds(draft, form) {
    const captured = {...draft.catalogSetSeconds};
    const previousIds = new Set(draft.workout.lines.map(line => line.exerciseId));
    form.lines.forEach((line, index) => {
        if (!previousIds.has(line.exerciseId) && captured[line.exerciseId] === undefined) {
            captured[line.exerciseId] = form.estimatedSecondsPerSetByLine?.[index] ?? null;
        }
    });
    const retainedIds = new Set(form.lines.filter(line => line.guidedLineKey).map(line => line.exerciseId));
    for (const id of previousIds) {
        if (captured[id] !== undefined || retainedIds.has(id)) continue;
        // Once legacy lines are gone, keep their common snapshot, or use the ordinary fallback for a new set.
        const estimates = new Set(draft.workout.lines.flatMap((line, index) => line.exerciseId === id ? draft.estimatedSecondsByLine[index] : []));
        captured[id] = estimates.size === 1 ? [...estimates][0] : null;
    }
    return captured;
}

export function applyGuidedWorkoutEdit(draft, form, now = Date.now()) {
    reconcileGuidedEdit(draft, form, now);
    persist();
}

function keepFinalRestOpen(draft, now) {
    draft.reviewing = false;
    draft.workout.endTime = null;
    if (!draft.timer) return;
    if (draft.restTimer && !draft.restTimer.paused) {
        const phase = draft.restTimer.phase || draft.preparedRest?.phase;
        if (phase && draft.timer.runningPhase !== phase) switchPhaseTimer(draft.timer, phase, now);
    } else {
        pausePhaseTimer(draft.timer, now);
    }
}

function reconcileGuidedEdit(draft, form, now) {
    ensureGuidedDraftIdentity(draft);
    finishGuidedPreparation(draft, now);
    const oldSteps = guidedWorkoutSteps(draft.workout);
    const oldExecutionKeys = oldSteps.map(step => draft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey);
    const oldCurrent = oldSteps[draft.currentStep] || null;
    const reviewEdit = draft.reviewing || !oldCurrent;
    const oldCurrentKey = oldCurrent && draft.workout.lines[oldCurrent.lineIndex].segments[oldCurrent.segmentIndex].guidedSegmentKey;
    const elapsedTimer = draft.exerciseTimer;
    if (!reviewEdit && elapsedTimer.lineIndex != null && elapsedTimer.segmentIndex != null) {
        const line = draft.workout.lines[elapsedTimer.lineIndex];
        const elapsed = elapsedTimer.pendingMilliseconds + (elapsedTimer.startedAt == null ? 0 : Math.max(0, now - elapsedTimer.startedAt));
        line.exerciseElapsedBySegment[elapsedTimer.segmentIndex] = elapsed;
        line.exerciseDurationMilliseconds = exerciseDurationMilliseconds(line);
    }
    const oldSegmentByKey = new Map(draft.workout.lines.flatMap(line => line.segments.map((segment, index) => [segment.guidedSegmentKey, {line, segment, elapsed: line.exerciseElapsedBySegment[index] || 0, estimate: draft.estimatedSecondsByLine[draft.workout.lines.indexOf(line)][index]}])));
    const oldLineByKey = new Map(draft.workout.lines.map(line => [line.guidedLineKey, line]));
    const oldKeys = new Set(oldSegmentByKey.keys());
    const lines = form.lines.map(line => ({
        ...line,
        guidedLineKey: line.guidedLineKey || keyForGuidedEdit(),
        imageUrl: line.imageUrl ?? oldLineByKey.get(line.guidedLineKey)?.imageUrl,
        exerciseDurationMilliseconds: oldLineByKey.get(line.guidedLineKey)?.exerciseDurationMilliseconds || 0,
        unassignedExerciseMilliseconds: oldLineByKey.get(line.guidedLineKey)?.unassignedExerciseMilliseconds,
        exerciseElapsedBySegment: [],
        omitFromActual: false,
        segments: line.segments.map(segment => {
            const guidedSegmentKey = segment.guidedSegmentKey || keyForGuidedEdit();
            return {
                guidedSegmentKey,
                skipped: segment.skipped || false,
                repetitions: segment.repetitions,
                breaths: segment.breaths,
                durationSeconds: line.trackingMode === 'REPS' || line.stretchingUnit === 'BREATHS' ? null : (segment.durationMinutes || 0) * 60 + (segment.durationRemainder || 0),
                guidedMinutes: segment.durationMinutes || 0,
                guidedSeconds: segment.durationRemainder || 0,
                weight: segment.weight,
                speedKph: segment.speedKph,
                cadenceRpm: segment.cadenceRpm,
                distanceKm: segment.distanceKm,
                inclinePercent: segment.inclinePercent,
                resistanceLevel: segment.resistanceLevel,
            };
        })
    }));
    const catalogSetSeconds = editedCatalogSetSeconds(draft, form);
    const estimateByLine = lines.map(line => line.segments.map(segment => {
        const original = oldSegmentByKey.get(segment.guidedSegmentKey);
        if (original) return original.estimate;
        const catalogSeconds = catalogSetSeconds[line.exerciseId];
        if (draft.estimateVersion === 2) return estimatedSetSeconds(line, segment, catalogSeconds);
        return catalogSeconds ?? legacyGuidedEditEstimate(line, segment, draft.plannedTargetsBySegmentKey[segment.guidedSegmentKey]);
    }));
    lines.forEach(line => {
        line.exerciseElapsedBySegment = line.segments.map(segment => oldSegmentByKey.get(segment.guidedSegmentKey)?.elapsed || 0);
        line.exerciseDurationMilliseconds = exerciseDurationMilliseconds(line);
    });
    const completed = new Set(draft.completedSegmentKeys);
    const nextDraft = {
        ...draft,
        workout: {...draft.workout, note: form.note || null, plannedSessionName: form.plannedSessionName || null,
            saunaSession: form.saunaSession, saunaRoundsMinutes: [...form.saunaRoundsMinutes],
            plannedSaunaRoundsMinutes: form.plannedSaunaRoundsMinutes, lines, plannedTargets: draft.workout.plannedTargets},
        estimatedSecondsByLine: estimateByLine,
        catalogSetSeconds,
        completedSegmentKeys: [...completed].filter(key => lines.some(line => line.segments.some(segment => segment.guidedSegmentKey === key)))
    };
    const retainsRestOwner = rest => lines.some(line => rest.lineKey ? line.guidedLineKey === rest.lineKey : guidedPhaseKey(line) === rest.phase);
    if (draft.preparedRest && !retainsRestOwner(draft.preparedRest)) nextDraft.preparedRest = null;
    if (draft.restTimer) {
        const rest = draft.restTimer;
        if (rest.lineKey || rest.phase) {
            if (!retainsRestOwner(rest)) nextDraft.restTimer = null;
        } else {
            // An older countdown could belong to either a deferred choice or the current exercise.
            const line = oldCurrent && draft.workout.lines[oldCurrent.lineIndex];
            if (!nextDraft.preparedRest && !lines.some(candidate => candidate.guidedLineKey === line?.guidedLineKey)) nextDraft.restTimer = null;
            else if (!draft.preparedRest && line) nextDraft.restTimer = {...rest, lineKey: line.guidedLineKey, phase: guidedPhaseKey(line)};
        }
    }
    if (reviewEdit && form.timing) {
        Object.assign(nextDraft.workout, form.timing);
        nextDraft.timer = draft.timer ? {...draft.timer, elapsed: {...draft.timer.elapsed}} : createPhaseTimer(form.timing);
        pausePhaseTimer(nextDraft.timer, now);
        for (const {key} of workoutPhases) {
            // Keep measured seconds when the displayed rounded phase was not corrected.
            if (Math.ceil(nextDraft.timer.elapsed[key] / 60000) !== form.timing[key]) nextDraft.timer.elapsed[key] = form.timing[key] * 60000;
        }
    }
    const steps = guidedWorkoutSteps(nextDraft.workout);
    const segmentKeyAt = step => nextDraft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey;
    let chosenKey = oldCurrentKey && steps.some(step => segmentKeyAt(step) === oldCurrentKey) ? oldCurrentKey : null;
    if (!chosenKey) chosenKey = oldExecutionKeys.find(key => oldKeys.has(key) && !completed.has(key) && steps.some(step => segmentKeyAt(step) === key)) || null;
    if (!chosenKey) chosenKey = steps.map(segmentKeyAt).find(key => !oldKeys.has(key) && !completed.has(key)) || null;
    const currentIndex = chosenKey && !(reviewEdit && !oldCurrent) ? steps.findIndex(step => segmentKeyAt(step) === chosenKey) : steps.length;
    nextDraft.currentStep = currentIndex;
    nextDraft.reviewing = reviewEdit || !chosenKey;
    if (reviewEdit && !oldCurrent) nextDraft.completedSegmentKeys = steps.map(segmentKeyAt);
    if (!reviewEdit) nextDraft.workout.endTime = chosenKey || nextDraft.workout.saunaSession ? null : new Date(now).toISOString();
    const current = steps[currentIndex];
    let prepareAfterRoundEdit = false;
    if (nextDraft.preparedRest?.betweenRounds && !draft.restTimer) {
        // Reordering the exercises can leave the same cursor on a different round boundary.
        const completedKey = draft.completedSegmentKeys.at(-1);
        const previous = steps.find(step => segmentKeyAt(step) === completedKey);
        const transition = previous && guidedStepTransition(nextDraft.workout, previous, current, nextDraft.defaultRestSeconds);
        if (!transition?.restSeconds) {
            nextDraft.preparedRest = null;
            prepareAfterRoundEdit = !!transition?.preparationSeconds;
        } else if (!transition.betweenRounds) {
            const {lineKey, phase, phaseWasRunning} = nextDraft.preparedRest;
            nextDraft.preparedRest = {lineKey, phase, phaseWasRunning, durationSeconds: transition.restSeconds};
        }
    }
    const currentPhase = current && guidedPhaseKey(nextDraft.workout.lines[current.lineIndex]);
    nextDraft.exerciseTimer = {
        lineIndex: current?.lineIndex ?? null,
        segmentIndex: current?.segmentIndex ?? null,
        pendingMilliseconds: current ? nextDraft.workout.lines[current.lineIndex].exerciseElapsedBySegment[current.segmentIndex] || 0 : 0,
        startedAt: !reviewEdit && current && draft.timer?.runningPhase && !nextDraft.restTimer ? now : null
    };
    if (reviewEdit || !current) nextDraft.preparation = null;
    else {
        const currentLine = nextDraft.workout.lines[current.lineIndex];
        if (prepareAfterRoundEdit || (!draft.restTimer && !draft.preparedRest && !sameGuidedExercise(draft.workout.lines[oldCurrent.lineIndex], currentLine))) {
            beginGuidedPreparation(nextDraft, now);
        } else if (nextDraft.preparation || waitsForRestChoice(nextDraft, currentLine)) nextDraft.exerciseTimer.startedAt = null;
    }
    if (!current && (nextDraft.restTimer || nextDraft.preparedRest)) {
        keepFinalRestOpen(nextDraft, now);
    } else if (!current && (draft.restTimer || draft.preparedRest)) {
        if (nextDraft.timer?.runningPhase) pausePhaseTimer(nextDraft.timer, now);
        if (!nextDraft.workout.saunaSession) nextDraft.workout.endTime ??= new Date(now).toISOString();
    } else if (!reviewEdit) {
        if (draft.timer?.runningPhase && !current) pausePhaseTimer(draft.timer, now);
        else if (draft.timer?.runningPhase && draft.timer.runningPhase !== currentPhase) switchPhaseTimer(draft.timer, currentPhase, now);
    }
    Object.assign(draft, nextDraft);
}

export function saveGuidedWorkoutDraft() { persist(); }

export function prepareManualWorkoutTransfer(source, form, now = Date.now()) {
    const draft = JSON.parse(JSON.stringify(source));
    reconcileGuidedEdit(draft, form, now);
    const sourceSteps = guidedWorkoutSteps(source.workout);
    if (!sourceSteps[source.currentStep]) draft.reviewing = source.reviewing ?? !sourceSteps.length;
    if (draft.preparation) setPreparationPaused(draft.preparation, true, now);
    const runningPhase = draft.timer?.runningPhase;
    const exerciseTimer = draft.exerciseTimer;
    if (exerciseTimer.lineIndex != null && exerciseTimer.segmentIndex != null) {
        const line = draft.workout.lines[exerciseTimer.lineIndex];
        if (exerciseTimer.startedAt != null) exerciseTimer.pendingMilliseconds += Math.max(0, now - exerciseTimer.startedAt);
        exerciseTimer.startedAt = null;
        line.exerciseElapsedBySegment[exerciseTimer.segmentIndex] = exerciseTimer.pendingMilliseconds;
        line.exerciseDurationMilliseconds = exerciseDurationMilliseconds(line);
    }
    if (draft.timer) pausePhaseTimer(draft.timer, now);
    const phases = draft.timer ? roundedPhaseMinutes(draft.timer) : {};
    const sauna = draft.workout.saunaSession ? draft.workout.saunaRoundsMinutes.reduce((sum, minutes) => sum + (minutes || 0), 0) : 0;
    const completed = new Set(draft.completedSegmentKeys);
    const workout = {...draft.workout, id: null, recordingKey: draft.recordingKey, ...phases,
        ...(draft.timer ? {durationMinutes: Object.values(phases).reduce((sum, minutes) => sum + minutes, sauna)} : {}),
        lines: draft.workout.lines.filter(line => !line.omitFromActual).map(line => {
            const segments = line.segments.map(segment => ({...segment, pendingGuided: !segment.skipped && !completed.has(segment.guidedSegmentKey)}));
            return {...line, exerciseDurationSeconds: Math.floor(line.exerciseDurationMilliseconds / 1000),
                sets: line.trackingMode === 'CARDIO' ? [] : segments, intervals: line.trackingMode === 'CARDIO' ? segments : []};
        })};
    const rest = draft.restTimer;
    if (rest && !rest.paused) rest.pausedRemainingMilliseconds = Math.max(0, rest.endsAt - now);
    return {workout, timer: draft.timer, guidedResume: {draft, runningPhase}};
}
// Transferred drafts created before guided checkpoints retain the recording key,
// per-set pending/skip flags and phase totals, but only a per-line exercise total.
function legacyManualCheckpoint(form) {
    const workout = {workoutDate: form.workoutDate, plannedTargets: form.plannedTargets || [], lines: []};
    return {workout, recordingKey: form.recordingKey, currentStep: 0, completedSegmentKeys: [],
        plannedTargetsBySegmentKey: {}, estimatedSecondsByLine: [],
        catalogSetSeconds: Object.fromEntries(form.lines.map(line => [line.exerciseId, null])), exerciseTimer: {}, restTimer: null};
}

export function exerciseDurationMilliseconds(line) {
    return line.exerciseElapsedBySegment.reduce((sum, value) => sum + (value || 0), line.unassignedExerciseMilliseconds || 0);
}

function restoredGuidedDraft(manual, form, timing, now) {
    const resume = manual.guidedResume;
    const draft = resume ? JSON.parse(JSON.stringify(resume.draft)) : legacyManualCheckpoint(form);
    const reviewing = resume ? draft.reviewing ?? !guidedWorkoutSteps(draft.workout).length : null;
    const savedEnd = draft.workout.endTime;
    const completed = new Set();
    form.lines.forEach(line => line.segments.forEach(segment => {
        if (segment.guidedSegmentKey && !segment.skipped && !segment.pendingGuided) completed.add(segment.guidedSegmentKey);
    }));
    reconcileGuidedEdit(draft, form, now);
    if (!resume) draft.workout.lines.forEach((line, index) => {
        const source = form.lines[index];
        line.unassignedExerciseMilliseconds = (source.exerciseDurationSeconds || 0) * 1000;
        line.exerciseDurationMilliseconds = exerciseDurationMilliseconds(line);
        const targets = draft.workout.plannedTargets.filter(target => target.exerciseName === line.exerciseName);
        if (targets.length === 1 && targets[0].segments.length === line.segments.length) {
            line.segments.forEach((segment, i) => { draft.plannedTargetsBySegmentKey[segment.guidedSegmentKey] = targets[0].segments[i]; });
        }
    });
    const steps = guidedWorkoutSteps(draft.workout);
    const nextIndex = steps.findIndex(step => !completed.has(draft.workout.lines[step.lineIndex].segments[step.segmentIndex].guidedSegmentKey));
    const current = steps[nextIndex];
    draft.completedSegmentKeys = [...completed];
    draft.currentStep = current ? nextIndex : steps.length;
    draft.reviewing = !current && (reviewing ?? true);
    const restRemoved = (resume?.draft.restTimer || resume?.draft.preparedRest) && !draft.restTimer && !draft.preparedRest;
    const endTime = form.endTimeManual ? timing.endTime : savedEnd ?? (restRemoved ? draft.workout.endTime : null);
    Object.assign(draft.workout, timing, {endTime: current ? null : endTime});
    const phase = manual.runningPhase || (!resume?.phaseChanged && resume?.runningPhase);
    if (resume?.draft.timer || !resume || resume.phaseChanged || Object.values(manual.elapsed).some(Boolean)) {
        draft.timer = {elapsed: {...manual.elapsed}, runningPhase: manual.runningPhase, startedAt: manual.startedAt};
        pausePhaseTimer(draft.timer, now);
        if (phase && (current || draft.restTimer)) {
            const key = draft.restTimer ? phase : guidedPhaseKey(draft.workout.lines[current.lineIndex]);
            switchPhaseTimer(draft.timer, key, now);
        }
    }
    if (draft.restTimer) {
        const rest = draft.restTimer;
        if (resume.phaseChanged) rest.paused = !manual.runningPhase;
        if (!rest.paused) {
            rest.endsAt = now + rest.pausedRemainingMilliseconds;
            rest.pausedRemainingMilliseconds = null;
        }
    }
    if (!current && (draft.restTimer || draft.preparedRest)) keepFinalRestOpen(draft, now);
    draft.exerciseTimer = {lineIndex: current?.lineIndex ?? null, segmentIndex: current?.segmentIndex ?? null,
        pendingMilliseconds: current ? draft.workout.lines[current.lineIndex].exerciseElapsedBySegment[current.segmentIndex] : 0,
        startedAt: current && !draft.reviewing && !draft.restTimer && !draft.preparation
            && !waitsForRestChoice(draft, draft.workout.lines[current.lineIndex]) && draft.timer?.runningPhase ? now : null};
    if (!current) draft.preparation = null;
    else if (draft.preparation) setPreparationPaused(draft.preparation, !!draft.timer && !draft.timer.runningPhase, now);
    return draft;
}

export async function returnManualWorkoutToGuided(editor, form, timing) {
    const manual = timerState.draft;
    if (timerState.editor !== editor || !manual?.form.recordingKey) return false;
    if (!await openGuidedWorkoutEditor(editor)) throw new Error('This guided workout is open in another tab. Close it there first.');
    try {
        if (guidedWorkoutState.editor !== editor || timerState.editor !== editor || timerState.draft !== manual) return false;
        if (guidedWorkoutState.draft) throw new Error('Close or finish the existing guided workout before switching.');
        const draft = restoredGuidedDraft(manual, form, timing, Date.now());
        moveWorkoutDraft(storageKey, draft);
        guidedWorkoutState.draft = draft;
        timerState.draft = null;
        return true;
    } finally {
        closeGuidedWorkoutEditor(editor);
    }
}
export function discardGuidedWorkoutDraft() { guidedWorkoutState.draft = null; persist(); }
export function discardSavedGuidedWorkoutDraft(email, recordingKey) {
    const key = `guided-workout-v1:${email}`;
    const stored = JSON.parse(localStorage.getItem(key));
    if (stored?.recordingKey === recordingKey) localStorage.removeItem(key);
    if (storageKey === key && guidedWorkoutState.draft?.recordingKey === recordingKey) guidedWorkoutState.draft = null;
}
export function resumeGuidedWorkout() { guidedWorkoutState.resumeRequest += 1; }
export function requestGuidedWorkoutDiscard() { guidedWorkoutState.discardRequest += 1; }
export function startGuidedWorkout(source) { guidedWorkoutState.startSource = source; guidedWorkoutState.startRequest += 1; }
