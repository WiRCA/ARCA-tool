import { useState } from 'react';
import type { Opened } from './diagram';

const STORAGE_KEY = 'arca.openedRelations';

function read(id: string): Opened {
    try {
        const stored = JSON.parse(sessionStorage.getItem(STORAGE_KEY) ?? '{}');
        // Only of the case that was looked at last
        return new Set(stored.id === id ? stored.opened : []);
    } catch {
        return new Set();
    }
}

/** The relations that the user has opened. They stay open when the page is loaded again. */
export function useOpenedRelations(id: string) {
    const [opened, setOpened] = useState(() => read(id));
    const change = (opened: Opened) => {
        sessionStorage.setItem(STORAGE_KEY, JSON.stringify({ id, opened: [...opened] }));
        setOpened(opened);
    };
    return {
        opened,
        open: (key: string) => change(new Set([...opened, key])),
        close: (key: string) => change(new Set([...opened].filter(it => it !== key))),
    };
}
