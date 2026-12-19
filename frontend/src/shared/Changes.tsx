import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import { message } from './messages';

interface Changes {
    /** Waits for a change to be saved. Tells the user if it was not. */
    save: <T>(request: Promise<T>, onSaved?: (result: T) => void) => Promise<void>;
    failed: boolean;
    clearFailure: () => void;
}

const ChangesContext = createContext<Changes | null>(null);

export function useChanges(): Changes {
    return useContext(ChangesContext)!;
}

export function ChangesProvider({ children }: { children: ReactNode }) {
    const [failed, setFailed] = useState(false);
    const leaving = useRef(false);
    useEffect(() => {
        // Requests that end because the page is being left are not failures
        const leave = () => {
            leaving.current = true;
        };
        window.addEventListener('beforeunload', leave);
        return () => window.removeEventListener('beforeunload', leave);
    }, []);

    const save = useCallback(async <T,>(request: Promise<T>, onSaved?: (result: T) => void) => {
        let result: T;
        try {
            result = await request;
        } catch {
            if (!leaving.current) setFailed(true);
            return;
        }
        onSaved?.(result);
    }, []);
    const clearFailure = useCallback(() => setFailed(false), []);
    const changes = useMemo(() => ({ save, failed, clearFailure }), [save, failed, clearFailure]);
    return <ChangesContext value={changes}>{children}</ChangesContext>;
}

export function ChangeFailed() {
    const { failed, clearFailure } = useChanges();
    return failed && (
        <div id="change-failed-message" className="alert-message error" role="alert">
            <CloseButton id="change-failed-message-close" onClick={clearFailure} />
            <p>
                <strong>{message('editor.changeFailed1')}</strong> {message('editor.changeFailed2')}{' '}
                <button type="button" id="change-failed-reload" className="link" onClick={() => window.location.reload()}>
                    {message('editor.changeFailedReload')}
                </button>
            </p>
        </div>
    );
}

export function CloseButton({ id, onClick }: { id?: string; onClick: () => void }) {
    return <button type="button" id={id} className="close" aria-label={message('dialog.close')} onClick={onClick}>&times;</button>;
}
