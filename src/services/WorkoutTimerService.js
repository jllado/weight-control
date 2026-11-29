
import {t as i18nText} from '../i18n/language.js';
import {reactive} from 'vue';
import {readWorkoutDraft, loadLockedWorkoutDraft, moveWorkoutDraft, touchesWorkoutDraft} from './WorkoutDraftHandoff';

export const workoutPhases = [
    {key: 'warmUpMinutes', get label() { return i18nText('Warm-up'); }},
    {key: 'trainingMinutes', get label() { return i18nText('Training'); }},
    {key: 'cardioMinutes', get label() { return i18nText('Cardio'); }},
    {key: 'stretchingMinutes', get label() { return i18nText('Stretching'); }}
];
export const timerState = reactive({draft: null, editor: null, resumeRequest: 0});
let storageKey;
let accountGeneration = 0;
let releaseEditor;
let editorReleased = Promise.resolve();

function persist() {
    if (timerState.draft) localStorage.setItem(storageKey, JSON.stringify(timerState.draft));
    else localStorage.removeItem(storageKey);
}

export function selectTimerAccount(email) {
    accountGeneration += 1;
    closeTimerEditor();
    storageKey = email ? `workout-timer-v1:${email}` : null;
    timerState.draft = storageKey ? readWorkoutDraft(storageKey) : null;
}

window.addEventListener('storage', event => {
    if (storageKey && !timerState.editor && touchesWorkoutDraft(storageKey, event.key)) timerState.draft = readWorkoutDraft(storageKey);
});

export function prepareTimerDiscard() {
    const generation = accountGeneration;
    const expected = JSON.stringify(timerState.draft);
    return async () => {
        if (generation !== accountGeneration) return 'changed';
        const editor = Symbol('discard-timer');
        if (!await openTimerEditor(editor)) return 'busy';
        try {
            if (generation !== accountGeneration || timerState.editor !== editor || JSON.stringify(timerState.draft) !== expected) return 'changed';
            discardTimer();
            return 'discarded';
        } finally {
            closeTimerEditor(editor);
        }
    };
}

export async function openTimerEditor(editor) {
    if (timerState.editor === editor) return true;
    if (timerState.editor) return false;
    const key = storageKey;
    const generation = accountGeneration;
    await editorReleased;
    if (generation !== accountGeneration) return false;
    return new Promise((resolve, reject) => {
        editorReleased = navigator.locks.request(`${key}:editor`, {ifAvailable: true}, async lock => {
            if (!lock || generation !== accountGeneration) { resolve(false); return; }
            // Read after acquiring the lock: another tab may have just updated the draft.
            const loaded = await loadLockedWorkoutDraft(key);
            if (loaded.busy || generation !== accountGeneration) { resolve(false); return; }
            timerState.draft = loaded.draft;
            timerState.editor = editor;
            await new Promise(release => { releaseEditor = release; resolve(true); });
        }).catch(reject);
    });
}

export function closeTimerEditor(editor) {
    if (editor && timerState.editor !== editor) return;
    if (releaseEditor) releaseEditor();
    releaseEditor = null;
    timerState.editor = null;
}

export function createTimerDraft(form) {
    timerState.draft = {
        form: JSON.parse(JSON.stringify(form)),
        ...createPhaseTimer(form)
    };
    persist();
}

export function saveTimerForm(form) {
    timerState.draft.form = JSON.parse(JSON.stringify(form));
    persist();
}

export function createTransferredTimerDraft(form, timer, guidedResume) {
    const draft = {form: JSON.parse(JSON.stringify(form)), guidedResume, ...(timer || createPhaseTimer({}))};
    // Publish only after durable storage succeeds; a failed handoff keeps both prior drafts.
    moveWorkoutDraft(storageKey, draft);
    timerState.draft = draft;
}

export function phaseMilliseconds(draft, key, now = Date.now()) {
    return draft.elapsed[key] + (draft.runningPhase === key ? Math.max(0, now - draft.startedAt) : 0);
}

export function createPhaseTimer(minutes) {
    return {elapsed: Object.fromEntries(workoutPhases.map(({key}) => [key, (minutes[key] || 0) * 60000])), runningPhase: null, startedAt: null};
}

export function pausePhaseTimer(draft, now = Date.now()) {
    if (draft.runningPhase) draft.elapsed[draft.runningPhase] = phaseMilliseconds(draft, draft.runningPhase, now);
    draft.runningPhase = null;
    draft.startedAt = null;
}

export function switchPhaseTimer(draft, key, now = Date.now()) {
    pausePhaseTimer(draft, now);
    draft.runningPhase = key;
    draft.startedAt = now;
}

export function roundedPhaseMinutes(draft) {
    return Object.fromEntries(workoutPhases.map(({key}) => [key, Math.ceil(draft.elapsed[key] / 60000)]));
}

export function stopPhase(now = Date.now()) {
    if (timerState.draft.guidedResume) timerState.draft.guidedResume.phaseChanged = true;
    pausePhaseTimer(timerState.draft, now);
    persist();
}

export function startPhase(key, now = Date.now()) {
    if (timerState.draft.guidedResume) timerState.draft.guidedResume.phaseChanged = true;
    switchPhaseTimer(timerState.draft, key, now);
    persist();
}

export function setPhaseMinutes(key, minutes) {
    timerState.draft.elapsed[key] = minutes * 60000;
    persist();
}

export function discardTimer() {
    localStorage.removeItem(storageKey);
    timerState.draft = null;
}

// Capture the owner and recording before sending the asynchronous save request.
export function onTimerSaved(editor) {
    const draft = timerState.editor === editor ? timerState.draft : null;
    const key = storageKey;
    return () => {
        if (!draft) return;
        if (draft.form.recordingKey) {
            const saved = JSON.parse(localStorage.getItem(key));
            if (saved?.form.recordingKey === draft.form.recordingKey) localStorage.removeItem(key);
            if (key === storageKey && timerState.draft?.form.recordingKey === draft.form.recordingKey) timerState.draft = null;
        } else if (timerState.draft === draft && timerState.editor === editor) discardTimer();
    };
}

export function resumeTimer() { timerState.resumeRequest += 1; }

export function formatElapsed(milliseconds) {
    const seconds = Math.floor(milliseconds / 1000);
    return [Math.floor(seconds / 3600), Math.floor(seconds / 60) % 60, seconds % 60].map(value => String(value).padStart(2, '0')).join(':');
}
