import { expect } from '@playwright/test';

const NODES = '.react-flow__node';

/** The cause graph or the classification diagram of a case in one browser. Looks only at what is on the page. */
export class Graph {
    constructor(person) {
        this.page = person.page;
    }

    static async open(person, casePath) {
        await person.page.goto(casePath);
        const graph = new Graph(person);
        await graph.settled();
        return graph;
    }

    node(name) {
        return this.page.locator(NODES).filter({ hasText: name });
    }

    /** Waits until the nodes have stopped moving. */
    async settled() {
        await this.page.evaluate(async nodes => {
            const places = () => [...document.querySelectorAll(nodes)]
                .map(node => JSON.stringify(node.getBoundingClientRect())).join();
            let before = '';
            for (let quietFrames = 0; quietFrames < 10;) {
                await new Promise(requestAnimationFrame);
                const now = places();
                quietFrames = now !== '' && now === before ? quietFrames + 1 : 0;
                before = now;
            }
        }, NODES);
    }

    /** Clicks a node with the mouse, because the graph library handles clicks by position. */
    async click(name) {
        await expect(this.node(name)).toBeVisible();
        await this.settled();
        const box = await this.node(name).boundingBox();
        await this.page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
    }

    /** Clicks the dot in the middle of the connection between two nodes. */
    async clickConnection(firstId, secondId) {
        await this.settled();
        const dot = await this.connection(firstId, secondId).locator('.dot').boundingBox();
        await this.page.mouse.click(dot.x + dot.width / 2, dot.y + dot.height / 2);
    }

    connection(firstId, secondId) {
        return this.page.locator(`[data-connection="${firstId}-${secondId}"], [data-connection="${secondId}-${firstId}"]`);
    }

    /** Drags a node with the mouse and returns where it is afterwards. */
    async drag(name, dx, dy) {
        await this.settled();
        const box = await this.node(name).boundingBox();
        await this.page.mouse.move(box.x + box.width / 2, box.y + box.height / 2);
        await this.page.mouse.down();
        await this.page.mouse.move(box.x + box.width / 2 + dx, box.y + box.height / 2 + dy, { steps: 8 });
        await this.page.mouse.up();
        return { before: box, after: await this.node(name).boundingBox() };
    }

    menuItem(action) {
        return this.page.locator(`#radmenu-event-${action}:visible`);
    }

    async choose(name, action) {
        await this.click(name);
        await this.menuItem(action).click();
    }

    async addCause(parent, name) {
        await this.choose(parent, 'addCause');
        await this.page.fill('#causeName', name);
        await this.page.click('#addcause-submit');
        await expect(this.node(name)).toBeVisible();
    }

    /** Whether there is a connection between two causes. */
    connected(firstId, secondId) {
        return this.connection(firstId, secondId).count().then(count => count > 0);
    }

    /** Sends a change to the JSON API without using the menus, for preparing what a test needs. Returns the answer. */
    async send(method, path, body) {
        return this.page.evaluate(async ([method, path, body]) => {
            const meta = name => document.querySelector(`meta[name=${name}]`).content;
            const response = await fetch(`/api${path}`, {
                method,
                headers: { 'Content-Type': 'application/json', [meta('csrf-header')]: meta('csrf-token') },
                body: body && JSON.stringify(body),
            });
            if (!response.ok) throw new Error(`${method} ${path}: ${response.status}`);
            const text = await response.text();
            return text ? JSON.parse(text) : null;
        }, [method, path, body ?? null]);
    }

    causeId(name) {
        return this.page.evaluate(([nodes, name]) => {
            // The name is followed by the number of likes
            const node = [...document.querySelectorAll(nodes)].find(node => node.firstChild.textContent === name);
            if (!node) throw new Error(`No cause ${name}`);
            return node.dataset.id;
        }, [NODES, name]);
    }

    async prepareCause(parent, name) {
        await this.send('POST', `/causes/${await this.causeId(parent)}/children`, { name });
        await expect(this.node(name)).toBeVisible();
    }

    /** Creates a classification with the dimension PROCESS_AREA or CAUSE_CLASS and returns its id. */
    async prepareClassification(name, dimension) {
        const { id } = await this.send('POST', `${new URL(this.page.url()).pathname}/classifications`,
            { dimension, name, abbreviation: name.slice(0, 2), explanation: '' });
        return String(id);
    }

    async prepareClassified(cause, processArea, causeClass) {
        await this.send('PUT', `/causes/${await this.causeId(cause)}/classifications`, {
            classifications: [{ parentId: Number(processArea), childId: Number(causeClass) }],
        });
        await expect(this.node(cause)).toHaveClass(/classified/);
    }
}
