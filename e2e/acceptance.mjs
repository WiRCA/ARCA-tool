// Browser acceptance test: two people work on the same case. See ACCEPTANCE_TESTING.md.
// Any JavaScript error or failed request on any page fails the run.
import assert from 'node:assert/strict';
import { mkdirSync } from 'node:fs';
import { chromium } from 'playwright';

const base = process.env.ARCA_URL ?? 'http://localhost:8080';
const screenshots = new URL('./screenshots/', import.meta.url).pathname;
mkdirSync(screenshots, { recursive: true });

const browser = await chromium.launch({ channel: process.env.ARCA_BROWSER_CHANNEL ?? 'chrome' });
const problems = [];
const run = Date.now();

async function newPerson(name) {
    const context = await browser.newContext({ viewport: { width: 1280, height: 860 } });
    const page = await context.newPage();
    page.on('pageerror', error => problems.push(`${name} ${page.url()}: ${error.message}`));
    page.on('response', response => {
        if (response.status() >= 400 && !page.expectErrors) {
            problems.push(`${name} ${response.status()} ${response.request().method()} ${response.url()}`);
        }
    });
    return Object.assign(page, { email: `${name.toLowerCase()}-${run}@example.test`, personName: name });
}

async function step(name, action) {
    await action();
    assert.deepEqual(problems, [], name);
    console.log(`ok - ${name}`);
}

async function register(page) {
    await page.goto(`${base}/register`);
    await page.fill('#nameFieldRegister', page.personName);
    await page.fill('#emailFieldRegister', page.email);
    await page.fill('#passwordFieldRegister', 'secret');
    await page.fill('#password2FieldRegister', 'secret');
    await page.click('#registerButton');
    await page.waitForURL('**/user');
}

const node = (page, name) => page.locator('#infovis-label div.node').filter({ hasText: name });

// Nodes are drawn on a canvas below their labels and the menu items are animated, so use real mouse positions.
async function openMenu(page, name) {
    await page.waitForTimeout(1600);
    const box = await node(page, name).boundingBox();
    await page.mouse.click(box.x + box.width / 2, box.y + box.height / 2);
    await page.waitForTimeout(600);
}

async function choose(page, name, action) {
    await openMenu(page, name);
    await page.locator(`#radial_menu .radial_div_item #radmenu-event-${action}, #radial_menu [id="radmenu-event-${action}"]:visible`).last().click();
}

async function addCause(page, parent, name) {
    await choose(page, parent, 'addCause');
    await page.fill('#causeName', name);
    await page.click('#addcause-submit');
    await node(page, name).waitFor();
}

const owner = await newPerson('Owner');
const guest = await newPerson('Guest');
let caseUrl;

await step('people can register and get the tutorial case', async () => {
    await register(owner);
    await register(guest);
    await owner.click('a.caseTitle');
    await node(owner, 'This node has ideas').waitFor();
    await owner.waitForTimeout(1600);
    await owner.screenshot({ path: `${screenshots}tutorial.png` });
});

await step('creating a case opens its graph', async () => {
    await owner.goto(`${base}/rcacases/new`);
    await owner.fill('#caseName', 'Late release');
    await owner.fill('#problemName', 'Release was late');
    await owner.selectOption('#importId', { label: 'Tutorial RCA case' });
    await owner.click('#create');
    await node(owner, 'Release was late').waitFor();
    caseUrl = owner.url();
});

await step('a private case is closed to others until it is shared', async () => {
    guest.expectErrors = true;
    assert.equal((await guest.goto(caseUrl)).status(), 403);
    guest.expectErrors = false;

    await owner.goto(`${base}/user`);
    await owner.locator('tr', { hasText: 'Late release' }).locator('a[id^=rcacase-share-]').click();
    await owner.fill('#rcacase-share-dialog-invitedEmail-input', guest.email);
    await owner.click('#rcacase-share-dialog-share-form input[type=submit]');
    await owner.locator('#rcacase-share-dialog-persons tr', { hasText: guest.email }).waitFor();
    await owner.screenshot({ path: `${screenshots}sharing.png` });

    await guest.goto(caseUrl);
    await owner.goto(caseUrl);
    await node(guest, 'Release was late').waitFor();
});

await step('changes appear to the other person without reloading', async () => {
    await addCause(owner, 'Release was late', 'Testing <b>was</b> slow & late');
    await node(guest, 'Testing <b>was</b> slow & late').waitFor();
    await addCause(guest, 'Testing <b>was</b> slow & late', 'No test automation');
    await node(owner, 'No test automation').waitFor();
});

await step('causes can be renamed and liked', async () => {
    await choose(owner, 'No test automation', 'renameCause');
    assert.equal(await owner.inputValue('#renamedName'), 'No test automation');
    await owner.fill('#renamedName', 'Manual tests');
    await owner.click('#renameCause-submit');
    await node(guest, 'Manual tests').waitFor();

    await choose(guest, 'Manual tests', 'likeCause');
    await node(owner, 'Manual tests').locator('.likeBox', { hasText: '1 point' }).waitFor();
});

await step('corrective actions can be added and liked', async () => {
    await choose(guest, 'Manual tests', 'addCorrection');
    await guest.fill('#ideaName', 'Automate');
    await guest.fill('#ideaDescription', 'Write browser tests & run them');
    await guest.click('#submitCorrectiveActionButton');
    await owner.locator('div.node.corrected', { hasText: 'Manual tests' }).waitFor();

    await choose(owner, 'Manual tests', 'addCorrection');
    await owner.locator('#my_modal_body dd', { hasText: 'Write browser tests & run them' }).waitFor();
    await owner.locator('#my_modal_body a.like.success').click();
    await owner.locator('#my_modal_body td[id$=-likes]', { hasText: '1' }).waitFor();
    await owner.locator('#addcorrection-modal a.close').click();
});

await step('the owner can manage classifications and both can classify causes', async () => {
    await owner.click('#tagIcon');
    await owner.waitForTimeout(500);
    await owner.click('#addTag');
    await owner.selectOption('#classificationType', '2');
    await owner.fill('#classificationName', 'Deployment');
    await owner.click('#addClassification-submit');
    await guest.locator('#tagAreaLeft > div', { hasText: 'Deployment' }).waitFor({ state: 'attached' });

    const classify = async (page, cause, area, causeClass) => {
        await choose(page, cause, 'tagCause');
        await page.locator('#tagAreaLeft > div', { hasText: area }).click();
        await page.locator('#tagAreaRight > div', { hasText: causeClass }).click();
        await page.locator('#tagAreaMiddle .tag', { hasText: causeClass }).waitFor();
        await page.click('#tagCauseButton');
        await page.locator('#tagcause-modal').waitFor({ state: 'hidden' });
    };
    await classify(owner, 'Testing', 'Software Testing', 'Work Practices');
    await guest.locator('div.node.classified', { hasText: 'Testing' }).waitFor();
    await classify(guest, 'Manual tests', 'Deployment', 'Methods');
    await owner.locator('div.node.classified', { hasText: 'Manual tests' }).waitFor();
});

await step('relations can be added and moved nodes keep their place', async () => {
    await addCause(owner, 'Release was late', 'Scope grew');
    await choose(owner, 'Manual tests', 'addRelation');
    await owner.waitForTimeout(300);
    const target = await node(owner, 'Scope grew').boundingBox();
    const added = owner.waitForResponse('**/CauseController/addRelation');
    await owner.mouse.click(target.x + target.width / 2, target.y + target.height / 2);
    assert.equal((await added).status(), 200);

    await owner.waitForTimeout(500);
    const from = await node(owner, 'Scope grew').boundingBox();
    const moved = owner.waitForResponse('**/CauseController/nodeMoved');
    await owner.mouse.move(from.x + from.width / 2, from.y + from.height / 2);
    await owner.mouse.down();
    await owner.mouse.move(from.x + 200, from.y - 150, { steps: 8 });
    await owner.mouse.up();
    assert.equal((await moved).status(), 200);
    const before = await node(owner, 'Scope grew').boundingBox();
    await owner.reload();
    await owner.waitForTimeout(2000);
    const after = await node(owner, 'Scope grew').boundingBox();
    assert.ok(Math.abs(before.x - after.x) < 5 && Math.abs(before.y - after.y) < 5, 'the node moved back');
    await owner.screenshot({ path: `${screenshots}graph.png` });
});

await step('the classification table and diagram show the classified causes', async () => {
    await owner.click('#tableButton a');
    await owner.locator('#classificationTable th', { hasText: 'Deployment' }).waitFor();
    assert.equal((await owner.locator('#classificationTable td', { hasText: '100 %' }).count()), 1);
    await owner.waitForTimeout(1500);
    await owner.screenshot({ path: `${screenshots}table.png` });

    await owner.click('#dimensionButton a');
    await owner.locator('#graph-label div.node', { hasText: 'Deployment' }).waitFor();
    await owner.locator('#graph-label div.node', { hasText: 'Software Testing' }).waitFor();
    await owner.screenshot({ path: `${screenshots}diagram.png` });
});

await step('monitoring lists, filters and updates causes and corrective actions', async () => {
    await owner.goto(`${base}/monitoring`);
    await owner.locator('label', { hasText: 'Late release' }).locator('input').check();
    const row = owner.locator('#cause-table tr[id^=cause-]', { hasText: 'Manual tests' });
    await row.waitFor();
    await row.locator('.cause-status').click();
    await row.locator('select').selectOption('FIXED');
    const changed = owner.waitForResponse('**/MonitoringController/changeCauseStatus');
    await row.locator('button, input[type=submit]').first().click();
    assert.equal(await (await changed).text(), 'true');
    await row.locator('.cause-status', { hasText: 'Fixed' }).waitFor();

    const reloaded = owner.waitForResponse('**/monitoring/causes-and-corrections**');
    await owner.locator('#showCorrections').check();
    await reloaded;
    await row.locator('.cause-status', { hasText: 'Fixed' }).waitFor();
    await row.locator('.toggleCorrections').click();
    await owner.locator('#cause-table tr[id^=correction-]', { hasText: 'Automate' }).waitFor();
    await owner.locator('#graph-label div.node', { hasText: 'Deployment' }).waitFor();
    await owner.waitForTimeout(1500);
    await owner.screenshot({ path: `${screenshots}monitoring.png`, fullPage: true });

    const download = owner.waitForEvent('download');
    await owner.click('#export-csv-link');
    assert.equal((await download).suggestedFilename(), 'arca-monitoring.csv');
});

await step('deleting a cause and unsharing the case reach the other person', async () => {
    await guest.goto(caseUrl);
    await owner.goto(caseUrl);
    await choose(owner, 'Scope grew', 'removeCause');
    await node(guest, 'Scope grew').waitFor({ state: 'detached' });

    await owner.goto(`${base}/user`);
    await owner.locator('tr', { hasText: 'Late release' }).locator('a[id^=rcacase-share-]').click();
    const person = owner.locator('#rcacase-share-dialog-persons tr', { hasText: guest.email });
    await person.locator('a.remove-user-share').click();
    await person.waitFor({ state: 'detached' });
    guest.expectErrors = true;
    assert.equal((await guest.goto(caseUrl)).status(), 403);
    guest.expectErrors = false;
});

await step('a private link returns to the case after logging in, also in Finnish', async () => {
    await owner.goto(`${base}/about?language=fi`);
    await owner.click('#logout-link');
    await owner.goto(caseUrl);
    await owner.fill('#username', owner.email);
    await owner.fill('#login #password', 'secret');
    await owner.click('#signin');
    await owner.waitForURL(caseUrl);
    await node(owner, 'Release was late').waitFor();
});

await browser.close();
console.log('All acceptance steps passed');
