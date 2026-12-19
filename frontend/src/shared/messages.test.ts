import { expect, test } from 'vitest';
import template from '../../../src/main/resources/templates/PublicRcaCaseController/graph.html?raw';
import { MESSAGE_KEYS } from './messages';

test('the template gives the page every text that it uses, under the right key', () => {
    const given = [...template.matchAll(/'([\w.]+)': \/\*\[\[#\{([\w.]+)\}\]\]\*\//g)];
    expect(given.map(([, key]) => key).sort()).toEqual([...MESSAGE_KEYS].sort());
    given.forEach(([, key, text]) => expect(text).toBe(key));
});
