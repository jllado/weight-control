// The two mode-specific editors have independent, account-scoped Web Locks.
// Both locks are held while moving a recording. The revision also resolves a
// browser exit between publishing the destination and retiring the source.
const recordingKey = draft => draft?.recordingKey || draft?.form?.recordingKey;
const manualPrefix = 'workout-timer-v1:';
const guidedPrefix = 'guided-workout-v1:';

function counterpart(key) {
    return key.startsWith(manualPrefix)
        ? guidedPrefix + key.slice(manualPrefix.length)
        : manualPrefix + key.slice(guidedPrefix.length);
}

export function touchesWorkoutDraft(key, changedKey) {
    return changedKey === key || changedKey === counterpart(key);
}

function authoritative(key, draft, peer) {
    if (!recordingKey(draft) || recordingKey(draft) !== recordingKey(peer)) return draft;
    const revision = draft.handoffRevision || 0;
    const peerRevision = peer.handoffRevision || 0;
    // Before reverse transfers existed, the only possible destination was manual.
    return revision > peerRevision || revision === peerRevision && key.startsWith(manualPrefix) ? draft : null;
}

export function readWorkoutDraft(key) {
    const draft = JSON.parse(localStorage.getItem(key));
    if (!recordingKey(draft)) return draft;
    return authoritative(key, draft, JSON.parse(localStorage.getItem(counterpart(key))));
}

// Only retire an interrupted source after acquiring both mode locks. Storage
// event handlers may observe both copies, but must never delete another tab's draft.
export async function loadLockedWorkoutDraft(key) {
    const draft = readWorkoutDraft(key);
    if (!recordingKey(draft)) return {draft};
    const peerKey = counterpart(key);
    if (recordingKey(JSON.parse(localStorage.getItem(peerKey))) !== recordingKey(draft)) return {draft};
    return navigator.locks.request(peerKey + ':editor', {ifAvailable: true}, lock => {
        if (!lock) return {busy: true};
        const current = readWorkoutDraft(key);
        if (current && recordingKey(JSON.parse(localStorage.getItem(peerKey))) === recordingKey(current))
            localStorage.removeItem(peerKey);
        return {draft: current};
    });
}

export function moveWorkoutDraft(destinationKey, draft) {
    const sourceKey = counterpart(destinationKey);
    const source = readWorkoutDraft(sourceKey);
    if (recordingKey(source) !== recordingKey(draft) || readWorkoutDraft(destinationKey))
        throw new Error('The active workout changed. Reopen it before switching modes.');
    draft.handoffRevision = (source.handoffRevision || 0) + 1;
    localStorage.setItem(destinationKey, JSON.stringify(draft));
    try {
        localStorage.removeItem(sourceKey);
    } catch (error) {
        localStorage.removeItem(destinationKey);
        throw error;
    }
}
