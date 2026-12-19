import { test, expect } from '../support/test.mjs';
import { Graph } from '../support/graph.mjs';

test('the owner adds a classification and a guest classifies a cause with it', async ({ owner, guest }) => {
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    const mine = await Graph.open(owner, casePath);
    const theirs = await Graph.open(guest, casePath);
    await mine.prepareCause('Late release', 'Manual tests');
    await mine.prepareClassification('Methods', 'CAUSE_CLASS');

    await owner.page.click('#tagIcon');
    await owner.page.click('#addTag');
    await owner.page.selectOption('#classificationType', 'PROCESS_AREA');
    await owner.page.fill('#classificationName', 'Deployment');
    await owner.page.click('#addClassification-submit');

    await theirs.choose('Manual tests', 'tagCause');
    await guest.page.locator('#tagAreaLeft > :not(h4)', { hasText: 'Deployment' }).click();
    await guest.page.locator('#tagAreaRight > :not(h4)', { hasText: 'Methods' }).click();
    await expect(guest.page.locator('#tagAreaMiddle .tag')).toContainText('Methods');
    await guest.page.click('#tagCauseButton');
    await expect(mine.node('Manual tests')).toHaveClass(/classified/);
});

test('the table and the diagram summarize the classified causes', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Late release'));
    await graph.prepareCause('Late release', 'Slow testing');
    await graph.prepareCause('Late release', 'Manual deployment');
    const methods = await graph.prepareClassification('Methods', 'CAUSE_CLASS');
    await graph.prepareClassified('Slow testing', await graph.prepareClassification('Testing', 'PROCESS_AREA'), methods);
    await graph.prepareClassified('Manual deployment', await graph.prepareClassification('Deployment', 'PROCESS_AREA'), methods);

    await page.click('#tableButton a');
    const row = name => page.locator('#classificationTable tr', { hasText: name }).locator('td').first();
    await expect(row('Testing')).toHaveText('50 %');
    await expect(row('Deployment')).toHaveText('50 %');
    await expect(row('Total').last()).toHaveText('100 %');
    const chart = page.locator('figure', { hasText: 'Percentages of causes by process area' });
    await expect(chart.locator('li')).toHaveText(['Testing50 %', 'Deployment50 %']);

    await page.getByLabel('Percent of all causes').uncheck();
    await expect(row('Testing')).toHaveText('-');
    await expect(chart).toHaveCount(0);

    await page.click('#dimensionButton a');
    await expect(page.locator('.react-flow__node')).toHaveText(['Late release', 'Testing', 'Deployment']);
});

test('the owner edits and removes classifications', async ({ owner, guest }) => {
    const { page } = owner;
    const casePath = await owner.createCase('Late release');
    await owner.shareCase(casePath, guest);
    const mine = await Graph.open(owner, casePath);
    const theirs = await Graph.open(guest, casePath);
    await expect(guest.page.locator('#tagArea')).toBeHidden();
    await mine.prepareClassification('Testing', 'PROCESS_AREA');
    await mine.prepareClassification('Deployment', 'PROCESS_AREA');
    // The guest has the dialog open meanwhile
    await theirs.choose('Late release', 'tagCause');
    const processAreas = guest.page.locator('#tagAreaLeft > :not(h4)');
    await expect(processAreas).toHaveText(['Testing', 'Deployment']);

    await page.click('#tagIcon');
    await page.click('#editTag');
    await page.selectOption('#edit-classificationId', { label: 'Testing' });
    await expect(page.locator('#edit-classificationTitle')).toHaveValue('Testing');
    await page.fill('#edit-classificationTitle', 'System testing');
    await page.click('#editClassification-edit');
    await expect(processAreas).toHaveText(['System testing', 'Deployment']);

    await page.click('#removeTag');
    await page.selectOption('#remove-classificationId', { label: 'Deployment' });
    await page.click('#removeClassification-submit');
    await expect(processAreas).toHaveText(['System testing']);
});

test('a classification in use cannot be removed', async ({ owner }) => {
    const { page } = owner;
    const graph = await Graph.open(owner, await owner.createCase('Late release'));
    await graph.prepareCause('Late release', 'Slow testing');
    const testing = await graph.prepareClassification('Testing', 'PROCESS_AREA');
    await graph.prepareClassified('Slow testing', testing, await graph.prepareClassification('Methods', 'CAUSE_CLASS'));

    await page.click('#tagIcon');
    await page.click('#removeTag');
    await page.selectOption('#remove-classificationId', { label: 'Testing' });
    owner.expectedStatuses.push(409);
    await page.click('#removeClassification-submit');

    await expect(page.locator('#removeClassification-modal .error-field')).toContainText('in use');
});

test('a connection in the diagram opens into cause classes and lists its causes', async ({ owner }) => {
    const { page } = owner;
    const casePath = await owner.createCase('Late release');
    const graph = await Graph.open(owner, casePath);
    await graph.prepareCause('Late release', 'Slow testing');
    await graph.prepareCause('Slow testing', 'Manual deployment');
    const testing = await graph.prepareClassification('Testing', 'PROCESS_AREA');
    const deployment = await graph.prepareClassification('Deployment', 'PROCESS_AREA');
    const methods = await graph.prepareClassification('Methods', 'CAUSE_CLASS');
    const tools = await graph.prepareClassification('Tools', 'CAUSE_CLASS');
    await graph.prepareClassified('Slow testing', testing, methods);
    await graph.prepareClassified('Manual deployment', deployment, tools);
    // With only two process areas the root would be drawn on top of their connection.
    await graph.prepareCause('Late release', 'Late planning');
    await graph.prepareClassified('Late planning', await graph.prepareClassification('Planning', 'PROCESS_AREA'), methods);
    await page.goto(`${casePath}/dimensions`);
    const causeClasses = page.locator('.react-flow__node.whatNodeBox');

    await graph.clickConnection(testing, deployment);
    await graph.menuItem('showRelatedCauseNames').click();
    await expect(page.locator('#causeNameList li')).toHaveCount(2);
    await expect(page.locator('#causeNameList')).toContainText('Manual deployment');
    await page.getByRole('button', { name: 'Ok' }).click();
    await expect(page.locator('#showCauses-modal')).toBeHidden();

    await graph.clickConnection(testing, deployment);
    await graph.menuItem('openEdge').click();
    await expect(causeClasses).toHaveText(['Me', 'To']);
    await page.reload();
    await expect(causeClasses).toHaveText(['Me', 'To']);

    await graph.clickConnection(`${testing}:${methods}`, `${deployment}:${tools}`);
    await graph.menuItem('closeEdge').click();
    await expect(causeClasses).toHaveCount(0);
});

test('the configuration of the diagram changes and hides its relations', async ({ owner }) => {
    const { page } = owner;
    const casePath = await owner.createCase('Late release');
    const graph = await Graph.open(owner, casePath);
    await graph.prepareCause('Late release', 'Slow testing');
    await graph.prepareCause('Slow testing', 'Manual deployment');
    const testing = await graph.prepareClassification('Testing', 'PROCESS_AREA');
    const deployment = await graph.prepareClassification('Deployment', 'PROCESS_AREA');
    const methods = await graph.prepareClassification('Methods', 'CAUSE_CLASS');
    await graph.prepareClassified('Slow testing', testing, methods);
    await graph.prepareClassified('Manual deployment', deployment, methods);
    await graph.send('PUT', `/causes/${await graph.causeId('Slow testing')}/like`);
    await page.goto(`${casePath}/dimensions`);
    const relation = graph.connection(testing, deployment);
    await expect(relation).toHaveAttribute('stroke', '#6666FF');

    await page.click('#configurationButton button');
    await page.locator('input[name=groupProposed]').last().check();
    await expect(relation).toHaveAttribute('stroke', '#0000aa');

    await page.locator('#slider-weighting').fill('100');
    await expect(relation).toHaveCount(0);
    await page.locator('#slider-simplicity').fill('100');
    await expect(graph.node('Testing')).toHaveCount(0);
    await expect(graph.node('Late release')).toBeVisible();
});

test('a relation of the diagram can be opened with the keyboard', async ({ owner }) => {
    const { page } = owner;
    const casePath = await owner.createCase('Late release');
    const graph = await Graph.open(owner, casePath);
    await graph.prepareCause('Late release', 'Slow testing');
    await graph.prepareClassified('Slow testing', await graph.prepareClassification('Testing', 'PROCESS_AREA'), await graph.prepareClassification('Methods', 'CAUSE_CLASS'));
    await page.goto(`${casePath}/dimensions`);

    const dot = page.getByRole('button', { name: 'Testing – Late release' });
    await dot.focus();
    await page.keyboard.press('Enter');
    await expect(graph.menuItem('showRelatedCauseNames')).toBeFocused();
    await page.keyboard.press('Enter');
    await expect(page.locator('#causeNameList li')).toHaveText(['Slow testing']);
    await page.keyboard.press('Escape');
    await expect(dot).toBeFocused();
});
