import { useState, type ReactNode } from 'react';
import type { ClassificationDimension } from '../api/models';
import { apiRequest, type ApiError } from '../shared/api';
import { Field, FormDialog } from '../shared/FormDialog';
import { message } from '../shared/messages';
import type { Classification } from './page';

interface Props {
    /** The address of the classifications of the case in the API. */
    url: string;
    onClose: () => void;
}

interface EditProps extends Props {
    classifications: ReadonlyMap<number, Classification>;
}

type Input = Omit<Classification, 'id'>;

const EMPTY: Input = { title: '', dimension: 'CAUSE_CLASS', abbreviation: '', explanation: '' };

/** Sends the request and shows the explanation of the server in the dialog if it is refused. */
function useOwnError(onSaved: () => void): [(request: Promise<unknown>) => void, ReactNode] {
    const [error, setError] = useState('');
    const send = (request: Promise<unknown>) => {
        setError('');
        request.then(onSaved, (reason: ApiError) => setError(reason.message));
    };
    return [send, <div className="error-field" role="alert">{error}</div>];
}

const body = ({ title: name, dimension, abbreviation, explanation }: Input) => ({ name, dimension, abbreviation, explanation });

export function AddClassificationDialog({ url, onClose }: Props) {
    const [input, setInput] = useState(EMPTY);
    const [send, error] = useOwnError(onClose);
    return (
        <FormDialog
            id="addClassification-modal"
            title={message('addClassification.title')}
            onClose={onClose}
            onSubmit={() => send(apiRequest('POST', url, body(input)))}
            buttons={<button type="submit" id="addClassification-submit" className="btn success">{message('addClassification.title')}</button>}
        >
            <ClassificationFields
                ids={{ title: 'classificationName', dimension: 'classificationType', abbreviation: 'classificationAbbreviation', explanation: 'classificationExplanation' }}
                input={input} onChange={setInput}
            />
            {error}
        </FormDialog>
    );
}

export function EditClassificationDialog({ url, classifications, onClose }: EditProps) {
    const first = [...classifications.values()][0];
    const [id, setId] = useState(first?.id);
    const [input, setInput] = useState<Input>(first ?? EMPTY);
    const [send, error] = useOwnError(onClose);
    return (
        <FormDialog
            id="editClassification-modal"
            title={message('editClassification.title')}
            onClose={onClose}
            onSubmit={() => send(apiRequest('PUT', `${url}/${id}`, body(input)))}
            buttons={<button type="submit" id="editClassification-edit" className="btn success" disabled={id === undefined}>{message('editClassification.title')}</button>}
        >
            <ClassificationSelect id="edit-classificationId" classifications={classifications} value={id} onChange={chosen => {
                setId(chosen);
                setInput(classifications.get(chosen)!);
            }} />
            <ClassificationFields
                ids={{ title: 'edit-classificationTitle', dimension: 'edit-classificationType', abbreviation: 'edit-classificationAbbreviation', explanation: 'edit-classificationExplanation' }}
                input={input} onChange={setInput}
            />
            {error}
        </FormDialog>
    );
}

export function RemoveClassificationDialog({ url, classifications, onClose }: EditProps) {
    const [chosen, setChosen] = useState<number>();
    // The chosen one may be deleted by somebody else while the dialog is open
    const id = chosen !== undefined && classifications.has(chosen) ? chosen : [...classifications.keys()][0];
    const [send, error] = useOwnError(onClose);
    return (
        <FormDialog
            id="removeClassification-modal"
            title={message('removeClassification.title')}
            onClose={onClose}
            onSubmit={() => send(apiRequest('DELETE', `${url}/${id}`))}
            buttons={<button type="submit" id="removeClassification-submit" className="btn success" disabled={id === undefined}>{message('removeClassification.title')}</button>}
        >
            <ClassificationSelect id="remove-classificationId" classifications={classifications} value={id} onChange={setChosen} />
            {error}
        </FormDialog>
    );
}

interface SelectProps {
    id: string;
    classifications: ReadonlyMap<number, Classification>;
    value: number | undefined;
    onChange: (id: number) => void;
}

function ClassificationSelect({ id, classifications, value, onChange }: SelectProps) {
    return (
        <Field id={id} label={message('editClassification.classification')}>
            <select id={id} data-autofocus value={value} onChange={e => onChange(Number(e.target.value))}>
                {[...classifications.values()].map(({ id, title }) => <option key={id} value={id}>{title}</option>)}
            </select>
        </Field>
    );
}

interface FieldsProps {
    ids: Record<keyof Input, string>;
    input: Input;
    onChange: (input: Input) => void;
}

function ClassificationFields({ ids, input, onChange }: FieldsProps) {
    return (
        <>
            <Field id={ids.title} label={message('addClassification.classificationName')}>
                <input id={ids.title} type="text" data-autofocus maxLength={255} value={input.title} onChange={e => onChange({ ...input, title: e.target.value })} />
            </Field>
            <Field id={ids.dimension} label={message('addClassification.classificationType')}>
                <select id={ids.dimension} value={input.dimension} onChange={e => onChange({ ...input, dimension: e.target.value as ClassificationDimension })}>
                    <option value="CAUSE_CLASS">{message('dimensions.one')}</option>
                    <option value="PROCESS_AREA">{message('dimensions.two')}</option>
                </select>
            </Field>
            <Field id={ids.abbreviation} label={message('addClassification.classificationAbbreviation')}>
                <input id={ids.abbreviation} type="text" maxLength={255} value={input.abbreviation} onChange={e => onChange({ ...input, abbreviation: e.target.value })} />
            </Field>
            <Field id={ids.explanation} label={message('addClassification.classificationExplanation')}>
                <textarea id={ids.explanation} maxLength={255} value={input.explanation} onChange={e => onChange({ ...input, explanation: e.target.value })} />
            </Field>
        </>
    );
}
