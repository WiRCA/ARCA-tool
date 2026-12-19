import { test, expect, expectUncovered } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('a visitor can follow a public case but not change it', async ({ owner, visitor }) => {
    const casePath = await owner.createCase('Open case', { isPublic: true });
    const mine = await Graph.open(owner, casePath);
    const theirs = await Graph.open(visitor, casePath);

    await mine.prepareCause('Open case', 'Added later');
    await expect(theirs.node('Added later')).toBeVisible();

    await theirs.click('Added later');
    await expect(visitor.page.locator('#login-help-message')).toBeVisible();
    await expect(theirs.menuItem('addCause')).toHaveCount(0);
    await expect(visitor.page.locator('#tagArea')).toBeHidden();

    let saved = false;
    visitor.page.on('request', request => { if (request.url().endsWith('/position')) saved = true; });
    const { before, after } = await theirs.drag('Added later', 150, 100);
    expect(after).toEqual(before);
    expect(saved).toBe(false);
});

test('in a case open to anonymous editing a visitor adds and moves causes', async ({ owner, visitor }) => {
    const casePath = await owner.createCase('Workshop', { isPublic: true });
    await owner.page.goto('/cases');
    await owner.page.locator('tr', { hasText: 'Workshop' }).getByRole('link', { name: 'Edit' }).click();
    await expect(owner.page.locator('#anonymousEditing')).not.toBeChecked();
    await owner.page.check('#anonymousEditing');
    await owner.page.click('#save');
    const mine = await Graph.open(owner, casePath);
    const theirs = await Graph.open(visitor, casePath);

    await theirs.addCause('Workshop', 'Idea from the audience');
    await expect(mine.node('Idea from the audience')).toBeVisible();
    await theirs.click('Idea from the audience');
    await expect(theirs.menuItem('addCause')).toBeVisible();
    await expect(theirs.menuItem('likeCause')).toHaveCount(0);
    await expect(theirs.menuItem('removeCause')).toHaveCount(0);
    await visitor.page.keyboard.press('Escape');

    const saved = visitor.page.waitForResponse('**/api/causes/*/position');
    const { before, after } = await theirs.drag('Idea from the audience', 150, 100);
    expect((await saved).status()).toBe(204);
    expect(Math.abs(after.x - before.x)).toBeGreaterThan(50);
    await mine.page.waitForFunction(
        ([id, x]) => Math.abs(fd.graph.getNode(id).getPos('end').x - x) < 1,
        [await theirs.causeId('Idea from the audience'),
         await visitor.page.evaluate(() => Object.values(fd.graph.nodes).find(n => n.name === 'Idea from the audience').getPos('end').x)],
    );
});

test('a visitor can open the table and the diagram of a public case', async ({ owner, visitor }) => {
    const casePath = await owner.createCase('Open case', { isPublic: true });
    await visitor.page.goto(casePath);

    await visitor.page.click('#tableButton a');
    await expect(visitor.page.locator('#classificationTable')).toBeVisible();
    await visitor.page.click('#dimensionButton a');
    await expect(visitor.page.locator('#graph-label div.node')).toHaveText('Open case');
});

test('a visitor is asked to log in for everything else', async ({ owner, visitor }) => {
    const casePath = await owner.createCase('Private case');

    for (const path of ['/cases', '/cases/new', casePath, `${casePath}/table`, `${casePath}/dimensions`]) {
        await visitor.page.goto(path);
        await expect(visitor.page, path).toHaveURL('/');
        await expect(visitor.page.locator('#signin')).toBeVisible();
    }
});

test('a visitor sees the error page of an unknown case', async ({ visitor }) => {
    await visitor.expectStatus('/cases/no-such-case', 404);
    await expect(visitor.page).toHaveURL('/cases/no-such-case');
});

test('a wrong password is reported', async ({ visitor }) => {
    await visitor.page.goto('/');
    await visitor.logIn();

    await expectUncovered(visitor.page.locator('.login-message'));
});
