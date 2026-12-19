// Chrome opens and changes cases of different sizes. See README.md.
import { browser } from 'k6/browser';
import { Trend } from 'k6/metrics';
import { BASE_URL, createCase, register } from './support/arca.js';

const SIZES = [50, 200, 1000];
const CHANGES = 2;

/** From opening the page until the causes are shown and have stopped moving. */
const graphReady = new Trend('graph_ready', true);
/** From sending a new cause until it is on the screen, which takes a live update and a redraw. */
const changeVisible = new Trend('change_visible', true);
/** The longest time without a new frame after that: the page does not react meanwhile. */
const longestFreeze = new Trend('longest_freeze', true);
/** The time between two frames while a cause is dragged. At 17 ms the movement is smooth. */
const dragFrame = new Trend('drag_frame', true);

export const options = {
    setupTimeout: '3m',
    scenarios: {
        browser: {
            executor: 'shared-iterations',
            vus: 1,
            iterations: 3,
            maxDuration: '5m',
            options: { browser: { type: 'chromium' } },
        },
    },
    summaryTrendStats: ['med', 'p(95)', 'max', 'count'],
    // These always pass: k6 shows the values of a tag only if they have a threshold
    thresholds: Object.fromEntries(SIZES.flatMap(size =>
        ['graph_ready', 'change_visible', 'longest_freeze', 'drag_frame'].map(name => [`${name}{causes:${size}}`, ['max>=0']]))),
};

export function setup() {
    const session = register();
    return { session, cases: SIZES.map(size => ({ size, ...createCase(session, size) })) };
}

/** Runs in the page before its own scripts. Looks only at what is on the screen, so it suits any version of the page. */
function observe() {
    const nodes = () => document.querySelectorAll('#infovis-label div.node, .react-flow__node');
    const frame = () => new Promise(requestAnimationFrame);
    const place = element => {
        const { x, y } = element.getBoundingClientRect();
        return `${Math.round(x)} ${Math.round(y)}`;
    };
    window.observed = {
        nodes,
        /**
         * Resolves with the time of the last movement, when nothing has moved for 30 frames. Frames and not time,
         * because a frozen page does not move either.
         */
        async ready() {
            let last, changed, quietFrames = 0;
            while (quietFrames < 30) {
                // The first causes are around the root and so on the screen. A page may leave out those that are not.
                const now = [...nodes()].slice(0, 15).map(place).join() + nodes().length;
                if (nodes().length < 15 || now !== last) {
                    changed = performance.now();
                    quietFrames = 0;
                } else {
                    quietFrames++;
                }
                last = now;
                await frame();
            }
            return changed;
        },
        /** The times between the frames until `done` says to stop. */
        async frames(done) {
            const gaps = [];
            let previous = await frame();
            while (!done()) {
                const now = await frame();
                gaps.push(now - previous);
                previous = now;
            }
            return gaps;
        },
        async request(method, url, body) {
            const content = name => document.querySelector(`meta[name="${name}"]`).content;
            const response = await fetch(url, {
                method,
                headers: { 'Content-Type': 'application/json', [content('csrf-header')]: content('csrf-token') },
                body: body && JSON.stringify(body),
            });
            if (!response.ok) throw new Error(`${method} ${url}: ${response.status}`);
            return response.status === 204 ? null : response.json();
        },
        /** Adds a cause, waits for it to appear, and removes it again. */
        async change(parentId, name) {
            const start = performance.now();
            let visible = null;
            const created = this.request('POST', `/api/causes/${parentId}/children`, { name });
            const gaps = await this.frames(() => {
                if (visible === null && [...nodes()].some(node => node.textContent.includes(name))) visible = performance.now() - start;
                // Long enough for the animation that follows
                return performance.now() - start > (visible === null ? 20000 : visible + 1800);
            });
            if (visible === null) throw new Error('The new cause did not appear');
            await this.request('DELETE', `/api/causes/${(await created).id}`);
            return { visible, freeze: Math.max(...gaps) };
        },
    };
}

export default async function ({ session, cases }) {
    const context = await browser.newContext({ viewport: { width: 1280, height: 860 } });
    try {
        await context.addCookies([{ name: 'JSESSIONID', value: session.cookie, url: BASE_URL }]);
        await context.addInitScript(`(${observe.toString()})()`);
        for (const { size, path, causeIds } of cases) {
            const tags = { causes: String(size) };
            const page = await context.newPage();
            await page.goto(`${BASE_URL}${path}${__ENV.VIEW ? `?view=${__ENV.VIEW}` : ''}`);
            graphReady.add(await page.evaluate(() => window.observed.ready()), tags);

            for (let i = 0; i < CHANGES; i++) {
                const { visible, freeze } = await page.evaluate(
                    ([parentId, name]) => window.observed.change(parentId, name),
                    [causeIds[1], `New ${Date.now()}`],
                );
                changeVisible.add(visible, tags);
                longestFreeze.add(freeze, tags);
            }

            (await drag(page)).forEach(gap => dragFrame.add(gap, tags));
            await page.close();
        }
    } finally {
        await context.close();
    }
}

/** Drags the last cause, which has no subcauses. Returns the times between the frames. */
async function drag(page) {
    const start = await page.evaluate(() => {
        // The one that is nearest to the middle of the screen, and not under another one
        const hit = [...window.observed.nodes()].reverse().map(node => {
            const { x, y, width, height } = node.getBoundingClientRect();
            return { node, x: x + width / 2, y: y + height / 2 };
        }).filter(({ node, x, y }) => {
            const top = document.elementFromPoint(x, y);
            return x > 100 && x < 1180 && y > 100 && y < 760 && (node === top || node.contains(top)) && node.textContent.includes('Cause');
        })[0];
        return hit && { x: hit.x, y: hit.y };
    });
    if (!start) throw new Error('No cause to drag is visible');
    await page.mouse.move(start.x, start.y);
    await page.mouse.down();
    await page.evaluate(() => {
        window.dragged = false;
        window.dragFrames = window.observed.frames(() => window.dragged);
    });
    for (let i = 1; i <= 20; i++) await page.mouse.move(start.x + i * 4, start.y + i * 2);
    await page.mouse.up();
    return page.evaluate(() => {
        window.dragged = true;
        return window.dragFrames;
    });
}
