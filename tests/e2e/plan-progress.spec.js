const {test, expect} = require('@playwright/test');
const {googleClientScript} = require('../fixtures/dashboard.cjs');

const progress = {
    planId: 7, goal: 'Build strength', confirmed: true, trackingStartDate: '2026-04-04', planStartDate: '2026-04-04', plannedFinishDate: '2026-05-29',
    actualFinishDate: null, targetWeeks: 4, currentStreak: 2, achievedDate: null, elapsedDays: 21, totalDays: 56,
    weeks: [
        {startDate: '2026-04-04', fromDate: '2026-04-04', throughDate: '2026-04-10', workoutDates: [], trainingDates: [], qualifies: false},
        {startDate: '2026-04-11', fromDate: '2026-04-11', throughDate: '2026-04-17', workoutDates: ['2026-04-13','2026-04-16'], trainingDates: ['2026-04-13','2026-04-16'], qualifies: true},
        {startDate: '2026-04-18', fromDate: '2026-04-18', throughDate: '2026-04-24', workoutDates: ['2026-04-20','2026-04-23'], trainingDates: ['2026-04-20','2026-04-23'], qualifies: true}
    ]
};

async function openProgress(page, path, current, previous = []) {
    await page.route('https://accounts.google.com/gsi/client', route => route.fulfill({contentType: 'application/javascript', body: googleClientScript}));
    await page.route('**/api/**', route => {
        const path = new URL(route.request().url()).pathname;
        if (path === '/api/auth/me') return route.fulfill({json: {authenticated: true, email: 'owner@example.test'}});
        if (path === '/api/profile') return route.fulfill({json: {}});
        if (path === '/api/workout-plans/current/progress') return current ? route.fulfill({json: current}) : route.fulfill({status: 204});
        if (path === '/api/workout-plans') return route.fulfill({json: {items: previous}});
        if (path === '/api/workout-plans/7/progress') return route.fulfill({json: {...progress, actualFinishDate: '2026-04-24'}});
        return route.fulfill({json: []});
    });
    await page.route(url => url.pathname === '/plan/progress', route =>
        route.fulfill({path: require('node:path').resolve(__dirname, '../../dist/index.html')}));
    await page.goto(path);
}

for (const width of [390, 1280]) {
    test(`walking plan shows logged walks through review at ${width}px`, async ({page}, testInfo) => {
        await page.setViewportSize({width, height: 844});
        const plan = {...progress, confirmed: false, planStartDate: '2026-12-07', reviewDate: '2026-12-13',
            plannedFinishDate: null, totalDays: null, sessionProgress: {logged: 0, planned: 3, walksOnly: true}};
        await openProgress(page, '/plan/progress', plan);
        const section = page.getByRole('region', {name: 'Planned walks'});
        const bar = section.getByRole('progressbar', {name: 'Planned walks'});
        await expect(section.getByText('7 Dec 2026 – 13 Dec 2026')).toBeVisible();
        await expect(bar).toHaveAttribute('aria-valuenow', '0');
        for (const [logged, percent] of [[1, '33'], [3, '100']]) {
            plan.sessionProgress.logged = logged;
            await page.reload();
            await expect(bar).toHaveAttribute('aria-valuenow', percent);
            await expect(bar).toHaveAttribute('aria-valuetext', `${logged} of 3 logged`);
            await expect(section.getByText(`${logged} of 3 logged`)).toBeVisible();
            if (logged === 1) await testInfo.attach('walks-' + width, {body: await page.screenshot(), contentType: 'image/png'});
        }
        await expect(page.getByRole('progressbar')).toHaveCount(1);
        expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
    });

    test(`plan progress shows separate counts and dates at ${width}px`, async ({page}, testInfo) => {
        await page.setViewportSize({width, height: 844});
        await openProgress(page, '/plan/progress', {...progress, reviewDate: '2026-04-24',
            sessionProgress: {logged: 4, planned: 6, walksOnly: false}});
        await expect(page.getByRole('progressbar', {name: 'Planned sessions'})).toHaveAttribute('aria-valuetext', '4 of 6 logged');
        await expect(page.getByRole('heading', {name: 'Build strength'})).toBeVisible();
        const goal = page.getByRole('progressbar', {name: 'Goal progress'});
        const time = page.getByRole('progressbar', {name: 'Time elapsed'});
        await expect(goal).toHaveAttribute('aria-valuenow', '50');
        await expect(goal).toHaveCSS('height', '30px');
        await expect(time).toHaveAttribute('aria-valuenow', '38');
        await expect(time).toHaveAttribute('aria-valuetext', '3 of 8 weeks elapsed');
        await expect(page.getByText('29 May 2026')).toBeVisible();
        await expect(page.getByText('Actual finish')).toHaveCount(0);
        await expect(page.getByText('No workouts recorded')).not.toBeVisible();
        await expect(page.getByRole('link', {name: 'Weekly plan'})).toHaveAttribute('href', '/workouts?tab=plan');
        expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(width);
        await testInfo.attach('plan-progress-' + width, {body: await page.screenshot(), contentType: 'image/png'});
        await page.getByText('Weekly history', {exact: true}).click();
        await expect(page.getByText('No workouts recorded')).toBeVisible();
        await expect(page.getByText('Weekly target met')).toHaveCount(2);
    });
}

test('the most recent archived plan keeps its actual finish and schedule link', async ({page}) => {
    await openProgress(page, '/plan/progress', null, [{id: 7}]);
    await expect(page.getByText('Actual finish', {exact: true})).toBeVisible();
    await expect(page.getByRole('link', {name: 'Weekly plan'})).toHaveAttribute('href', '/workouts?tab=plan&planId=7');
});

test('unconfirmed plans never show invented percentages', async ({page}) => {
    await openProgress(page, '/plan/progress', {...progress, confirmed: false, plannedFinishDate: null, totalDays: null});
    await expect(page.getByText('No milestone was set for this plan.')).toBeVisible();
    await expect(page.getByRole('progressbar')).toHaveCount(0);
    await expect(page.getByText('Not set', {exact: true})).toBeVisible();
});

test('an empty plan history shows the starting state', async ({page}) => {
    await openProgress(page, '/plan/progress', null);
    await expect(page.getByText('No weekly plan yet.')).toBeVisible();
});

test('the goal editor confirms a milestone only after an explicit duration and finish', async ({page}) => {
    const goal = {goal: progress.goal, startDate: '2026-04-04', reviewDate: null, principles: [], priorities: [], actions: [], notes: null};
    const draft = {...progress, goalStartDate: goal.startDate, reviewDate: '2026-05-01', confirmed: false, plannedFinishDate: null};
    let saved = null;
    await page.route('https://accounts.google.com/gsi/client', route => route.fulfill({contentType: 'application/javascript', body: googleClientScript}));
    await page.route('**/api/**', route => {
        const path = new URL(route.request().url()).pathname;
        if (path === '/api/auth/me') return route.fulfill({json: {authenticated: true, email: 'owner@example.test'}});
        if (path === '/api/profile') return route.fulfill({json: {}});
        if (path === '/api/coaching-plan') return route.fulfill({json: goal});
        if (path === '/api/workout-plans/current/progress') return route.fulfill({json: draft});
        if (path === '/api/workout-plans/7/milestone') {
            saved = route.request().postDataJSON();
            return route.fulfill({json: {...draft, ...saved}});
        }
        return route.fulfill({json: []});
    });
    await page.addInitScript(() => window.history.replaceState({}, '', '/plan'));
    await page.goto('/');
    const confirm = page.getByRole('button', {name: 'Confirm milestone'});
    await expect(page.getByLabel('Consecutive weeks')).toHaveValue('');
    await expect(page.getByLabel('Planned finish date')).toHaveValue('');
    await confirm.click();
    await expect(page.getByText('Choose a finish date on or after both start dates.')).toBeVisible();
    expect(saved).toBeNull();
    await page.getByLabel('Consecutive weeks').fill('4');
    await page.getByLabel('Planned finish date').fill('2026-05-29');
    await confirm.click();
    await expect(page.getByRole('button', {name: 'Save milestone'})).toBeVisible();
    expect(saved).toEqual({goal: goal.goal, goalStartDate: goal.startDate, planStartDate: progress.planStartDate,
        targetWeeks: 4, plannedFinishDate: '2026-05-29', confirmed: true});
    await expect(page.getByRole('link', {name: 'Plan progress'})).toHaveAttribute('href', '/plan/progress?planId=7');
});
