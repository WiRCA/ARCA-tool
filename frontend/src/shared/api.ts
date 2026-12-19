/** A request that the server refused, or that did not reach it. */
export class ApiError extends Error {
    constructor(message: string, readonly status?: number) {
        super(message);
    }
}

function meta(name: string): string {
    return document.querySelector<HTMLMetaElement>(`meta[name="${name}"]`)?.content ?? '';
}

/**
 * Sends a request to the JSON API described in openapi.yaml. A failure is an ApiError, whose message is the explanation
 * of the server.
 */
export async function apiRequest<T = void>(method: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE', url: string, body?: unknown): Promise<T> {
    const headers: Record<string, string> = { Accept: 'application/json, application/problem+json' };
    // Spring Security rejects changes without the CSRF token that the page was rendered with
    if (method !== 'GET') headers[meta('csrf-header')] = meta('csrf-token');
    if (body !== undefined) headers['Content-Type'] = 'application/json';

    let response: Response;
    try {
        response = await fetch(url, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) });
    } catch (error) {
        throw new ApiError(String(error));
    }
    const text = await response.text();
    if (!response.ok) throw new ApiError(problemDetail(text) ?? (response.statusText || String(response.status)), response.status);
    return (text ? JSON.parse(text) : undefined) as T;
}

function problemDetail(text: string): string | undefined {
    try {
        return JSON.parse(text).detail;
    } catch {
        // Not a problem document, for example from a proxy
        return undefined;
    }
}
