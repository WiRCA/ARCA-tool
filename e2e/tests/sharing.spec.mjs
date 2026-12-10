import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

async function openSharing(owner, caseName) {
    await owner.page.goto('/user');
    await owner.page.locator('tr', { hasText: caseName }).locator('a[id^=rcacase-share-]').click();
    await expect(owner.page.locator('#rcacase-share-dialog')).toBeVisible();
}

async function invite(owner, email) {
    await owner.page.fill('#rcacase-share-dialog-invitedEmail-input', email);
    await owner.page.click('#rcacase-share-dialog-share-form input[type=submit]');
}

test('a private case is open to another user only while it is shared', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await guest.expectStatus(casePath, 403);

    await openSharing(owner, 'Late release');
    await invite(owner, guest.email);
    const participant = owner.page.locator('#rcacase-share-dialog-persons tr', { hasText: guest.email });
    await expect(participant).toBeVisible();
    await Graph.open(guest, casePath);

    await participant.locator('a.remove-user-share').click();
    await expect(participant).toHaveCount(0);
    await guest.expectStatus(casePath, 403);
});
