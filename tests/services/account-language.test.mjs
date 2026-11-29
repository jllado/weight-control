import {strict as assert} from 'node:assert';
import {test} from 'node:test';
import {preferredLanguage, translate} from '../../src/i18n/language.js';

test('invite-only beta chooses a supported initial language and keeps original English', () => {
    assert.equal(preferredLanguage(['ca-ES', 'es-ES', 'en']), 'es');
    assert.equal(preferredLanguage(['en-GB', 'es']), 'en');
    assert.equal(preferredLanguage(['de']), 'en');
    assert.equal(translate('New', 'en'), 'New');
    assert.equal(translate('New', 'es'), 'Nuevo');
});
