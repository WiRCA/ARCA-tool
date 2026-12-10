import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('a change after the session has ended is reported, and reloading shows the real state', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Open case', { isPublic: true }));
    const message = page.locator('#change-failed-message');
    await expect(message).toBeHidden();

    await page.context().clearCookies();
    owner.expectedStatuses.push(403);
    await graph.choose('Open case', 'addCause');
    await page.fill('#causeName', 'Not saved');
    await page.click('#addcause-submit');
    await expect(message).toBeVisible();

    await page.click('#change-failed-reload');
    await expect(page.locator('#signin')).toBeVisible();
    await expect(graph.node('Open case')).toBeVisible();
    await expect(message).toBeHidden();
    await expect(graph.node('Not saved')).toHaveCount(0);
});

test('a dialog keeps its text when the connection fails, so saving can be tried again', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Late release'));
    const message = page.locator('#change-failed-message');
    await graph.choose('Late release', 'addCorrection');
    await page.fill('#ideaName', 'Automate');
    await page.fill('#ideaDescription', 'A long description');

    await page.route('**/CauseController/addCorrection', route => route.abort());
    await page.click('#submitCorrectiveActionButton');
    await expect(message).toBeVisible();
    await page.click('#change-failed-message-close');
    await expect(message).toBeHidden();
    await expect(page.locator('#ideaDescription')).toHaveValue('A long description');

    await page.unroute('**/CauseController/addCorrection');
    await page.click('#submitCorrectiveActionButton');
    await expect(graph.node('Late release')).toHaveClass(/corrected/);
    await expect(message).toBeHidden();
});
