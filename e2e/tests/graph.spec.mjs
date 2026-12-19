import { test, expect } from '../support/test.mjs';
import { Graph, NEW_VIEW } from '../support/graph.mjs';

// Two people have the same case open. Nobody reloads the page unless the test says so.
let mine, theirs;

test.beforeEach(async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    mine = await Graph.open(owner, casePath);
    theirs = await Graph.open(guest, casePath);
});

test('causes that either person adds appear to both, with their names as plain text', async () => {
    const name = 'Testing <b>was</b> slow & late';
    await mine.addCause('Late release', name);
    await expect(theirs.node(name)).toBeVisible();

    await theirs.addCause(name, 'No test automation');
    await expect(mine.node('No test automation')).toBeVisible();
});

test('a cause can be renamed', async () => {
    await mine.prepareCause('Late release', 'No test automation');

    await mine.choose('No test automation', 'renameCause');
    await expect(mine.page.locator('#renamedName')).toHaveValue('No test automation');
    await mine.page.fill('#renamedName', 'Manual tests');
    await mine.page.click('#renameCause-submit');

    await expect(theirs.node('Manual tests')).toBeVisible();
});

test('a cause can be liked and the like taken back', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    const likes = mine.node('Manual tests').locator('.likeBox');

    await theirs.choose('Manual tests', 'likeCause');
    await expect(likes).toHaveText(/1\s+point/);

    await theirs.choose('Manual tests', 'dislikeCause');
    await expect(likes).toBeHidden();
});

test('corrective actions can be added and liked', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    await theirs.choose('Manual tests', 'addCorrection');
    await theirs.page.fill('#ideaName', 'Automate');
    await theirs.page.fill('#ideaDescription', 'Write browser tests & run them');
    await theirs.page.click('#submitCorrectiveActionButton');
    await expect(mine.node('Manual tests')).toHaveClass(/corrected/);

    await mine.choose('Manual tests', 'addCorrection');
    const actions = mine.page.locator('#my_modal_body');
    await expect(actions.locator('dd')).toHaveText('Write browser tests & run them');
    await actions.locator('.like.success').click();
    await expect(actions.locator('[id$=-likes]')).toHaveText('1');
});

test('a moved cause keeps its place', async () => {
    await mine.prepareCause('Late release', 'Scope grew');
    const saved = mine.page.waitForResponse('**/api/causes/*/position');
    const { before: start } = await mine.drag('Scope grew', 200, -150);
    await saved;
    const moved = await mine.node('Scope grew').boundingBox();
    expect(Math.abs(moved.x - start.x)).toBeGreaterThan(50);

    await mine.page.reload();
    await mine.settled();

    const reloaded = await mine.node('Scope grew').boundingBox();
    expect(Math.abs(reloaded.x - moved.x)).toBeLessThan(5);
    expect(Math.abs(reloaded.y - moved.y)).toBeLessThan(5);
});

test('a relation can be added between causes', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareCause('Late release', 'Scope grew');
    const [from, to] = [await mine.causeId('Manual tests'), await mine.causeId('Scope grew')];

    await mine.choose('Manual tests', 'addRelation');
    await expect(mine.page.locator('#relation-help-message')).toBeVisible();
    await mine.click('Scope grew');

    await expect.poll(() => theirs.connected(from, to)).toBe(true);
    await theirs.page.reload();
    await theirs.settled();
    expect(await theirs.connected(from, to)).toBe(true);
    if (NEW_VIEW) {
        // The arrow points at the consequence. The old page turns it around when it is loaded again.
        const head = await theirs.page.locator(`[data-connection="${[from, to].sort((a, b) => a - b).join('-')}"] polygon`).boundingBox();
        const distance = async name => {
            const box = await theirs.node(name).boundingBox();
            return Math.hypot(box.x + box.width / 2 - head.x, box.y + box.height / 2 - head.y);
        };
        expect(await distance('Scope grew')).toBeLessThan(await distance('Manual tests'));
    }
});

test('a deleted cause disappears from both', async () => {
    await mine.prepareCause('Late release', 'Scope grew');
    await expect(theirs.node('Scope grew')).toBeVisible();

    await mine.choose('Scope grew', 'removeCause');

    await expect(mine.node('Scope grew')).toHaveCount(0);
    await expect(theirs.node('Scope grew')).toHaveCount(0);
});

test('a relation can be deleted from its dot', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareCause('Late release', 'Scope grew');
    const ids = [await mine.causeId('Manual tests'), await mine.causeId('Scope grew')];
    await mine.send('POST', `/causes/${ids[0]}/relations`, { toId: Number(ids[1]) });
    const related = graph => graph.connected(...ids);
    await expect.poll(() => related(mine)).toBe(true);
    await expect.poll(() => related(theirs)).toBe(true);

    await mine.clickConnection(...ids);
    await mine.menuItem('removeRelation').click();

    await expect.poll(() => related(mine)).toBe(false);
    await expect.poll(() => related(theirs)).toBe(false);
    await mine.page.reload();
    await mine.settled();
    expect(await related(mine)).toBe(false);

    // The line to the parent is a relation too
    const toParent = [ids[0], await mine.causeId('Late release')];
    await mine.clickConnection(...toParent);
    await mine.menuItem('removeRelation').click();
    await expect.poll(() => theirs.connected(...toParent)).toBe(false);
    await expect(mine.node('Scope grew')).toBeVisible();
});

test('a change to a cause that has already disappeared does not stop live updates', async () => {
    let removed = null, deletions = 0;
    await theirs.page.route('**/events?*', async route => {
        const response = await route.fetch().catch(() => null);
        if (!response) return;
        const events = await response.json();
        // As if somebody had deleted the cause just before the change
        if (removed && events.length > 0 && deletions++ === 0) {
            events.unshift({ id: events[0].id, data: { type: 'deletecauseevent', causeId: removed, text: 'Removed' } });
        }
        await route.fulfill({ response, json: events });
    });
    await mine.prepareCause('Late release', 'Removed');
    await expect(theirs.node('Removed')).toBeVisible();
    removed = await mine.causeId('Removed');

    await mine.send('PUT', `/causes/${removed}/position`, { x: 10, y: 10 });
    await mine.send('PATCH', `/causes/${removed}`, { name: 'Renamed' });
    await mine.send('PUT', `/causes/${removed}/like`);

    await mine.prepareCause('Late release', 'Still updating');
    await expect(theirs.node('Still updating')).toBeVisible();
    await expect(theirs.node(/Removed|Renamed/)).toHaveCount(0);
    await theirs.page.unrouteAll({ behavior: 'ignoreErrors' });
});

test('a moved cause takes its subcauses with it', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareCause('Manual tests', 'No time');
    await mine.settled();
    const start = await mine.node('No time').boundingBox();
    let saved = 0;
    mine.page.on('response', response => { if (response.url().endsWith('/position')) saved++; });

    const { before, after } = await mine.drag('Manual tests', 150, -200);
    const [dx, dy] = [after.x - before.x, after.y - before.y];
    expect(dx).toBeGreaterThan(100);
    await expect.poll(() => saved).toBe(2);

    for (const graph of [mine, theirs]) {
        await graph.page.reload();
        await graph.settled();
        const end = await graph.node('No time').boundingBox();
        expect(Math.abs(end.x - start.x - dx)).toBeLessThan(5);
        expect(Math.abs(end.y - start.y - dy)).toBeLessThan(5);
    }
});

test('the graph can be zoomed with the buttons and the wheel', async () => {
    const width = async () => (await mine.node('Late release').boundingBox()).width;
    await mine.settled();
    const normal = await width();

    await mine.page.click('#zoomin');
    await expect.poll(width).toBeGreaterThan(normal);
    await mine.page.click('#zoomout');
    await expect.poll(async () => Math.abs(await width() - normal)).toBeLessThan(normal * 0.04);

    await mine.page.mouse.move(640, 300);
    for (let i = 0; i < 3; i++) await mine.page.mouse.wheel(0, 300);
    await expect.poll(width).toBeLessThan(normal * 0.95);
});

test('Escape ends adding a relation', async () => {
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareCause('Late release', 'Scope grew');
    await mine.choose('Manual tests', 'addRelation');
    await expect(mine.page.locator('#relation-help-message')).toBeVisible();

    await mine.page.keyboard.press('Escape');

    await expect(mine.page.locator('#relation-help-message')).toBeHidden();
    await mine.click('Scope grew');
    await expect(mine.menuItem('addCause')).toBeVisible();
    expect(await mine.connected(await mine.causeId('Manual tests'), await mine.causeId('Scope grew'))).toBe(false);
});

test('everything can be done with the keyboard', async () => {
    test.skip(!NEW_VIEW, 'The old page needs a mouse');
    const { keyboard } = mine.page;
    const focusedMenuItem = () => mine.page.evaluate(() => document.activeElement.id.replace('radmenu-event-', ''));
    const chooseByKeyboard = async (name, action) => {
        await mine.node(name).focus();
        await keyboard.press('Enter');
        await expect(mine.menuItem('addCause')).toBeFocused();
        while (await focusedMenuItem() !== action) await keyboard.press('Tab');
        await keyboard.press('Enter');
    };

    await chooseByKeyboard('Late release', 'addCause');
    await keyboard.type('Manual tests');
    await keyboard.press('Enter');
    await expect(theirs.node('Manual tests')).toBeVisible();
    await expect(mine.page.locator('#addcause-modal')).toBeHidden();
    await expect(mine.node('Late release')).toBeFocused();
    await mine.prepareCause('Late release', 'Scope grew');
    const ids = [await mine.causeId('Manual tests'), await mine.causeId('Scope grew')];

    await chooseByKeyboard('Manual tests', 'addRelation');
    await mine.node('Scope grew').focus();
    await keyboard.press('Enter');
    await expect.poll(() => theirs.connected(...ids)).toBe(true);

    await mine.node('Manual tests').focus();
    await keyboard.press('Enter');
    const dot = mine.page.getByRole('button', { name: 'Manual tests → Scope grew' });
    while (!await dot.evaluate(it => it === document.activeElement)) await keyboard.press('Tab');
    await keyboard.press('Enter');
    await expect(mine.menuItem('removeRelation')).toBeFocused();
    await keyboard.press('Enter');
    await expect.poll(() => theirs.connected(...ids)).toBe(false);

    await mine.settled();
    const { x } = await mine.node('Scope grew').boundingBox();
    const saved = mine.page.waitForResponse('**/api/causes/*/position');
    await mine.node('Scope grew').focus();
    await keyboard.press('Shift+ArrowRight');
    expect((await saved).status()).toBe(204);
    expect((await mine.node('Scope grew').boundingBox()).x).toBeCloseTo(x + 40, 0);

    await keyboard.press('Enter');
    await keyboard.press('Escape');
    await expect(mine.menuItem('addCause')).toHaveCount(0);
    await expect(mine.node('Scope grew')).toBeFocused();
});
