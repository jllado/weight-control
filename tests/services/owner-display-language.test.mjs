import assert from 'node:assert/strict';
import {test} from 'node:test';
import {displayLanguage} from '../../src/i18n/language.js';
import {foodTitle, preloadDate} from '../../src/model/MealDayCopy.js';
import {backPainTrendNumber} from '../../src/model/BackPainTrends.js';
import {getMoodOption} from '../../src/model/Mood.js';

test('existing owner data follows the selected language while a saved food name remains verbatim', context => {
    const initial = displayLanguage.value;
    context.after(() => { displayLanguage.value = initial; });
    const food = [{name: 'Morning'}, {name: 'Arroz'}];
    const mood = getMoodOption(4);
    displayLanguage.value = 'en';
    assert.equal(foodTitle(food), 'Morning + 1 food');
    assert.equal(backPainTrendNumber(1.25), '1.25');
    assert.equal(preloadDate('2026-11-02'), 'Mon, 02/11/2026');
    assert.equal(mood.label, 'Good');
    displayLanguage.value = 'es';
    assert.equal(foodTitle(food), 'Morning + 1 alimento');
    assert.equal(backPainTrendNumber(1.25), '1,25');
    assert.match(preloadDate('2026-11-02'), /^lun\.?[,] 02\/11\/2026$/);
    assert.notEqual(mood.label, 'Good');
});
