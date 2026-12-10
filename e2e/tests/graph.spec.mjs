import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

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
    await actions.locator('a.like.success').click();
    await expect(actions.locator('td[id$=-likes]')).toHaveText('1');
});

test('a moved cause keeps its place', async () => {
    await mine.prepareCause('Late release', 'Scope grew');
    await mine.settled();
    const start = await mine.node('Scope grew').boundingBox();
    const saved = mine.page.waitForResponse('**/CauseController/nodeMoved');
    await mine.page.mouse.move(start.x + start.width / 2, start.y + start.height / 2);
    await mine.page.mouse.down();
    await mine.page.mouse.move(start.x + 200, start.y - 150, { steps: 8 });
    await mine.page.mouse.up();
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

    await theirs.page.waitForFunction(([from, to]) => fd.graph.getAdjacence(from, to), [from, to]);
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
    await mine.send('addRelation', { causeId: ids[0], toId: ids[1] });
    const related = graph => graph.page.evaluate(ids => !!fd.graph.getAdjacence(...ids), ids);
    await expect.poll(() => related(mine)).toBe(true);
    await expect.poll(() => related(theirs)).toBe(true);

    await mine.clickConnection(...ids);
    await mine.menuItem('removeRelation').click();

    await expect.poll(() => related(mine)).toBe(false);
    await expect.poll(() => related(theirs)).toBe(false);
    await mine.page.reload();
    await mine.settled();
    expect(await related(mine)).toBe(false);
    await expect(mine.node('Scope grew')).toBeVisible();
});

test('a change to a cause that has already disappeared does not stop live updates', async () => {
    await mine.prepareCause('Late release', 'Removed');
    await expect(theirs.node('Removed')).toBeVisible();
    const removed = await mine.causeId('Removed');

    // The same state as when a deletion is received before an earlier change
    await theirs.page.evaluate(id => fd.graph.removeNode(id), removed);
    await mine.send('moveNode', { causeId: removed, x: 10, y: 10 });
    await mine.send('renameCause', { causeId: removed, name: 'Renamed' });
    await mine.send('likeCause', { causeId: removed });

    await mine.prepareCause('Late release', 'Still updating');
    await expect(theirs.node('Still updating')).toBeVisible();
});
