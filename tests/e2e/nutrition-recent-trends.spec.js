const {test, expect} = require('@playwright/test');
const {mockBackPainHome} = require('../fixtures/back-pain-chart.cjs');
const {dashboard, nutrientTargetsForDate} = require('../fixtures/dashboard.cjs');

const date = '2026-08-12';
const limits = [{effectiveFrom: date, percent: 10}, {effectiveFrom: '2026-08-01', percent: 6}, {effectiveFrom: null, percent: 10}];
const food = {name: 'Dinner', calories: 2250, saturatedFatGrams: 20, proteinGrams: 100, carbohydrateGrams: 200, fatGrams: 100,
    saturatedFatSource: 'Food label', saturatedFatEstimated: false, quantity: 1, unit: 'SERVING'};
const meal = {id: 1, date, mealType: 'DINNER', mealSequence: 1, calories: 2250, proteinGrams: 100, carbohydrateGrams: 200,
    fatGrams: 100, dishes: [food]};

function day(date, grams, extra = {}) {
    return {date, completed: true, calories: 2250, nutrients: {saturatedFatGrams: grams, totalFoods: 1, mealsWithoutFoods: 0,
        saturatedFatCoverage: {foodsWithValues: 1, estimatedFoods: 0}, ...extra}};
}

test('daily saturated fat and its historical chart use each day’s actual calories, setting and coverage', async ({page}, testInfo) => {
    await mockBackPainHome(page, {records: []});
    await page.route('**/api/dashboard', route => route.fulfill({json: {...dashboard, lastCompletedDashboardDate: date}}));
    await page.route('**/api/meals', route => route.fulfill({json: [meal]}));
    await page.route('**/api/meals/saturated-fat-limits?*', route => route.fulfill({json: limits}));
    await page.route('**/api/nutrition/targets?*', route => route.fulfill({json: nutrientTargetsForDate(date)}));
    const rows = [
        day('2026-07-13', 18), day('2026-08-01', 40), day('2026-08-03', null), day('2026-08-04', 20, {totalFoods: 2}),
        day('2026-08-05', 14, {totalFoods: 2}), ...[14, 15, 16, 17, 18, 19, 20].map((grams, index) =>
            day(`2026-08-${String(index + 6).padStart(2, '0')}`, grams)),
        {...day('2026-08-13', 80), completed: false}
    ];
    rows[rows.length - 3].nutrients = {saturatedFatGrams: 19, totalFoods: 0, mealsWithoutFoods: 1,
        saturatedFatCoverage: {foodsWithValues: 0, estimatedFoods: 0},
        unitemizedSaturatedFatEstimates: [{grams: 19, source: 'Meal estimate', mealType: 'DINNER', mealSequence: 1}]};
    await page.route('**/api/nutrition/daily-summaries*', route => route.fulfill({json: rows}));
    await page.goto('/');
    await page.locator('.home-panels-tabs').getByRole('tab', {name: 'Nutrition'}).click();
    const daily = page.getByRole('region', {name: 'Daily nutrients'});
    const saturated = daily.getByRole('button', {name: /^Saturated fat details:/});
    await expect(saturated).toHaveText('20 g');
    await expect(saturated).toHaveClass(/target-met/);
    await expect(daily.getByText('Within 25 g limit', {exact: true})).toBeVisible();
    await saturated.click();
    await expect(page.getByRole('dialog')).toContainText('1 of 1 foods have a value');
    await expect(page.getByRole('dialog')).toContainText('Daily limit based on 10% of 2250 kcal.');
    await page.keyboard.press('Escape');
    const trend = page.getByRole('region', {name: 'Nutrient trends'}).locator('.nutrient-trend-row').filter({hasText: 'Trend Saturated fat:'});
    await expect(trend.locator('.trend-average')).toHaveText('19 g/day');
    await expect(trend.locator('.trend-change [aria-hidden]')).toHaveText('+1');
    await expect(trend.locator('.recent-trend')).toHaveCount(0);
    for (const width of [376, 1280]) {
        await page.setViewportSize({width, height: 900});
        await expect(daily).toBeVisible();
        expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true);
        await daily.screenshot({path: testInfo.outputPath(`daily-saturated-fat-${width}.png`)});
    }
    await page.locator('.dashboard-charts-trigger').scrollIntoViewIfNeeded();
    await page.locator('#measures-chart').getByRole('tab', {name: 'Nutrition', exact: true}).click();
    const chart = page.getByRole('img', {name: 'Saturated fat nutrient trend', exact: true});
    await expect(chart).toBeVisible();
    await expect(chart).toHaveAccessibleDescription(/2026-08-04: ≥20 g partial lower bound .*Above 15 g limit/);
    await expect(chart).toHaveAccessibleDescription(/2026-08-05: ≥14 g partial lower bound .*Partial total · Limit 15 g/);
    await expect(chart).toHaveAccessibleDescription(/2026-08-11: 19 g \(includes estimates\).*Above 15 g limit/);
    await expect(chart).toHaveAccessibleDescription(/2026-08-12: 20 g · Within 25 g limit/);
    await expect(chart).not.toHaveAccessibleDescription(/2026-08-13/);
});
