import http from 'k6/http';
import { fail } from 'k6';

export const BASE_URL = __ENV.ARCA_URL || 'http://localhost:8081';

const PASSWORD = 'secret';
const CHILDREN_PER_CAUSE = 6;

/** Stops the test if a request that prepares it does not succeed. */
function expectSuccess(response, what) {
    if (response.status < 200 || response.status >= 400) {
        fail(`${what}: ${response.status} ${response.error} ${String(response.body).slice(0, 300)}`);
    }
    return response;
}

function readCsrf(body) {
    const content = name => body.match(new RegExp(`<meta name="${name}" content="([^"]+)"`))[1];
    return { header: content('csrf-header'), token: content('csrf-token') };
}

/** Registers a new user. The result can be passed from `setup` to the virtual users, who then share the session. */
export function register() {
    const csrf = readCsrf(expectSuccess(http.get(`${BASE_URL}/register`), 'Opening the registration').body);
    expectSuccess(http.post(`${BASE_URL}/register`, {
        name: 'Load test',
        email: `load-${Date.now()}-${Math.floor(Math.random() * 1e9)}@example.test`,
        password: PASSWORD,
        passwordConfirmation: PASSWORD,
        _csrf: csrf.token,
    }, { redirects: 0 }), 'Registering');
    // Registering starts a new session, which has a token of its own
    const about = expectSuccess(http.get(`${BASE_URL}/about`), 'Reading the CSRF token');
    return {
        cookie: http.cookieJar().cookiesForURL(BASE_URL).JSESSIONID[0],
        csrf: readCsrf(about.body),
    };
}

/** Makes this virtual user continue the session. Needed in each iteration, because k6 clears the cookies. */
export function useSession(session) {
    http.cookieJar().set(BASE_URL, 'JSESSIONID', session.cookie);
}

/** Sends a change to the JSON API. Requests with the same tags are measured together. */
export function api(session, method, path, body, tags) {
    return http.request(method, `${BASE_URL}/api${path}`, JSON.stringify(body), {
        headers: { 'Content-Type': 'application/json', [session.csrf.header]: session.csrf.token },
        tags,
    });
}

/** Creates a private case whose graph has the given number of causes, including the root. */
export function createCase(session, causeCount) {
    const created = expectSuccess(http.post(`${BASE_URL}/cases`, {
        caseName: `Load test with ${causeCount} causes`,
        _csrf: session.csrf.token,
    }, { redirects: 0, tags: { name: 'prepare' } }), 'Creating a case');
    const path = created.headers.Location.replace(/^https?:\/\/[^/]+/, '');
    const causeIds = openGraph(path).causeIds;
    for (let i = 1; i < causeCount; i++) {
        const parentId = causeIds[Math.floor((i - 1) / CHILDREN_PER_CAUSE)];
        const response = api(session, 'POST', `/causes/${parentId}/children`, { name: `Cause ${i}` }, { name: 'prepare' });
        causeIds.push(expectSuccess(response, 'Adding a cause').json('id'));
    }
    return { path, causeIds };
}

/** Opens the graph page and reads from it what the page gives to its own JavaScript. */
export function openGraph(path, tags = { name: 'prepare' }) {
    const response = http.get(BASE_URL + path, { tags });
    const data = response.status === 200 && response.body.match(/window\.arca = (\{.*\});/);
    if (!data) return { response };
    const arca = JSON.parse(data[1]);
    return { response, lastReceived: arca.lastReceived, causeIds: arca.graphJson.map(node => Number(node.id)) };
}

/** Opens the page a few times: after a start the first requests are slow, because the JVM has not compiled the code yet. */
export function warmUp(path) {
    for (let i = 0; i < 30; i++) openGraph(path);
}
