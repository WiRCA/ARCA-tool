import { describe, expect, test } from 'vitest';
import english from '../../../src/main/resources/messages.properties?raw';
import finnish from '../../../src/main/resources/messages_fi.properties?raw';
import { MESSAGE_KEYS } from './messages';

const sources = import.meta.glob<string>(['../**/*.{ts,tsx}', '!../api/**', '!../**/*.test.ts'], { query: '?raw', import: 'default', eager: true });
const templates = import.meta.glob<string>('../../../src/main/resources/templates/**/*.html', { query: '?raw', import: 'default', eager: true });

/** The files that a page consists of. */
function files(path: string, found = new Set<string>()): Set<string> {
    if (found.has(path)) return found;
    found.add(path);
    for (const [, imported] of sources[path]!.matchAll(/from '(\.[^']+)'/g)) {
        const base = new URL(imported!, new URL(path, 'file:///src/shared/')).pathname.replace('/src/', '../').replace('../shared/', './');
        const file = [`${base}.ts`, `${base}.tsx`].find(it => it in sources);
        if (file) files(file, found);
    }
    return found;
}

test.each([['English', english], ['Finnish', finnish]])('every text of the pages exists in %s', (_, properties) => {
    const keys = new Set([...properties.matchAll(/^([\w.]+)\s*=/gm)].map(([, key]) => key));
    expect(MESSAGE_KEYS.filter(key => !keys.has(key))).toEqual([]);
});

describe('the template gives the page every text that it uses', () => {
    const pages = Object.keys(sources).flatMap(path => path.match(/^\.\.\/([\w-]+)\/main\.tsx$/)?.[1] ?? []);
    test.each(pages)('%s', page => {
        const template = Object.values(templates).find(it => it.includes(`'${page}'`));
        const groups = [...template!.match(/@pageMessages\.of\(([^)]*)\)/)![1]!.matchAll(/'([^']+)'/g)].map(([, group]) => group!);
        const text = [...files(`../${page}/main.tsx`)].filter(path => path !== './messages.ts').map(path => sources[path]).join();
        const used = MESSAGE_KEYS.filter(key => text.includes(`'${key}'`));
        expect(used.length).toBeGreaterThan(0);
        expect(used.filter(key => !groups.some(group => key === group || key.startsWith(`${group}.`)))).toEqual([]);
    });
});
