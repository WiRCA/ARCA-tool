import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';
import { receivedMail } from '../support/mail.mjs';

async function openSharing(owner, caseName) {
    await owner.page.goto('/cases');
    await owner.page.locator('tr', { hasText: caseName }).locator('button[id^=rcacase-share-]').click();
    await expect(owner.page.locator('#rcacase-share-dialog')).toBeVisible();
}

async function invite(owner, email) {
    await owner.page.fill('#rcacase-share-dialog-invitedEmail-input', email);
    await owner.page.click('#rcacase-share-dialog button[type=submit]');
}

test('a private case is open to another user only while it is shared', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await guest.expectStatus(casePath, 403);

    await openSharing(owner, 'Late release');
    await invite(owner, guest.email);
    const participant = owner.page.locator('#rcacase-share-dialog-persons tr', { hasText: guest.email });
    await expect(participant).toBeVisible();
    await Graph.open(guest, casePath);

    await participant.locator('button.remove-user-share').click();
    await expect(participant).toHaveCount(0);
    await guest.expectStatus(casePath, 403);
});

test('an invited person signs up from the mailed link and gets to the case', async ({ owner, newPerson }) => {
    const invited = await newPerson('Invited');
    const casePath = await owner.createCase('Late release');
    await openSharing(owner, 'Late release');
    await invite(owner, invited.email);
    await expect(owner.page.locator('#rcacase-share-dialog-persons')).toContainText(invited.email);

    const mail = await receivedMail(owner.page.request, invited.email);
    expect(mail.Subject).toBe('Owner invited You to Root Cause Analysis session Late release');
    await invited.page.goto(new URL(mail.Text.match(/https?:\S+\/invitations\/\S+/)[0]).pathname);
    await expect(invited.page.locator('#emailFieldRegister')).toHaveValue(invited.email);
    await invited.fillRegistration();

    await expect(invited.page).toHaveURL(casePath);
    await expect(new Graph(invited).node('Late release')).toBeVisible();
});

test('a changed invitation link does not work', async ({ owner, newPerson }) => {
    const stranger = await newPerson('Stranger');
    await owner.createCase('Late release');
    await openSharing(owner, 'Late release');
    await invite(owner, stranger.email);

    const mail = await receivedMail(owner.page.request, stranger.email);
    const path = new URL(mail.Text.match(/https?:\S+\/invitations\/\S+/)[0]).pathname;
    await stranger.page.goto(path.replace(/[^/]+$/, 'wrong'));

    await expect(stranger.page).toHaveURL('/register');
    await expect(stranger.page.locator('#emailFieldRegister')).toHaveValue('');
});

test('an invalid address is not invited', async ({ owner }) => {
    await owner.createCase('Late release');
    await openSharing(owner, 'Late release');
    owner.expectedStatuses.push(400);
    await invite(owner, 'not an address');

    await expect(owner.page.locator('#rcacase-share-dialog-invalidEmail')).toBeVisible();
});

test('a person is invited once, and the owner cannot be removed', async ({ owner, guest }) => {
    const { page } = owner;
    await owner.createCase('Late release');
    await openSharing(owner, 'Late release');
    await expect(page.locator('#rcacase-share-dialog-persons tr', { hasText: owner.email }).locator('.remove-user-share')).toHaveCount(0);

    await invite(owner, guest.email);
    await expect(page.locator('#rcacase-share-dialog-success')).toBeVisible();
    await invite(owner, guest.email.toUpperCase());
    await expect(page.locator('#rcacase-share-dialog-alreadyInvited')).toBeVisible();
    await expect(page.locator('#rcacase-share-dialog-persons tbody tr')).toHaveCount(2);

    await page.keyboard.press('Escape');
    await expect(page.locator('#rcacase-share-dialog')).toHaveCount(0);
});
