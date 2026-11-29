const {test, expect} = require('@playwright/test');
const {googleClientScript} = require('../fixtures/dashboard.cjs');

const today = '2026-11-29';
const emptyStats = {latest: null, previous: null, changeFromPrevious: null, changeFromFirst: null, average7Days: null, count7Days: 0};
const examples = [['walk', 'Go for a walk'], ['stretch', 'Do some stretches'], ['read', 'Read before bed']];

async function betaFixture(page, {onboardingComplete = true, language = 'en', weights = []} = {}) {
    await page.clock.setFixedTime(new Date(today + 'T12:00:00Z'));
    const account = {email: 'tester@example.invalid', displayName: 'Tester', authenticated: true, accessRole: 'TESTER', onboardingComplete, language};
    const records = {
        routines: examples.map(([key, name]) => ({key, name, frequency: 'DAILY', selected: false, periods: []})),
        weights, checkIns: [], reflections: [], unexpected: [], batches: [], closed: 0
    };
    const replaceDated = (rows, day, body) => [...rows.filter(row => row.date !== day), ...(body ? [{...body, date: day}] : [])].sort((a, b) => a.date.localeCompare(b.date));
    await page.route('https://accounts.google.com/gsi/client', route => route.fulfill({contentType: 'application/javascript', body: googleClientScript}));
    await page.route('**/api/**', async route => {
        const request = route.request();
        const url = new URL(request.url());
        const path = url.pathname.slice(4);
        const method = request.method();
        const ok = () => route.fulfill({status: 204});
        if (path === '/auth/me') return route.fulfill({json: account});
        if (path === '/account/preferences') {
            Object.assign(account, request.postDataJSON());
            return route.fulfill({json: account});
        }
        if (path === '/beta/dashboard') {
            const date = url.searchParams.get('date');
            const history = records.weights.filter(weight => weight.date <= date);
            const latest = history.at(-1);
            const previous = history.at(-2) ?? null;
            const week = history.filter(row => Date.parse(date) - Date.parse(row.date) < 7 * 86400000);
            const checkIns = records.checkIns.filter(entry => entry.date <= date);
            const saturday = new Date(date + 'T12:00:00Z');
            saturday.setUTCDate(saturday.getUTCDate() - (saturday.getUTCDay() + 1) % 7);
            const weekStart = saturday.toISOString().slice(0, 10);
            return route.fulfill({json: {date, weekStart, weightHistory: history, checkIns,
                routines: records.routines.map(routine => ({...routine, completed: checkIns.some(entry => entry.key === routine.key && entry.date >= (routine.frequency === 'DAILY' ? date : weekStart))})),
                reflections: records.reflections.filter(entry => entry.date <= date),
                weightStats: latest ? {latest, previous, changeFromPrevious: previous ? latest.weight - previous.weight : null, changeFromFirst: previous ? latest.weight - history[0].weight : null,
                    average7Days: week.length >= 2 ? week.reduce((sum, row) => sum + row.weight, 0) / week.length : null, count7Days: week.length} : emptyStats}});
        }
        if (path === '/beta/routines' && method === 'PUT') {
            const batch = request.postDataJSON();
            records.batches.push(batch);
            for (const choice of batch.routines) {
                const existing = records.routines.find(routine => routine.key === choice.key);
                const periods = choice.selected ? [{startDate: today, endDate: null, frequency: choice.frequency}] : [];
                if (existing) Object.assign(existing, choice, {periods});
                else records.routines.push({...choice, periods});
            }
            if (batch.completeOnboarding) account.onboardingComplete = true;
            return ok();
        }
        const check = path.match(/^\/beta\/routines\/([^/]+)\/check-ins\/(.+)$/);
        if (check) {
            records.checkIns = records.checkIns.filter(entry => entry.key !== check[1] || entry.date !== check[2]);
            if (request.postDataJSON().completed) records.checkIns.push({key: check[1], date: check[2], frequency: records.routines.find(routine => routine.key === check[1]).frequency});
            return ok();
        }
        const measure = path.match(/^\/beta\/(weight|reflections)\/(.+)$/);
        if (measure) {
            const field = measure[1] === 'weight' ? 'weights' : 'reflections';
            records[field] = replaceDated(records[field], measure[2], method === 'DELETE' ? null : request.postDataJSON());
            return ok();
        }
        if (path === '/beta/export') return route.fulfill({json: {profile: account, reflections: records.reflections}});
        if (path === '/beta/account' && method === 'DELETE') { records.closed++; return ok(); }
        records.unexpected.push(method + ' ' + path);
        return route.fulfill({status: 403});
    });
    return records;
}

async function openAccountItem(page, account, label) {
    await page.getByRole('button', {name: account, exact: true}).click();
    await page.getByRole('menuitem', {name: label, exact: true}).click();
}

test('invite-only beta can skip onboarding, revisit, record and undo a custom weekly routine', async ({page}) => {
    const records = await betaFixture(page, {onboardingComplete: false});
    await page.goto('/');
    await page.getByRole('button', {name: 'Skip for now'}).click();
    await expect(page.getByText('Week Score', {exact: true})).toBeVisible();
    expect(records.batches).toEqual([{routines: [], completeOnboarding: true}]);
    await page.getByRole('button', {name: 'Choose routines'}).click();
    await page.getByText('Go for a walk', {exact: true}).click();
    await page.getByLabel('Custom routine').fill('Read a chapter');
    await page.getByRole('button', {name: 'Add', exact: true}).click();
    await page.getByLabel('Custom routine').fill(' read a chapter ');
    await page.getByRole('button', {name: 'Next', exact: true}).click();
    await expect(page.locator('.frequency-row')).toHaveCount(2);
    await page.locator('.frequency-row').filter({hasText: 'Read a chapter'}).getByRole('combobox').click();
    await page.getByRole('option', {name: 'Weekly'}).click();
    await page.getByRole('button', {name: 'Save', exact: true}).click();
    await expect(page.getByRole('tab', {name: 'Daily', exact: true})).toBeVisible();
    await page.getByRole('tab', {name: 'Weekly', exact: true}).click();
    const weekly = page.getByRole('tabpanel', {name: 'Weekly', exact: true});
    await expect(weekly).toContainText('Best: 0 weeks');
    await expect(weekly.getByRole('columnheader', {name: 'Streak'})).toBeVisible();
    await expect(weekly.getByRole('columnheader', {name: 'Fails'})).toBeVisible();
    await page.getByRole('button', {name: 'Complete Read a chapter'}).click();
    await page.getByRole('button', {name: 'Undo Read a chapter'}).click();
    await expect(page.getByRole('button', {name: 'Complete Read a chapter'})).toBeVisible();
    await page.reload();
    await page.getByRole('tab', {name: 'Weekly', exact: true}).click();
    await expect(page.getByRole('button', {name: 'Complete Read a chapter'})).toBeVisible();
    expect(records.routines.filter(routine => routine.name === 'Read a chapter')).toHaveLength(1);
    expect(records.routines.find(routine => routine.name === 'Read a chapter').frequency).toBe('WEEKLY');
    expect(records.checkIns).toHaveLength(0);
    expect(records.unexpected).toEqual([]);
});

test('invite-only beta weight form, as-of dates, chart gaps and responsive layouts', async ({page}, testInfo) => {
    const records = await betaFixture(page, {weights: [
        {date: '2026-11-24', weight: 80, bodyFat: 19, muscleMass: null}, {date: '2026-11-27', weight: 81, bodyFat: null, muscleMass: 58}
    ]});
    await page.goto('/?tab=body');
    await expect(page.locator('.body-metrics')).toContainText('27 Nov 2026');
    await expect(page.locator('.body-metrics')).toContainText('80.5 kg');
    await expect(page.locator('.body-metrics')).toContainText('+1 kg');
    for (const width of [376, 390, 575, 640, 960, 1280]) {
        await page.setViewportSize({width, height: 900});
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= window.innerWidth)).toBe(true);
        if ([390, 1280].includes(width)) await page.screenshot({path: testInfo.outputPath('tester-body-' + width + '.png'), fullPage: true});
    }
    await expect(page.getByRole('img', {name: 'Weight (kg)', exact: true})).toBeVisible();
    const module = require('node:fs').readdirSync('dist/assets').find(name => name.startsWith('auto.esm-'));
    await page.evaluate(async url => { window.testChart = (await import(url)).default; }, '/assets/' + module);
    const chart = page.getByRole('img', {name: 'Weight (kg)', exact: true});
    await expect.poll(() => chart.evaluate(canvas => window.testChart.getChart(canvas)?.data.datasets[0].data.map(point => point.y))).toEqual([80, null, 81]);
    await expect(page.getByText('Week ago', {exact: true})).toHaveCount(2);
    const charts = page.getByRole('region', {name: 'Charts', exact: true});
    for (const label of ['Year', 'All']) {
        await charts.getByText(label, {exact: true}).click();
        await expect(charts.getByRole('radio', {name: label, exact: true})).toBeChecked();
    }
    await charts.getByRole('tab', {name: 'Lost', exact: true}).click();
    await expect(charts.getByRole('img', {name: 'Change · Weight (kg)', exact: true})).toBeVisible();
    await charts.getByRole('tab', {name: 'Routines', exact: true}).click();
    await expect(charts.getByText('No records to chart yet.')).toBeVisible();
    await charts.getByRole('tab', {name: 'Measures', exact: true}).click();
    await page.getByRole('button', {name: 'Record weight'}).click();
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('spinbutton', {name: 'Weight (kg)', exact: true}).fill('82.25');
    await dialog.getByRole('button', {name: 'Save', exact: true}).click();
    await expect(page.locator('.body-metrics')).toContainText('82.25 kg');
    expect(records.weights.at(-1)).toEqual({date: today, weight: 82.25, bodyFat: null, muscleMass: null});
    await page.getByRole('button', {name: 'Previous Day'}).click();
    await expect(page.locator('.body-metrics')).toContainText('81 kg');
    await expect(page.locator('.body-metrics')).not.toContainText('82.25');
    await page.getByRole('button', {name: 'New Day'}).click();
    await page.getByRole('button', {name: 'Edit weight'}).click();
    await dialog.getByRole('spinbutton', {name: 'Body fat (%, optional)'}).fill('21');
    await dialog.getByRole('spinbutton', {name: 'Muscle mass (kg, optional)'}).fill('60');
    await dialog.getByRole('button', {name: 'Save', exact: true}).click();
    await expect(page.locator('.body-metrics')).toContainText('21 %');
    await charts.getByRole('tab', {name: 'Lost', exact: true}).click();
    const fatChange = charts.getByRole('img', {name: 'Change · Body fat (percentage points)', exact: true});
    await expect.poll(() => fatChange.evaluate(canvas => window.testChart.getChart(canvas)?.data.datasets[0].data.map(point => point.y))).toEqual([2]);
    await page.getByRole('button', {name: 'Delete weight'}).click();
    await dialog.getByRole('button', {name: 'Delete', exact: true}).click();
    await expect(page.getByRole('button', {name: 'Record weight'})).toBeVisible();
    expect(records.unexpected).toEqual([]);
});

test('invite-only beta journal previews only selected-day text before explicit copy, with private export and confirmed closure', async ({page, context}) => {
    const records = await betaFixture(page, {weights: [{date: '2026-11-27', weight: 74, bodyFat: null, muscleMass: null}]});
    records.reflections.push({date: '2026-11-27', text: 'Earlier private note'});
    await page.setViewportSize({width: 1280, height: 900});
    await context.grantPermissions(['clipboard-read', 'clipboard-write']);
    await page.goto('/');
    await page.getByRole('button', {name: 'Open Coach'}).click();
    const dialog = page.getByRole('dialog');
    await expect(dialog.getByRole('textbox')).toHaveValue(/Help me reflect/);
    await expect(dialog.getByRole('textbox')).not.toHaveValue(/74/);
    await expect(dialog.getByRole('textbox')).not.toHaveValue(/Earlier private note/);
    await expect(dialog.getByRole('link', {name: 'Open ChatGPT'})).toHaveAttribute('href', 'https://chatgpt.com/');
    await dialog.getByRole('button', {name: 'Close', exact: true}).click();
    await page.locator('#beta-reflection').fill('A walk after lunch helped.');
    await page.getByRole('button', {name: 'Save', exact: true}).click();
    await expect(page.locator('.journal-history')).toContainText('A walk after lunch helped.');
    await page.getByRole('button', {name: 'Preview for ChatGPT'}).click();
    const preview = await dialog.getByRole('textbox').inputValue();
    expect(preview).toContain('A walk after lunch helped.');
    expect(preview).not.toContain('tester@example.invalid');
    expect(preview).not.toContain('Earlier private note');
    await dialog.getByRole('button', {name: 'Copy text'}).click();
    await expect(dialog.getByRole('status')).toHaveText('Text copied');
    expect(await page.evaluate(() => navigator.clipboard.readText())).toBe(preview);
    await dialog.getByRole('button', {name: 'Close', exact: true}).click();
    await openAccountItem(page, 'Account', 'My data');
    const download = page.waitForEvent('download');
    await page.getByRole('button', {name: 'Export my data'}).click();
    expect((await download).suggestedFilename()).toBe('harmonovo.json');
    await page.getByRole('region', {name: 'My data'}).getByRole('button', {name: 'Close my account'}).click();
    await dialog.getByRole('button', {name: 'Cancel'}).click();
    await expect(dialog).toHaveCount(0);
    expect(records.closed).toBe(0);
    await page.getByRole('region', {name: 'My data'}).getByRole('button', {name: 'Close my account'}).click();
    await dialog.getByRole('button', {name: 'Close my account'}).click();
    await expect(page).toHaveURL(/\/login$/);
    expect(records.closed).toBe(1);
    expect(records.unexpected).toEqual([]);
});

test('invite-only beta Spanish wizard and menu search persist the language and scope destinations', async ({page}) => {
    const records = await betaFixture(page, {onboardingComplete: false});
    await page.setViewportSize({width: 1280, height: 900});
    await page.goto('/');
    await page.locator('#wizard-language').click();
    await page.getByRole('option', {name: 'Español'}).click();
    await expect(page.getByText('Elige tus rutinas', {exact: true})).toBeVisible();
    await page.getByText('Salir a caminar', {exact: true}).click();
    await page.getByRole('button', {name: 'Siguiente', exact: true}).click();
    await page.getByRole('button', {name: 'Guardar', exact: true}).click();
    await page.reload();
    await expect(page.getByText('Puntuación semanal', {exact: true})).toBeVisible();
    const search = page.locator('.navigation-search input');
    await search.fill('peso');
    await page.getByRole('option', {name: /Peso/}).click();
    await expect(page.getByRole('button', {name: 'Registrar peso'})).toBeVisible();
    await search.fill('medic');
    await expect(page.locator('.navigation-search-empty')).toBeVisible();
    expect(records.unexpected).toEqual([]);
});
