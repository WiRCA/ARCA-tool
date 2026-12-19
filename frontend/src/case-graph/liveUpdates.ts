import { useEffect } from 'react';
import type { CaseChange, CaseEvent } from '../api/models';
import { ApiError, apiRequest } from '../shared/api';

const RETRY_MILLIS = 1000;

/**
 * Asks for the changes to the case over and over. The server answers when there is something new, or with an empty list
 * after a while.
 */
async function follow(url: string, after: number, onChange: (change: CaseChange) => void, stopped: () => boolean) {
    while (!stopped()) {
        try {
            const events = await apiRequest<CaseEvent[]>('GET', `${url}?after=${after}`);
            if (stopped()) return;
            for (const { id, data } of events) {
                after = id;
                // One failing event must not end the live updates
                try {
                    onChange(data);
                } catch (error) {
                    console.error(`Event ${data.type} failed`, error);
                }
            }
        } catch (error) {
            const status = error instanceof ApiError ? error.status : undefined;
            // 401: the session has ended; reloading leads to the login and then back to the case
            // 410: the server no longer has the events after the last one, for example after a restart
            if (status === 401 || status === 410) return window.location.reload();
            // Access to the case has been revoked, or it no longer exists
            if (status === 403 || status === 404) return;
            await new Promise(resolve => setTimeout(resolve, RETRY_MILLIS));
        }
    }
}

/** `onChange` has to stay the same from one rendering to the next. */
export function useLiveUpdates(url: string, after: number, onChange: (change: CaseChange) => void): void {
    useEffect(() => {
        let stopped = false;
        void follow(url, after, onChange, () => stopped);
        return () => {
            stopped = true;
        };
    }, [url, after, onChange]);
}
