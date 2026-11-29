import {displayNumber} from '../i18n/format.js';

export function formatCalories(value) {
    return value === null ? '—' : displayNumber(value, {minimumFractionDigits: 2, maximumFractionDigits: 2});
}
