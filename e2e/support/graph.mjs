import { expect } from '@playwright/test';

/** The cause graph of a case in one browser. */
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
        return this.page.locator('#infovis-label div.node').filter({ hasText: name });
    }

    /** Waits until the nodes have stopped moving. */
    async settled() {
        await this.page.waitForFunction(() => window.fd && !fd.fx.animation.timer);
    }

    /** Clicks a node with the mouse, because the graph library handles clicks by position. */
    async click(name) {
        await expect(this.node(name)).toBeVisible();
        await this.settled();
        const box = await this.node(name).boundingBox();
        await this.page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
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

    /** Sends a change without using the menus, for preparing what a test needs. */
    async send(url, parameters) {
        await this.page.evaluate(([url, parameters]) => $.post(arca.urls[url], parameters), [url, parameters]);
    }

    causeId(name) {
        return this.page.evaluate(name => {
            for (const id in fd.graph.nodes) {
                if (fd.graph.nodes[id].name === name) return id;
            }
            throw new Error(`No cause ${name}`);
        }, name);
    }

    async prepareCause(parent, name) {
        await this.send('addCause', { causeId: await this.causeId(parent), name });
        await expect(this.node(name)).toBeVisible();
    }

    /** Creates a process area (dimension 2) or a cause class (1) and returns its id. */
    async prepareClassification(name, dimension) {
        await this.send('addClassification', {
            rcaCaseId: await this.page.evaluate(() => arca.rcaCaseId),
            type: dimension, name, abbreviation: name.slice(0, 2), explanation: '',
        });
        const find = () => this.page.evaluate(
            name => Object.values(arca.classifications).find(c => c.title === name)?.id ?? null, name);
        await expect.poll(find).not.toBeNull();
        return find();
    }

    async prepareClassified(cause, processArea, causeClass) {
        await this.send('tagCause', {
            causeId: await this.causeId(cause), classifications: `${processArea}:${causeClass}`,
        });
        await expect(this.node(cause)).toHaveClass(/classified/);
    }
}
