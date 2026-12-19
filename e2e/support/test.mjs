import { test as base, expect } from '@playwright/test';
import { randomUUID } from 'node:crypto';

export { expect };

const PASSWORD = 'secret';

/** Checks that nothing, such as the fixed navigation bar, covers the element. A trial click does not click. */
export async function expectUncovered(locator) {
    await expect(locator).toBeVisible();
    await locator.click({ trial: true });
}

/** Somebody with their own browser session. */
class Person {
    constructor(name, page) {
        this.name = name;
        this.page = page;
        this.email = `${name.toLowerCase()}-${randomUUID()}@example.test`;
        this.problems = [];
        this.expectedStatuses = [];
        page.on('pageerror', error => this.problems.push(`${page.url()}: ${error.message}`));
        page.on('response', response => {
            if (response.status() >= 400 && !this.expectedStatuses.includes(response.status())) {
                this.problems.push(`${response.status()} ${response.request().method()} ${response.url()}`);
            }
        });
    }

    async fillRegistration() {
        await this.page.fill('#nameFieldRegister', this.name);
        await this.page.fill('#passwordFieldRegister', PASSWORD);
        await this.page.fill('#password2FieldRegister', PASSWORD);
        await this.page.click('#registerButton');
    }

    async register() {
        await this.page.goto('/register');
        await this.page.fill('#emailFieldRegister', this.email);
        await this.fillRegistration();
        await expect(this.page).toHaveURL(/\/cases$/);
    }

    async logIn(password = PASSWORD) {
        await this.page.fill('#username', this.email);
        await this.page.fill('#login #password', password);
        await this.page.click('#signin');
    }

    async saveNewPassword(password) {
        await this.page.fill('#newPassword', password);
        await this.page.fill('#passwordConfirmation', password);
        await this.page.click('#savePassword');
    }

    /** Opens a page that is expected to be refused. */
    async expectStatus(path, status) {
        this.expectedStatuses.push(status);
        expect((await this.page.goto(path)).status()).toBe(status);
        this.expectedStatuses.pop();
    }

    /** Submits a form without its page, for preparing what a test needs. Returns where it redirects. */
    async submit(path, form) {
        await this.page.goto('/about');
        const token = await this.page.locator('meta[name=csrf-token]').getAttribute('content');
        const response = await this.page.request.post(path, { form: { ...form, _csrf: token }, maxRedirects: 0 });
        expect(response.status(), `POST ${path}`).toBeLessThan(400);
        return response.headers().location && new URL(response.headers().location, this.page.url()).pathname;
    }

    /** Creates a case and returns its path. */
    createCase(name, { isPublic = false } = {}) {
        return this.submit('/cases', { caseName: name, isCasePublic: String(isPublic) });
    }

    /** Sends a request to the JSON API without its page, for preparing what a test needs. */
    async api(method, path, data) {
        await this.page.goto('/about');
        const header = await this.page.locator('meta[name=csrf-header]').getAttribute('content');
        const token = await this.page.locator('meta[name=csrf-token]').getAttribute('content');
        const response = await this.page.request.fetch(path, { method, data, headers: { [header]: token } });
        expect(response.status(), `${method} ${path}`).toBeLessThan(400);
        return response;
    }

    shareCase(casePath, person) {
        return this.api('POST', `/api${casePath}/invitations`, { email: person.email });
    }
}

/**
 * `owner` and `guest` are registered users and `visitor` is not signed in. Any JavaScript error or failed request in
 * their browsers fails the test.
 */
export const test = base.extend({
    newPerson: async ({ browser }, use) => {
        const people = [];
        await use(async name => {
            const person = new Person(name, await (await browser.newContext()).newPage());
            people.push(person);
            return person;
        });
        const problems = people.flatMap(person => person.problems.map(problem => `${person.name}: ${problem}`));
        await Promise.all(people.map(person => person.page.context().close()));
        expect(problems).toEqual([]);
    },
    owner: async ({ newPerson }, use) => {
        const owner = await newPerson('Owner');
        await owner.register();
        await use(owner);
    },
    guest: async ({ newPerson }, use) => {
        const guest = await newPerson('Guest');
        await guest.register();
        await use(guest);
    },
    visitor: async ({ newPerson }, use) => use(await newPerson('Visitor')),
});
