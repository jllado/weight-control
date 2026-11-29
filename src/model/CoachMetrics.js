
import {t as i18nText} from '../i18n/language.js';
import dayjs from 'dayjs';
import {displayLocale} from '../i18n/format.js';

function chart(title, labels, datasets, options = {}) {
    return {
        data: {labels, datasets},
        options: {
            locale: displayLocale(),
            plugins: {title: {display: true, text: i18nText(title)}},
            ...options
        }
    };
}

export function buildPlanProgressChart(reflections) {
    return chart('Plan progress /10', reflections.map(reflection => dayjs(reflection.date).format('DD/MM/YYYY')), [{
        label: i18nText('Plan progress'), borderColor: '#1a36c1', fill: false, data: reflections.map(reflection => reflection.planProgressScore)
    }], {scales: {y: {min: 1, max: 10, ticks: {stepSize: 1}}}});
}

export function buildWorkoutAssessmentChart(workouts) {
    const assessed = workouts.filter(workout => workout.goalAlignmentScore !== null);
    const labels = assessed.map(workout => dayjs(workout.date).format('DD/MM/YYYY'));
    return chart('Workout assessments /10', labels, [
        {label: i18nText('Goal alignment'), borderColor: '#0a9396', fill: false, data: assessed.map(workout => workout.goalAlignmentScore)},
        {label: i18nText('Training demand'), borderColor: '#ee9b00', fill: false, data: assessed.map(workout => workout.estimatedTrainingDemandScore)}
    ], {scales: {y: {min: 1, max: 10, ticks: {stepSize: 1}}}});
}

export function buildWeeklyWorkoutCharts(weeks) {
    const labels = weeks.map(week => `${dayjs(week.startDate).format('DD/MM')}–${dayjs(week.endDate).format('DD/MM')}`);
    return {
        sessions: chart('Training days per week', labels, [{label: i18nText('Training days'), borderColor: '#0a9396', fill: false, data: weeks.map(week => week.totals.workoutCount)}]),
        duration: chart('Timed training per week', labels, [{label: i18nText('Minutes'), borderColor: '#bb3e03', fill: false, data: weeks.map(week => week.totals.totalDurationSeconds / 60)}]),
        distance: chart('Distance per week', labels, [{label: i18nText('Distance km'), borderColor: '#8338ec', fill: false, data: weeks.map(week => week.totals.totalDistanceKm)}]),
        calories: chart('Workout calories per week', labels, [{label: i18nText('Calories'), borderColor: '#9c6644', fill: false, data: weeks.map(week => week.totals.totalCalories)}]),
        volume: chart('Strength volume per week', labels, [{label: i18nText('kg × reps'), borderColor: '#1976d2', fill: false, data: weeks.map(week => week.totals.strengthVolumeKg)}])
    };
}

export function buildWorkoutDetailCharts(workouts) {
    const labels = workouts.map(workout => dayjs(workout.date).format('DD/MM/YYYY'));
    return {
        duration: chart('Timed training per training day', labels, [{label: i18nText('Minutes'), borderColor: '#bb3e03', fill: false, data: workouts.map(workout => workout.totals.totalDurationSeconds / 60)}]),
        distance: chart('Distance per training day', labels, [{label: i18nText('Distance km'), borderColor: '#8338ec', fill: false, data: workouts.map(workout => workout.totals.totalDistanceKm)}]),
        calories: chart('Workout calories per training day', labels, [{label: i18nText('Calories'), borderColor: '#9c6644', fill: false, data: workouts.map(workout => workout.totals.totalCalories)}]),
        volume: chart('Strength volume per training day', labels, [{label: i18nText('kg × reps'), borderColor: '#1976d2', fill: false, data: workouts.map(workout => workout.totals.strengthVolumeKg)}])
    };
}
