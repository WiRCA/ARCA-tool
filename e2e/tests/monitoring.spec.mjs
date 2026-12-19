import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test.beforeEach(async ({ owner }) => {
    const graph = await Graph.open(owner, await owner.createCase('Late release'));
    await graph.prepareCause('Late release', 'Manual tests');
    await graph.send('POST', `/causes/${await graph.causeId('Manual tests')}/corrections`, {
        name: 'Automate', description: 'Write browser tests',
    });
    await owner.page.goto('/monitoring');
    await owner.page.getByLabel('Late release').check();
});

test('the owner changes the status of a cause and filters by it', async ({ owner }) => {
    const { page } = owner;
    const status = page.getByRole('combobox', { name: 'Status: Manual tests' });
    await status.selectOption('FIXED');
    await expect(status).toHaveValue('FIXED');

    await page.getByLabel('Fixed', { exact: true }).check();
    await expect(page.locator('#cause-table tbody tr')).toHaveCount(1);
    await expect(status).toHaveValue('FIXED');
});

test('likes are counted and the table is sorted by them', async ({ owner }) => {
    const { page } = owner;
    const names = page.locator('#cause-table tr[id^=cause-] td:nth-child(1)');
    await expect(names).toHaveText(['Late release', 'Manual tests']);
    await page.getByRole('button', { name: '+1: Manual tests' }).click();
    await expect(page.locator('#cause-table tr', { hasText: 'Manual tests' }).locator('[id$=-likes]')).toHaveText('1');

    await page.getByRole('button', { name: 'Likes' }).click();
    await expect(names).toHaveText(['Late release', 'Manual tests']);
    await page.getByRole('button', { name: 'Likes' }).click();
    await expect(names).toHaveText(['Manual tests', 'Late release']);

    await page.getByRole('button', { name: '-1: Manual tests' }).click();
    await expect(page.locator('#cause-table tr', { hasText: 'Manual tests' }).locator('[id$=-likes]')).toHaveText('0');
});

test('corrective actions are listed without causes', async ({ owner }) => {
    const { page } = owner;
    await page.locator('#showCauses').uncheck();
    await page.getByLabel('Implemented', { exact: true }).check();
    await expect(page.locator('#causesAndCorrectionsSection .alert-message')).toHaveText('Matching items not found');
    await expect(page.locator('#showCorrections')).toBeChecked();

    await page.getByLabel('Idea', { exact: true }).check();
    await expect(page.locator('#cause-table tbody tr')).toContainText('Write browser tests');
});

test('the diagram and the table are shown for the chosen cases', async ({ owner }) => {
    const { page } = owner;
    await expect(page.locator('#dimensionDiagramSection .react-flow__node')).toHaveText('Root causes');
    await expect(page.locator('#classificationTable')).toBeVisible();

    await page.locator('#showDimensionDiagram').uncheck();
    await expect(page.locator('#dimensionDiagramSection')).toHaveCount(0);
    await page.getByLabel('My cases').uncheck();
    await expect(page.locator('#classificationTable')).toHaveCount(0);
    await expect(page.locator('#cause-table')).toHaveCount(0);
});

test('a visitor has no cases to monitor', async ({ visitor }) => {
    await visitor.page.goto('/monitoring');
    await expect(visitor.page.getByLabel('My cases')).toBeDisabled();
    await expect(visitor.page.locator('#rcaCaseSelect')).toHaveCount(0);
});

test('corrective actions open below their cause', async ({ owner }) => {
    const { page } = owner;
    await page.locator('#showCorrections').check();
    const action = page.locator('#cause-table tr[id^=correction-]', { hasText: 'Automate' });
    await expect(action).toBeHidden();

    await page.locator('#cause-table tr[id^=cause-]', { hasText: 'Manual tests' }).locator('.toggleCorrections button').click();

    await expect(action).toBeVisible();
});

test('the results can be downloaded as CSV', async ({ owner }) => {
    const download = owner.page.waitForEvent('download');
    await owner.page.click('#export-csv-link');

    expect((await download).suggestedFilename()).toBe('arca-monitoring.csv');
});

test('results are still divided into pages after the filter changes', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Big case'));
    for (let i = 1; i <= 11; i++) {
        await graph.prepareCause('Big case', `Cause number ${i}.`);
    }
    await page.goto('/monitoring');
    await page.getByLabel('Big case').check();
    const visibleCauses = page.locator('#cause-table tr[id^=cause-]:visible');
    await expect(visibleCauses).toHaveCount(10);

    await page.locator('#showCorrections').check();
    await expect(page.locator('#cause-table .toggleCorrections').first()).toBeVisible();
    await expect(visibleCauses).toHaveCount(10);

    await page.locator('#pagination-causes').getByRole('button', { name: '2', exact: true }).click();
    await expect(visibleCauses).toHaveCount(2);
});
