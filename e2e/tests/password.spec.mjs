import { test, expect, expectUncovered } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';
import { receivedMail } from '../support/mail.mjs';

/** The same user in another browser, with a private case open. */
async function openElsewhere(owner, newPerson, casePath) {
    const elsewhere = await newPerson('Elsewhere');
    elsewhere.email = owner.email;
    await elsewhere.page.goto('/');
    await elsewhere.logIn();
    await expect(elsewhere.page).toHaveURL(/\/cases$/);
    await Graph.open(elsewhere, casePath);
    return elsewhere;
}

/** Ends the request with which a case page waits for updates, so that the page notices at once. */
async function changeCase(person, casePath) {
    await (await Graph.open(person, casePath)).prepareCause('Late release', 'Added');
}

test('a forgotten password is replaced with the mailed link, which logs out other browsers', async ({ owner, newPerson }) => {
    const casePath = await owner.createCase('Late release');
    const elsewhere = await openElsewhere(owner, newPerson, casePath);
    const { page } = owner;
    await page.goto('/');
    await page.click('#logout-link');
    await page.click('#forgot-password');
    await page.fill('#resetEmail', owner.email);
    await page.click('#sendResetLink');
    await expect(page.locator('#resetSent')).toBeVisible();

    const mail = await receivedMail(page.request, owner.email);
    const link = new URL(mail.Text.match(/https?:\S+\/password\/reset\/\S+/)[0]).pathname;
    await page.goto(link);
    await owner.saveNewPassword('better secret');
    await expectUncovered(page.locator('#passwordReset'));

    await owner.logIn('better secret');
    await expect(page).toHaveURL(/\/cases$/);
    elsewhere.expectedStatuses.push(401);
    await changeCase(owner, casePath);
    await expect(elsewhere.page).toHaveURL('/');

    await page.goto(link);
    await expect(page.locator('#invalidLink')).toBeVisible();
});

test('changing the password logs out other browsers but not this one', async ({ owner, newPerson }) => {
    const casePath = await owner.createCase('Late release');
    const elsewhere = await openElsewhere(owner, newPerson, casePath);
    const { page } = owner;
    await page.goto('/cases');
    await page.click('#changePassword-link');
    await page.fill('#currentPassword', 'wrong');
    await owner.saveNewPassword('better secret');
    await expect(page.locator('.alert-message.error')).toBeVisible();

    await page.fill('#currentPassword', 'secret');
    await owner.saveNewPassword('better secret');
    await expect(page.locator('#passwordChanged')).toBeVisible();

    elsewhere.expectedStatuses.push(401);
    await changeCase(owner, casePath);
    await expect(elsewhere.page).toHaveURL('/');
    await elsewhere.logIn();
    await expect(elsewhere.page.locator('.login-message')).toBeVisible();
    await elsewhere.logIn('better secret');
    await expect(elsewhere.page.locator('#logout-link')).toBeVisible();
});
