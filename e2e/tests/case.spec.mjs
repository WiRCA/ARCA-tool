import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('creating a case opens its graph with the imported classifications', async ({ owner }) => {
    const { page } = owner;
    await page.click('#createRCACase-link');
    await page.fill('#caseName', 'Late release');
    await page.fill('#problemName', 'Release was late');
    await page.selectOption('#importId', { label: 'Tutorial RCA case' });
    await page.click('#create');

    await new Graph(owner).choose('Release was late', 'tagCause');
    await expect(page.locator('#tagAreaLeft').getByRole('button', { name: 'Software Testing' })).toBeVisible();
});

test('the owner edits the details and makes the case public', async ({ owner, visitor }) => {
    const { page } = owner;
    const casePath = await owner.createCase('Late release');
    await page.goto('/cases');
    await page.locator('tr', { hasText: 'Late release' }).getByRole('link', { name: 'Edit' }).click();
    await expect(page.locator('#caseName')).toHaveValue('Late release');
    await page.fill('#caseName', 'Very late release');
    await page.fill('#companyName', 'Example Ltd');
    await page.check('#isCasePublicYes');
    await page.click('#save');
    await expect(page).toHaveURL(casePath);

    await page.goto('/cases');
    await page.locator('tr', { hasText: 'Very late release' }).getByRole('link', { name: 'Edit' }).click();
    await expect(page.locator('#companyName')).toHaveValue('Example Ltd');
    await expect(page.locator('#isCasePublicYes')).toBeChecked();
    await Graph.open(visitor, casePath);
});

test('a guest can edit the details but not the visibility', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    await guest.page.goto('/cases');
    const row = guest.page.locator('tr', { hasText: 'Late release' });
    await expect(row.locator('[id^=rcacase-share-]')).toHaveCount(0);

    await row.getByRole('link', { name: 'Edit' }).click();
    await expect(guest.page.locator('#isCasePublicYes')).toHaveCount(0);
    await guest.page.fill('#description', 'Described by a guest');
    await guest.page.click('#save');

    await expect(guest.page).toHaveURL(casePath);
});

test('the cases are listed in pages, the latest first, and can be sorted by name', async ({ owner }) => {
    const { page } = owner;
    for (let i = 1; i <= 11; i++) await owner.createCase(`Release ${i}`);
    await page.goto('/cases');
    const names = page.locator('#casesTable .caseTitle');
    await expect(names).toHaveCount(10);
    await expect(names.first()).toHaveText('Release 11');

    await page.getByRole('button', { name: 'Next' }).click();
    await expect(names.last()).not.toHaveText('Release 11');
    await page.locator('#casesTable th button').first().click();
    await expect(page.locator('.pagedisplay')).toHaveText(/^1 - 10 /);
    await page.getByRole('button', { name: 'Next' }).click();
    await expect(names.last()).toHaveText('Tutorial RCA case');
});
