import dayjs from 'dayjs';
import 'dayjs/locale/es.js';
import {displayLanguage} from './language.js';

export const displayLocale = () => displayLanguage.value === 'es' ? 'es-ES' : 'en-GB';
export const localizedDay = value => dayjs(value).locale(displayLanguage.value);
export const displayNumber = (value, options) => new Intl.NumberFormat(displayLocale(), options).format(value);
export const madridDateTime = (value, options) => new Intl.DateTimeFormat(displayLocale(), {timeZone: 'Europe/Madrid', ...options}).format(new Date(value));
