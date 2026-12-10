import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('the owner adds a classification and a guest classifies a cause with it', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    const mine = await Graph.open(owner, casePath);
    const theirs = await Graph.open(guest, casePath);
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareClassification('Methods', 1);

    await owner.page.click('#tagIcon');
    await owner.page.click('#addTag');
    await owner.page.selectOption('#classificationType', '2');
    await owner.page.fill('#classificationName', 'Deployment');
    await owner.page.click('#addClassification-submit');

    await theirs.choose('Manual tests', 'tagCause');
    await guest.page.locator('#tagAreaLeft > div', { hasText: 'Deployment' }).click();
    await guest.page.locator('#tagAreaRight > div', { hasText: 'Methods' }).click();
    await expect(guest.page.locator('#tagAreaMiddle .tag')).toContainText('Methods');
    await guest.page.click('#tagCauseButton');
    await expect(mine.node('Manual tests')).toHaveClass(/classified/);
});

test('the table and the diagram summarize the classified causes', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Late release'));
    await graph.prepareCause('Late release', 'Slow testing');
    await graph.prepareCause('Late release', 'Manual deployment');
    const methods = await graph.prepareClassification('Methods', 1);
    await graph.prepareClassified('Slow testing', await graph.prepareClassification('Testing', 2), methods);
    await graph.prepareClassified('Manual deployment', await graph.prepareClassification('Deployment', 2), methods);

    await page.click('#tableButton a');
    const row = name => page.locator('#classificationTable tr', { hasText: name }).locator('td').first();
    await expect(row('Testing')).toHaveText('50 %');
    await expect(row('Deployment')).toHaveText('50 %');
    await expect(row('Total').last()).toHaveText('100 %');

    await page.click('#dimensionButton a');
    await expect(page.locator('#graph-label div.node')).toHaveText(['Late release', 'Testing', 'Deployment']);
});
