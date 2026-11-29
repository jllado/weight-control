import {get, put, del} from './api';

export const betaDashboard = date => get('/beta/dashboard?date=' + encodeURIComponent(date));
export const saveBetaRoutines = (routines, completeOnboarding) => put('/beta/routines', {routines, completeOnboarding});
export const recordBetaCheckIn = (key, date, completed) => put('/beta/routines/' + encodeURIComponent(key) + '/check-ins/' + date, {completed});
export const saveBetaWeight = (date, measurement) => put('/beta/weight/' + date, measurement);
export const deleteBetaWeight = date => del('/beta/weight/' + date);
export const saveBetaReflection = (date, text) => put('/beta/reflections/' + date, {text});
export const deleteBetaReflection = date => del('/beta/reflections/' + date);
export const exportBetaAccount = () => get('/beta/export');
export const closeBetaAccount = () => del('/beta/account');
