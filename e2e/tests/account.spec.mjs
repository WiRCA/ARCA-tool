import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('a new user gets a tutorial case', async ({ owner }) => {
    await owner.page.click('a.caseTitle');
    const graph = new Graph(owner);

    await expect(graph.node('Tutorial RCA case')).toBeVisible();
    await expect(graph.node('This node has ideas')).toHaveClass(/corrected/);
});

test('a link to a private case continues to the case after login', async ({ owner }) => {
    const casePath = await owner.createCase('Late release');
    await owner.page.click('#logout-link');

    await owner.page.goto(casePath);
    await expect(owner.page).toHaveURL('/');
    await owner.logIn();

    await expect(owner.page).toHaveURL(casePath);
    await expect(new Graph(owner).node('Late release')).toBeVisible();
});

test('the chosen language stays on', async ({ owner }) => {
    await owner.page.goto('/about?language=fi');
    await owner.page.goto('/cases');

    await expect(owner.page.locator('#logout-link')).not.toHaveText('Log out');
});

test('an open private case asks to log in again when the session has ended', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    const mine = await Graph.open(owner, casePath);
    await Graph.open(guest, casePath);

    await guest.page.context().clearCookies();
    guest.expectedStatuses.push(401);
    // The change ends the request that is already waiting, and the next one has no session.
    await mine.prepareCause('Late release', 'Added meanwhile');

    await expect(guest.page).toHaveURL('/');
    await guest.logIn();
    await expect(guest.page).toHaveURL(casePath);
    await expect(new Graph(guest).node('Added meanwhile')).toBeVisible();
});
