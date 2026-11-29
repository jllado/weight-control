import {ref} from 'vue';
import spanish from './spanish.js';

export function preferredLanguage(languages) {
    for (const tag of languages) {
        const language = tag.toLowerCase().split('-')[0];
        if (language === 'es' || language === 'en') return language;
    }
    return 'en';
}

export const displayLanguage = ref(preferredLanguage(navigator.languages));

export function translate(message, language = displayLanguage.value, values = []) {
    const localized = language === 'es' ? spanish[message] ?? message : message;
    return values.length ? localized.replace(/\{(\d+)\}/g, (placeholder, index) => values[index] ?? placeholder) : localized;
}

export function t(message, ...values) {
    return translate(message, displayLanguage.value, values);
}
