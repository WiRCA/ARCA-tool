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
    const row = page.locator('#cause-table tr[id^=cause-]', { hasText: 'Manual tests' });
    await row.locator('.cause-status').click();
    await row.locator('select').selectOption('FIXED');
    // The page shows the new status already before it is saved
    const saved = page.waitForResponse('**/status');
    await row.getByRole('button', { name: 'ok' }).click();
    await saved;
    await expect(row.locator('.cause-status')).toHaveText('Fixed');

    await page.getByLabel('Fixed', { exact: true }).check();
    await expect(page.locator('#cause-table tbody tr')).toHaveCount(1);
    await expect(row.locator('.cause-status')).toHaveText('Fixed');
});

test('corrective actions open below their cause', async ({ owner }) => {
    const { page } = owner;
    await page.locator('#showCorrections').check();
    const action = page.locator('#cause-table tr[id^=correction-]', { hasText: 'Automate' });
    await expect(action).toBeHidden();

    await page.locator('#cause-table tr[id^=cause-]', { hasText: 'Manual tests' }).locator('.toggleCorrections').click();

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

    await page.locator('#pagination-causes').getByRole('link', { name: '2', exact: true }).click();
    await expect(visibleCauses).toHaveCount(2);
});
