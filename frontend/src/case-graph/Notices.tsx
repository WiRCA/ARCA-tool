import { useEffect } from 'react';
import { CloseButton } from '../shared/Changes';
import { message } from '../shared/messages';

export type Notice = 'help' | 'login' | 'correctionAdded';

const MILLIS: Record<Notice, number> = { help: 5000, login: 5000, correctionAdded: 3000 };

/** A message that goes away by itself. */
export function NoticeMessage({ notice, onClose }: { notice: Notice; onClose: () => void }) {
    useEffect(() => {
        const timer = setTimeout(onClose, MILLIS[notice]);
        return () => clearTimeout(timer);
    }, [notice, onClose]);

    switch (notice) {
        case 'help':
            return (
                <div id="help-message" className="alert-message block-message info" role="status">
                    <CloseButton id="help-message-close" onClick={onClose} />
                    <p><strong>{message('editor.help1')}</strong> {message('editor.help2')}</p>
                </div>
            );
        case 'login':
            return (
                <div id="login-help-message" className="alert-message error" role="alert">
                    <CloseButton id="login-help-message-close" onClick={onClose} />
                    <p><strong>{message('editor.loginHelp1')}</strong> {message('editor.loginHelp2')}</p>
                </div>
            );
        case 'correctionAdded':
            return <div id="correction-help-message" className="alert-message warning" role="status">{message('addCorrectiveAction.success')}</div>;
    }
}

export function RelationModeMessage() {
    return (
        <div id="relation-help-message" className="alert-message warning" role="status">
            <p><strong>{message('editor.addRelationInfo1')}</strong> {message('editor.addRelationInfo2')}</p>
        </div>
    );
}
