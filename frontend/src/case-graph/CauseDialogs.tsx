import { useEffect, useState } from 'react';
import type { CorrectiveAction, LikeState } from '../api/models';
import { apiRequest } from '../shared/api';
import { useChanges } from '../shared/Changes';
import { Field, FormDialog } from '../shared/FormDialog';
import { message } from '../shared/messages';

const MAX_LENGTH = 255;

interface Props {
    /** The address of the cause in the API. */
    causeUrl: string;
    onClose: () => void;
}

export function AddCauseDialog({ causeUrl, canClassify, onClose }: Props & { canClassify: boolean }) {
    const { save } = useChanges();
    const [name, setName] = useState('');
    const [invalid, setInvalid] = useState(false);
    return (
        <FormDialog
            id="addcause-modal"
            title={message('addCause.title')}
            onClose={onClose}
            onSubmit={button => {
                setInvalid(!name.trim());
                // The server sends the new cause to everyone, also to this page
                if (name.trim()) void save(apiRequest('POST', `${causeUrl}/children`, { name: name.trim(), classify: button === 'addcauseandclassify-submit' }), onClose);
            }}
            buttons={<>
                <button type="submit" id="addcause-submit" className="btn success">{message('addCause.title')}</button>
                {canClassify && <button type="submit" id="addcauseandclassify-submit" className="btn success">{message('addNewCauseAndClassify.title')}</button>}
            </>}
        >
            <Field id="causeName" label={message('addCause.name')} invalid={invalid}>
                <input id="causeName" type="text" data-autofocus maxLength={MAX_LENGTH} aria-invalid={invalid} value={name} onChange={e => setName(e.target.value)} />
            </Field>
        </FormDialog>
    );
}

export function RenameCauseDialog({ causeUrl, oldName, onClose }: Props & { oldName: string }) {
    const { save } = useChanges();
    const [name, setName] = useState(oldName);
    const [invalid, setInvalid] = useState(false);
    return (
        <FormDialog
            id="renameCause-modal"
            title={message('renameCause.title')}
            onClose={onClose}
            onSubmit={() => {
                setInvalid(!name.trim());
                if (name.trim()) void save(apiRequest('PATCH', causeUrl, { name: name.trim() }), onClose);
            }}
            buttons={<button type="submit" id="renameCause-submit" className="btn success">{message('renameCause.title')}</button>}
        >
            <Field id="renamedName" label={message('renameCause.newName')} invalid={invalid}>
                <input id="renamedName" type="text" data-autofocus maxLength={MAX_LENGTH} aria-invalid={invalid} value={name} onChange={e => setName(e.target.value)} />
            </Field>
        </FormDialog>
    );
}

interface CorrectionsProps extends Props {
    api: string;
    canLike: boolean;
    onAdded: () => void;
}

export function CorrectionsDialog({ causeUrl, api, canLike, onAdded, onClose }: CorrectionsProps) {
    const { save } = useChanges();
    const [name, setName] = useState('');
    const [description, setDescription] = useState('');
    const [checked, setChecked] = useState(false);
    const [actions, setActions] = useState<CorrectiveAction[]>([]);
    useEffect(() => {
        let closed = false;
        // Without the list a new action can still be added
        apiRequest<CorrectiveAction[]>('GET', `${causeUrl}/corrections`).then(list => closed || setActions(list), () => undefined);
        return () => {
            closed = true;
        };
    }, [causeUrl]);

    const like = (id: number, method: 'PUT' | 'DELETE') =>
        save(apiRequest<LikeState>(method, `${api}/corrections/${id}/like`), ({ count: likeCount, hasLiked }) =>
            setActions(all => all.map(it => it.id === id ? { ...it, likeCount, hasLiked } : it)));

    return (
        <FormDialog
            id="addcorrection-modal"
            title={message('addCorrectiveAction.title')}
            onClose={onClose}
            onSubmit={() => {
                setChecked(true);
                if (name.trim() && description.trim()) void save(apiRequest('POST', `${causeUrl}/corrections`, { name, description }), onAdded);
            }}
            buttons={<button type="submit" id="submitCorrectiveActionButton" className="btn success">{message('addCorrectiveAction.submit')}</button>}
        >
            <Field id="ideaName" label={message('addCorrectiveAction.name')} invalid={checked && !name.trim()}>
                <input id="ideaName" type="text" data-autofocus maxLength={MAX_LENGTH} value={name} onChange={e => setName(e.target.value)} />
            </Field>
            <Field id="ideaDescription" label={message('addCorrectiveAction.description')} invalid={checked && !description.trim()}>
                <textarea id="ideaDescription" rows={2} value={description} onChange={e => setDescription(e.target.value)} />
            </Field>
            <div id="my_modal_body">
                {actions.length > 0 && <h3>{message('addCorrectiveAction.ideaHeader')}</h3>}
                {actions.map(({ id, name, description, likeCount, hasLiked }) => (
                    <div key={id} className="corrective-action">
                        <dl>
                            <dt>{name}</dt>
                            <dd>{description}</dd>
                        </dl>
                        <span id={`correction-${id}-likes`}>{likeCount}</span>
                        {canLike && (hasLiked
                            ? <button type="button" className="btn danger like" onClick={() => like(id, 'DELETE')}>-1</button>
                            : <button type="button" className="btn success like" onClick={() => like(id, 'PUT')}>+1</button>)}
                    </div>
                ))}
            </div>
        </FormDialog>
    );
}
