
import {t as i18nText} from '../i18n/language.js';
import {get, post, put, del} from './api';
import {foodPayload, quantityLabel} from '../model/Dish';

export default {
    async get_all() {
        return (await get('/foods')).map(food => ({...food, label: i18nText('{0} · {1} · {2} kcal', food.name, quantityLabel(food), food.calories)}));
    },
    save(food) { return food.id ? put(`/foods/${food.id}`, foodPayload(food)) : post('/foods', foodPayload(food)); },
    delete(id) { return del(`/foods/${id}`); }
};
