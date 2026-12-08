import {appState} from '../state';
import {madridDate} from '../model/PlanningWeek';
import {dashboardStatusRoute} from '../model/DashboardNavigation';
import dashboardService from './DashboardService';

export async function openSavedWorkout(router, workout) {
    const user = appState().user;
    const origin = router.currentRoute.value;
    const date = madridDate(workout.workoutDate);
    let dashboardDate = user.dashboardDate;
    if (!dashboardDate) {
        try {
            dashboardDate = (await dashboardService.get()).anchorDate;
        } catch {
            // The workout is already saved. It can still be shown in the diary.
        }
        if (appState().user !== user || router.currentRoute.value !== origin) return;
    }
    const destination = date === dashboardDate ? dashboardStatusRoute(date)
        : {name: 'WorkoutDiary', query: {tab: 'diary'}, state: {savedWorkout: {id: workout.id, date}}};
    const sameLocation = router.resolve(destination).fullPath === router.currentRoute.value.fullPath;
    return router.push({...destination, force: true, replace: sameLocation});
}
