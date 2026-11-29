const {test, expect} = require('@playwright/test');
const {profile, googleClientScript} = require('../fixtures/dashboard.cjs');

const ownerEmail = 'owner@example.invalid';

async function openOwner(page, path, language = 'en') {
    const account = {authenticated: true, accessRole: 'OWNER', email: ownerEmail, displayName: 'Fixture owner', onboardingComplete: true, language};
    const receipt = {languageWrites: [], invitations: [], invitationWrites: [], recipeWrites: []};
    let signedIn = true;
    await page.setViewportSize({width: 1280, height: 900});
    // The test's static server lacks the SPA fallback used by production for direct links and reloads.
    await page.context().route('**' + path, async route => {
        const response = await route.fetch({url: new URL('/', route.request().url()).href});
        await route.fulfill({response});
    });
    await page.context().route('https://accounts.google.com/gsi/client', route => route.fulfill({contentType: 'application/javascript', body: googleClientScript}));
    await page.context().route('**/api/**', async route => {
        const request = route.request();
        const path = new URL(request.url()).pathname;
        if (path === '/api/auth/me') return signedIn ? route.fulfill({json: account}) : route.fulfill({status: 403});
        if (path === '/api/auth/logout') {
            signedIn = false;
            return route.fulfill({status: 204});
        }
        if (path === '/api/profile') return route.fulfill({json: profile});
        if (path === '/api/account/preferences') {
            receipt.languageWrites.push(request.postDataJSON());
            account.language = request.postDataJSON().language;
            return route.fulfill({json: account});
        }
        if (path === '/api/urge-pauses') return route.fulfill({json: {pause: null, serverNow: new Date().toISOString()}});
        if (path === '/api/dishes/71') {
            if (request.method() !== 'GET') receipt.recipeWrites.push(request.postDataJSON());
            const nutrients = {quantity: 1, calories: 100, proteinGrams: 2, carbohydrateGrams: 22, fatGrams: null};
            return route.fulfill({json: {id: 71, name: 'Rice bowl', servings: 2, ingredients: [{
                name: 'Rice', unit: 'SERVING', ...nutrients, reference: nutrients
            }]}});
        }
        if (path === '/api/admin/beta/invitations' && request.method() === 'GET') return route.fulfill({json: receipt.invitations});
        if (path === '/api/admin/beta/invitations' && request.method() === 'POST') {
            const {email} = request.postDataJSON();
            receipt.invitationWrites.push({method: 'POST', email});
            const row = {id: 51, email, status: 'INVITED'};
            receipt.invitations.push(row);
            return route.fulfill({json: row});
        }
        if (path === '/api/admin/beta/invitations/51' && request.method() === 'DELETE') {
            receipt.invitationWrites.push({method: 'DELETE', id: 51});
            receipt.invitations[0].status = 'REVOKED';
            return route.fulfill({status: 204});
        }
        return route.fulfill({json: []});
    });
    await page.goto(path);
    return receipt;
}

async function openAccountItem(page, account, item) {
    await page.getByRole('button', {name: account, exact: true}).click();
    await page.getByRole('menuitem', {name: item, exact: true}).click();
}

test('invite-only beta owner language changes keep unsaved dish edits and persist the account preference', async ({page}) => {
    const receipt = await openOwner(page, '/dishes/71/edit');
    await expect(page.getByLabel('Dish name', {exact: true})).toHaveValue('Rice bowl');
    await page.getByLabel('Dish name', {exact: true}).fill('My new rice recipe');
    await openAccountItem(page, 'Account', 'Language');
    const dialog = page.getByRole('dialog');
    await dialog.getByRole('combobox').click();
    await page.getByRole('option', {name: 'Español'}).click();
    await dialog.getByRole('button', {name: 'Listo', exact: true}).click();
    await expect(page.getByLabel('Nombre del plato', {exact: true})).toHaveValue('My new rice recipe');
    await expect(page.getByRole('button', {name: 'Guardar el plato'})).toBeVisible();
    expect(receipt.recipeWrites).toEqual([]);
    expect(receipt.languageWrites).toEqual([{language: 'es'}]);
    page.once('dialog', warning => warning.accept());
    await page.reload();
    await expect(page.getByLabel('Nombre del plato', {exact: true})).toHaveValue('Rice bowl');
});

test('invite-only beta owner invitations require explicit confirmation to revoke access', async ({page}) => {
    const receipt = await openOwner(page, '/dishes/71/edit', 'es');
    const email = 'invited.tester@example.invalid';
    await openAccountItem(page, 'Cuenta', 'Invitaciones a la beta');
    const invitations = page.getByRole('dialog', {name: 'Invitaciones a la beta', exact: true});
    await invitations.getByLabel('Correo de Google').fill(email);
    await invitations.getByRole('button', {name: 'Invitar', exact: true}).click();
    await expect(invitations.locator('.invitation-row')).toContainText(email + ' · Invitación pendiente');
    await invitations.getByRole('button', {name: 'Revocar acceso'}).click();
    const revoke = page.getByRole('dialog', {name: 'Revocar acceso', exact: true});
    await expect(revoke).toContainText(email);
    await revoke.getByRole('button', {name: 'Cancelar'}).click();
    await expect(revoke).toHaveCount(0);
    expect(receipt.invitationWrites).toEqual([{method: 'POST', email}]);
    await invitations.getByRole('button', {name: 'Revocar acceso'}).click();
    await revoke.getByRole('button', {name: 'Revocar', exact: true}).click();
    await expect(invitations.locator('.invitation-row')).toContainText(email + ' · Revocada');
    await expect(invitations.getByRole('button', {name: 'Revocar acceso'})).toHaveCount(0);
    expect(receipt.invitationWrites).toEqual([{method: 'POST', email}, {method: 'DELETE', id: 51}]);
});

test('invite-only beta signing out in another tab immediately clears a dirty owner editor', async ({page, context}) => {
    const receipt = await openOwner(page, '/dishes/71/edit');
    const dishName = page.getByLabel('Dish name', {exact: true});
    await expect(dishName).toHaveValue('Rice bowl');
    await dishName.click();
    await dishName.fill('Private unsaved owner recipe');
    const dialogs = [];
    page.on('dialog', async dialog => { dialogs.push(dialog.type()); await dialog.dismiss(); });
    await page.evaluate(() => window.addEventListener('storage', event => {
        if (event.key === 'harmonovo-account-change') queueMicrotask(() => {
            sessionStorage.setItem('dirty-dish-exposed-after-account-change', String(!!document.querySelector('#recipe-name')));
        });
    }));

    const otherTab = await context.newPage();
    await otherTab.setViewportSize({width: 1280, height: 900});
    await otherTab.goto('/dishes/71/edit');
    await openAccountItem(otherTab, 'Account', 'Log out');
    await expect(otherTab).toHaveURL(/\/login$/);
    await expect(page).toHaveURL(url => url.pathname === '/login');
    await expect(dishName).toHaveCount(0);
    expect(await page.evaluate(() => sessionStorage.getItem('dirty-dish-exposed-after-account-change'))).toBe('false');
    expect(dialogs).toEqual([]);
    expect(receipt.recipeWrites).toEqual([]);
});

test('invite-only beta Spanish skip keeps the exercise and records its remaining guided sets as skipped', async ({page}) => {
    const key = 'guided-workout-v1:' + ownerEmail;
    await page.addInitScript(storageKey => {
        const segments = [{repetitions: 8, weight: 5}, {repetitions: 6, weight: 5}];
        const line = {exerciseId: 72, exerciseName: 'Fixture squat', exerciseType: 'TRAINING', trackingMode: 'REPS', segments};
        localStorage.setItem(storageKey, JSON.stringify({
            recordingKey: '0e1b4ebe-1fd9-4ccd-b747-a287bb341d38', currentStep: 0,
            workout: {workoutDate: '2026-11-29', plannedTargets: [{segments}], lines: [line], saunaRoundsMinutes: []}
        }));
    }, key);
    await openOwner(page, '/workouts/guided', 'es');
    await page.getByRole('button', {name: 'Más acciones', exact: true}).click();
    await page.getByRole('menuitem', {name: 'Omitir', exact: true}).click();
    const dialog = page.getByRole('dialog', {name: 'Omitir Fixture squat?', exact: true});
    await dialog.getByRole('button', {name: 'Omitir', exact: true}).click();
    await expect.poll(() => page.evaluate(storageKey => JSON.parse(localStorage.getItem(storageKey)).workout.lines[0], key))
        .toMatchObject({exerciseId: 72, omitFromActual: false, segments: [{skipped: true}, {skipped: true}]});
});
