import {get, put} from './api';

export default {
    current() { return get('/workout-plans/current/progress'); },
    get(id) { return get(`/workout-plans/${encodeURIComponent(id)}/progress`); },
    save(id, milestone) { return put(`/workout-plans/${encodeURIComponent(id)}/milestone`, milestone); }
};
