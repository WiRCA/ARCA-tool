// Many people with the same case open, some of them editing it. See README.md.
import http from 'k6/http';
import { check, sleep } from 'k6';
import exec from 'k6/execution';
import { Counter, Trend } from 'k6/metrics';
import { BASE_URL, api, createCase, openGraph, register, useSession, warmUp } from './support/arca.js';

const CAUSES = 200;
const RENAMED = /^Renamed at (\d+)$/;

// Each step is [viewers, editors, seconds]
const PROFILES = {
    smoke: { steps: [[3, 1, 10]] },
    workshop: {
        steps: [[50, 8, 60]],
        thresholds: {
            'http_req_duration{name:page}': ['p(95)<500'],
            'http_req_duration{name:move}': ['p(95)<300'],
            'http_req_duration{name:rename}': ['p(95)<300'],
            live_update_delay: ['p(95)<500'],
        },
    },
    stress: { steps: [[50, 8, 40], [100, 12, 40], [200, 20, 40], [400, 40, 40]] },
};
const PROFILE = PROFILES[__ENV.PROFILE || 'workshop'];
const STEPS = PROFILE.steps;
const LENGTH = STEPS.reduce((sum, step) => sum + step[2], 0);

/** From the moment when an editor sends a change until a viewer has received it. */
const liveUpdateDelay = new Trend('live_update_delay', true);
/** Viewers who were so far behind that the server no longer had all events for them, and who had to reload. */
const historyLost = new Counter('history_lost');

/** The virtual users of one kind. Those of a later step join when it begins. */
function scenario(run, index) {
    return {
        executor: 'ramping-vus',
        exec: run,
        startVUs: 0,
        stages: STEPS.flatMap(step => [
            { duration: '3s', target: step[index] },
            { duration: `${step[2] - 3}s`, target: step[index] },
        ]),
        gracefulStop: '30s',
    };
}

export const options = {
    setupTimeout: '2m',
    scenarios: { viewers: scenario('viewer', 0), editors: scenario('editor', 1) },
    summaryTrendStats: ['med', 'p(95)', 'p(99)', 'max', 'count'],
    thresholds: {
        checks: ['rate>0.99'],
        'http_req_failed{scenario:viewers}': ['rate<0.01'],
        'http_req_failed{scenario:editors}': ['rate<0.01'],
        ...PROFILE.thresholds,
        ...(STEPS.length > 1 ? showEachStep() : {}),
    },
};

/** k6 shows the values of a tag only if they have a threshold, so these always pass. */
function showEachStep() {
    const shown = {};
    for (const [viewers] of STEPS) {
        for (const name of ['page', 'move', 'rename']) {
            shown[`http_req_duration{name:${name},viewers:${viewers}}`] = ['max>=0'];
        }
        shown[`live_update_delay{viewers:${viewers}}`] = ['max>=0'];
    }
    return shown;
}

const now = () => (Date.now() - exec.scenario.startTime) / 1000;

/** The number of viewers in the step that is now going on. */
function step() {
    let end = 0;
    for (const [viewers, , seconds] of STEPS) {
        end += seconds;
        if (now() < end) return String(viewers);
    }
    return String(STEPS[STEPS.length - 1][0]);
}

export function setup() {
    const session = register();
    const rcaCase = createCase(session, CAUSES);
    warmUp(rcaCase.path);
    return { session, rcaCase };
}

/** Opens the page and waits for live updates like eventstream.js, and opens the page again after a while. */
export function viewer({ session, rcaCase }) {
    useSession(session);
    const page = openGraph(rcaCase.path, { name: 'page', viewers: step() });
    if (!check(page, { 'page has the graph': ({ causeIds }) => causeIds && causeIds.length === CAUSES })) {
        sleep(1);
        return;
    }
    let { lastReceived } = page;
    const leave = now() + 20 + Math.random() * 20;
    while (now() < Math.min(leave, LENGTH)) {
        const response = http.get(`${BASE_URL}/api${rcaCase.path}/events?after=${lastReceived}`, {
            tags: { name: 'poll', viewers: step() },
            responseCallback: http.expectedStatuses(200, 410),
        });
        const received = Date.now();
        if (response.status === 410) {
            historyLost.add(1);
            return;
        }
        if (!check(response, { 'live updates answer': ({ status }) => status === 200 })) {
            sleep(1);
            continue;
        }
        for (const event of response.json()) {
            lastReceived = event.id;
            const renamed = event.data.type === 'causeRenameEvent' && event.data.newName.match(RENAMED);
            if (renamed) liveUpdateDelay.add(received - Number(renamed[1]), { viewers: step() });
        }
        sleep(0.004);
    }
}

/** Moves or renames a cause every few seconds. Neither makes the graph larger. */
export function editor({ session, rcaCase }) {
    useSession(session);
    // Go on a little longer than the viewers, whose last requests end only at the next change
    while (now() < LENGTH + 2) {
        sleep(1 + Math.random() * 3);
        const causeId = rcaCase.causeIds[1 + Math.floor(Math.random() * (CAUSES - 1))];
        const position = () => Math.floor(Math.random() * 2000) - 1000;
        const response = Math.random() < 0.5
            ? api(session, 'PUT', `/causes/${causeId}/position`, { x: position(), y: position() }, { name: 'move', viewers: step() })
            : api(session, 'PATCH', `/causes/${causeId}`, { name: `Renamed at ${Date.now()}` },
                { name: 'rename', viewers: step() });
        check(response, { 'change is saved': ({ status }) => status >= 200 && status < 300 });
    }
}
