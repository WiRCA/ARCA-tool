import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('creating a case opens its graph with the imported classifications', async ({ owner }) => {
    const { page } = owner;
    await page.click('#createRCACase-link');
    await page.fill('#caseName', 'Late release');
    await page.fill('#problemName', 'Release was late');
    await page.selectOption('#importId', { label: 'Tutorial RCA case' });
    await page.click('#create');

    await expect(new Graph(owner).node('Release was late')).toBeVisible();
    await expect(page.locator('#tagAreaLeft > div', { hasText: 'Software Testing' })).toBeAttached();
});
