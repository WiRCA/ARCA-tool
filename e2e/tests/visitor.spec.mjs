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

    for (const path of ['/user', '/rcacases/new', casePath, `${casePath}/table`, `${casePath}/dimensions`]) {
        await visitor.page.goto(path);
        await expect(visitor.page, path).toHaveURL('/');
        await expect(visitor.page.locator('#signin')).toBeVisible();
    }
});

test('a wrong password is reported', async ({ visitor }) => {
    await visitor.page.goto('/');
    await visitor.logIn();

    await expectUncovered(visitor.page.locator('.login-message'));
});
