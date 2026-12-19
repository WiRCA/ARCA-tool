import { useLayoutEffect, useRef, type ReactNode } from 'react';
import { ChangeFailed, CloseButton, useChanges } from './Changes';
import { message } from './messages';

interface Props {
    id: string;
    title: string;
    /** The buttons that send the form. The first one is also for the Enter key. */
    buttons?: ReactNode;
    children: ReactNode;
    /** `button` is the id of the button that was used. */
    onSubmit?: (button: string | undefined) => void;
    /** On the button that closes the dialog without sending it. */
    closeLabel?: string;
    onClose: () => void;
}

/**
 * A dialog that is open as long as it is rendered. The element with `data-autofocus` gets the focus. The browser keeps
 * the focus inside and closes it with Escape.
 */
export function FormDialog({ id, title, buttons, children, onSubmit, closeLabel = message('dialog.cancel'), onClose }: Props) {
    const dialog = useRef<HTMLDialogElement>(null);
    const { clearFailure } = useChanges();
    useLayoutEffect(() => {
        const element = dialog.current!;
        element.showModal();
        element.querySelector<HTMLElement>('[data-autofocus]')?.focus();
        return () => element.close();
    }, []);

    return (
        <dialog
            ref={dialog}
            id={id}
            className="form-dialog"
            aria-labelledby={`${id}-title`}
            onCancel={event => {
                event.preventDefault();
                onClose();
            }}
            // The backdrop belongs to the dialog element; everything else is inside the form
            onMouseDown={event => event.target === dialog.current && onClose()}
        >
            <form
                noValidate
                onSubmit={event => {
                    event.preventDefault();
                    clearFailure();
                    onSubmit?.((event.nativeEvent as SubmitEvent).submitter?.id);
                }}
            >
                <div className="modal-header">
                    <CloseButton onClick={onClose} />
                    <h3 id={`${id}-title`}>{title}</h3>
                </div>
                <div className="modal-body">{children}</div>
                <div className="modal-footer">
                    {buttons}
                    <button type="button" className="btn secondary" onClick={onClose}>{closeLabel}</button>
                </div>
            </form>
            <ChangeFailed />
        </dialog>
    );
}

/** A labelled field. `invalid` marks it when the form could not be sent because of it. */
export function Field({ id, label, invalid, children }: { id: string; label: string; invalid?: boolean; children: ReactNode }) {
    return (
        <div className={invalid ? 'clearfix error' : 'clearfix'}>
            <label htmlFor={id}>{label}</label>
            <div className="input">{children}</div>
        </div>
    );
}
