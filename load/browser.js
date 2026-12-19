// Chrome draws cases of different sizes. See README.md.
import { browser } from 'k6/browser';
import { Trend } from 'k6/metrics';
import { BASE_URL, createCase, register } from './support/arca.js';

const SIZES = [50, 200, 1000];
const REDRAWS = 10;

/** From opening the page until the graph has stopped moving. The opening animation alone takes 1.5 seconds. */
const graphReady = new Trend('graph_ready', true);
/** One redraw of the whole graph, which each change by anyone causes on every open page. */
const graphRedraw = new Trend('graph_redraw', true);

export const options = {
    setupTimeout: '3m',
    scenarios: {
        browser: {
            executor: 'shared-iterations',
            vus: 1,
            iterations: 5,
            maxDuration: '5m',
            options: { browser: { type: 'chromium' } },
        },
    },
    summaryTrendStats: ['med', 'max', 'count'],
    // These always pass: k6 shows the values of a tag only if they have a threshold
    thresholds: Object.fromEntries(SIZES.flatMap(size => [
        [`graph_ready{causes:${size}}`, ['max>=0']],
        [`graph_redraw{causes:${size}}`, ['max>=0']],
    ])),
};

export function setup() {
    const session = register();
    return { session, cases: SIZES.map(size => ({ size, path: createCase(session, size).path })) };
}

export default async function ({ session, cases }) {
    const context = await browser.newContext({ viewport: { width: 1280, height: 860 } });
    try {
        await context.addCookies([{ name: 'JSESSIONID', value: session.cookie, url: BASE_URL }]);
        for (const { size, path } of cases) {
            const tags = { causes: String(size) };
            const page = await context.newPage();
            await page.goto(BASE_URL + path);
            await page.waitForFunction(() => window.fd && !window.fd.fx.animation.timer, { polling: 'raf', timeout: 60000 });
            const measured = await page.evaluate(redraws => {
                const ready = performance.now();
                const times = [];
                for (let i = 0; i < redraws; i++) {
                    const start = performance.now();
                    window.fd.plot();
                    // Reading a size makes the browser also lay out the labels that were moved
                    document.body.offsetHeight;
                    times.push(performance.now() - start);
                }
                return { nodes: document.querySelectorAll('#infovis-label div.node').length, ready, times };
            }, REDRAWS);
            if (measured.nodes !== size) throw new Error(`Drew ${measured.nodes} causes instead of ${size}`);
            graphReady.add(measured.ready, tags);
            measured.times.forEach(time => graphRedraw.add(time, tags));
            await page.close();
        }
    } finally {
        await context.close();
    }
}
