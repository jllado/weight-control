import {watch} from 'vue';
import {defaultOptions} from 'primevue/config';
import {displayLocale} from './format.js';
import {displayLanguage, translate, t} from './language.js';

function translateControls(value) {
    if (typeof value === 'string') return translate(value, 'es');
    if (Array.isArray(value)) return value.map(translateControls);
    if (value && typeof value === 'object') return Object.fromEntries(Object.entries(value).map(([key, entry]) => [key, translateControls(entry)]));
    return value;
}

export function installLanguage(app) {
    app.config.globalProperties.$t = t;
    app.config.globalProperties.$displayLocale = displayLocale;
    const spanish = {...translateControls(defaultOptions.locale), dateFormat:'dd/mm/yy', firstDayOfWeek:1};
    const english = {...defaultOptions.locale, firstDayOfWeek:1};
    watch(displayLanguage, language => {
        document.documentElement.lang = language;
        app.config.globalProperties.$primevue.config.locale = language === 'es' ? spanish : english;
    }, {immediate:true});
}
