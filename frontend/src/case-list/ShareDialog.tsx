import { useEffect, useState } from 'react';
import type { CaseParticipant } from '../api/models';
import { ApiError, apiRequest } from '../shared/api';
import { useChanges } from '../shared/Changes';
import { FormDialog } from '../shared/FormDialog';
import { message } from '../shared/messages';

type Outcome = 'success' | 'invalidEmail' | 'mailFailed' | 'alreadyInvited';

interface Props {
    /** Of the case in the API. */
    caseUrl: string;
    /** Of the user, who cannot remove themselves. */
    email: string;
    onClose: () => void;
}

const same = (a: CaseParticipant, b: CaseParticipant) => a.id === b.id && a.invited === b.invited;

/** Who can open the case, and inviting more people to it by email. */
export function ShareDialog({ caseUrl, email, onClose }: Props) {
    const { save } = useChanges();
    const [participants, setParticipants] = useState<CaseParticipant[] | null>(null);
    const [invited, setInvited] = useState('');
    const [outcome, setOutcome] = useState<Outcome | null>(null);
    const [sending, setSending] = useState(false);
    useEffect(() => {
        void save(apiRequest<CaseParticipant[]>('GET', `${caseUrl}/participants`), setParticipants);
    }, [caseUrl, save]);

    const invite = async () => {
        const address = invited.trim();
        if (sending || !participants) return;
        if (address === '') return setOutcome('invalidEmail');
        if (participants.some(({ email }) => email.toLowerCase() === address.toLowerCase())) return setOutcome('alreadyInvited');
        setOutcome(null);
        setSending(true);
        try {
            const participant = await apiRequest<CaseParticipant>('POST', `${caseUrl}/invitations`, { email: address });
            setParticipants(participants => [...participants!, participant]);
            setInvited('');
            setOutcome('success');
        } catch (error) {
            setOutcome(error instanceof ApiError && error.status === 400 ? 'invalidEmail' : 'mailFailed');
        } finally {
            setSending(false);
        }
    };
    const remove = (participant: CaseParticipant) => {
        const url = `${caseUrl}/${participant.invited ? 'invitations' : 'members'}/${participant.id}`;
        void save(apiRequest('DELETE', url), () => setParticipants(participants => participants!.filter(it => !same(it, participant))));
    };

    return (
        <FormDialog
            id="rcacase-share-dialog" title={message('rcacase.share.dialog.title')} closeLabel={message('rcacase.share.dialog.close')}
            onSubmit={() => void invite()} onClose={onClose}
        >
            <label htmlFor="rcacase-share-dialog-invitedEmail-input"><b>{message('rcacase.share.dialog.inviteEmail')}</b></label>
            <div className="invite">
                <input id="rcacase-share-dialog-invitedEmail-input" type="email" data-autofocus value={invited} onChange={event => setInvited(event.target.value)} />
                <button type="submit" className="btn success" disabled={sending || !participants}>{message('rcacase.share.dialog.submitForm')}</button>
            </div>
            <div aria-live="polite">
                {outcome && (
                    <div id={`rcacase-share-dialog-${outcome}`} className={outcome === 'success' ? 'alert-message success' : 'alert-message error'}>
                        {message(`rcacase.share.dialog.${outcome}`)}
                    </div>
                )}
            </div>
            <p>{message('rcacase.share.dialog.whoHasAccess')}</p>
            {participants && (
                <table id="rcacase-share-dialog-persons">
                    <thead>
                        <tr>
                            <th scope="col">{message('rcacase.share.dialog.name')}</th>
                            <th scope="col">{message('rcacase.share.dialog.email')}</th>
                            <th scope="col">{message('rcacase.share.dialog.actions')}</th>
                        </tr>
                    </thead>
                    <tbody>
                        {participants.map(participant => (
                            <tr key={`${participant.invited} ${participant.id}`}>
                                <td>{participant.name}</td>
                                <td>{participant.email}</td>
                                <td>
                                    {participant.email !== email && (
                                        <button type="button" className="remove-user-share" aria-label={`${message('rcacase.share.dialog.remove')}: ${participant.email}`} onClick={() => remove(participant)}>
                                            {message('rcacase.share.dialog.remove')}
                                        </button>
                                    )}
                                </td>
                            </tr>
                        ))}
                    </tbody>
                </table>
            )}
        </FormDialog>
    );
}
