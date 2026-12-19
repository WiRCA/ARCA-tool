// One person opens cases of different sizes. See README.md.
import { check } from 'k6';
import { createCase, openGraph, register, useSession, warmUp } from './support/arca.js';

const SIZES = [50, 200, 1000];

export const options = {
    setupTimeout: '3m',
    vus: 1,
    iterations: 60,
    summaryTrendStats: ['med', 'p(95)', 'max', 'count'],
    thresholds: {
        checks: ['rate==1'],
        // These always pass: k6 shows the values of a tag only if they have a threshold
        ...Object.fromEntries(SIZES.map(size => [`http_req_duration{causes:${size}}`, ['max>=0']])),
    },
};

export function setup() {
    const session = register();
    const cases = SIZES.map(size => ({ size, path: createCase(session, size).path }));
    cases.forEach(({ path }) => warmUp(path));
    return { session, cases };
}

export default function ({ session, cases }) {
    useSession(session);
    for (const { size, path } of cases) {
        const page = openGraph(path, { name: 'page', causes: String(size) });
        check(page, { 'page has the graph': ({ causeIds }) => causeIds && causeIds.length === size });
    }
}
