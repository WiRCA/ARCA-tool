import { expect } from '@playwright/test';

const mailpit = process.env.ARCA_MAILPIT_URL ?? 'http://localhost:58025';

/** Waits for a message to the address in the test mail server. */
export async function receivedMail(request, address) {
    let id;
    await expect.poll(async () => {
        const result = await request.get(`${mailpit}/api/v1/search`, { params: { query: `to:"${address}"` } });
        id = (await result.json()).messages[0]?.ID;
        return id;
    }, { message: `mail to ${address}` }).toBeTruthy();
    return (await request.get(`${mailpit}/api/v1/message/${id}`)).json();
}
