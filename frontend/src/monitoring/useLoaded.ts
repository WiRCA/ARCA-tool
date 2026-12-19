import { useEffect, useState } from 'react';
import { apiRequest } from '../shared/api';

export interface Loaded<T> {
    /** Of the previous addresses until the new ones have been loaded. Null before that, and if nothing is shown. */
    data: T | null;
    /** Grows with every load, so that the state of what is shown can begin again. */
    version: number;
    loading: boolean;
    failed: boolean;
}

/** Loads JSON from the addresses whenever they change. Null in their place gives null, and only nulls clear the data. */
export function useLoaded<T extends unknown[]>(...urls: { [K in keyof T]: string | null }): Loaded<T> {
    const [state, setState] = useState<Loaded<T>>({ data: null, version: 0, loading: false, failed: false });
    const key = JSON.stringify(urls);
    useEffect(() => {
        const urls: (string | null)[] = JSON.parse(key);
        if (urls.every(url => url === null)) {
            setState(({ version }) => ({ data: null, version, loading: false, failed: false }));
            return;
        }
        let current = true;
        setState(state => ({ ...state, loading: true, failed: false }));
        Promise.all(urls.map(url => url === null ? null : apiRequest('GET', url))).then(
            data => current && setState(({ version }) => ({ data: data as T, version: version + 1, loading: false, failed: false })),
            () => current && setState(({ version }) => ({ data: null, version, loading: false, failed: true })),
        );
        return () => {
            current = false;
        };
    }, [key]);
    return state;
}
