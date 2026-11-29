import {get, patch} from './api';
import userProfileService from './UserProfileService';
import {displayLanguage, preferredLanguage} from '../i18n/language';

// A browser session cookie is shared between tabs. Clear any dashboard left open
// under the previous identity as soon as sign-in or sign-out changes that cookie.
export const accountChangeKey = 'harmonovo-account-change';

export function announceAccountChange(kind) {
    const change = kind + ':' + crypto.randomUUID();
    localStorage.setItem(accountChangeKey, change);
    return change;
}

async function clearDeviceNotifications() {
    if (!navigator.serviceWorker) return;
    const registration = await navigator.serviceWorker.getRegistration();
    if (!registration) return;
    const subscription = await registration.pushManager?.getSubscription();
    if (subscription) await subscription.unsubscribe();
    const notifications = await registration.getNotifications?.();
    notifications?.forEach(notification => notification.close());
}

export async function applySession(state, account) {
    // Responses from the preceding single-owner release did not contain an access role.
    const role = account.accessRole ?? 'OWNER';
    if (!['TESTER', 'OWNER'].includes(role)) throw new Error('Unsupported account role');
    if (role === 'TESTER') await clearDeviceNotifications();
    const profile = role === 'OWNER' ? await userProfileService.get() : null;
    state.user = {mail: account.email, profile, role, onboardingComplete: account.onboardingComplete ?? true};
    displayLanguage.value = account.language ?? 'en';
    state.authenticated = account.authenticated;
}

export function restoreSession(state) {
    return get('/auth/me').then(account => applySession(state, account));
}

export function clearSession(state) {
    state.authenticated = false;
    state.user = {mail: undefined, profile: null, role: null, onboardingComplete: false};
    displayLanguage.value = preferredLanguage(navigator.languages);
}

export async function saveLanguage(language) {
    const account = await patch('/account/preferences', {language});
    displayLanguage.value = account.language;
}
