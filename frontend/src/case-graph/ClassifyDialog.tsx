import { useState } from 'react';
import type { ClassificationPair } from '../api/models';
import { apiRequest } from '../shared/api';
import { useChanges } from '../shared/Changes';
import { FormDialog } from '../shared/FormDialog';
import { message } from '../shared/messages';
import type { Classification } from './page';

interface Props {
    causeUrl: string;
    classifications: ReadonlyMap<number, Classification>;
    /** The present classifications of the cause. */
    pairs: ClassificationPair[];
    onClose: () => void;
}

/** A process area, with the cause classes that the cause has in it. */
interface Area {
    id: number;
    classIds: number[];
}

function groupByArea(pairs: ClassificationPair[]): Area[] {
    const areas = new Map<number, Area>();
    for (const { parentId, childId } of pairs) {
        const area = areas.get(parentId);
        if (area) area.classIds.push(childId);
        else areas.set(parentId, { id: parentId, classIds: [childId] });
    }
    return [...areas.values()];
}

/** First a process area is chosen on the left, and then cause classes for it on the right. */
export function ClassifyDialog({ causeUrl, classifications, pairs, onClose }: Props) {
    const { save } = useChanges();
    const [chosen, setChosen] = useState(() => groupByArea(pairs));
    const [selectedId, setSelectedId] = useState<number | null>(null);

    const all = [...classifications.values()];
    const hasDimension = (id: number, dimension: string) => classifications.get(id)?.dimension === dimension;
    // A classification may have been deleted while the dialog is open
    const areas = chosen.filter(({ id }) => hasDimension(id, 'PROCESS_AREA'))
        .map(({ id, classIds }) => ({ id, classIds: classIds.filter(it => hasDimension(it, 'CAUSE_CLASS')) }));
    const selected = areas.find(({ id }) => id === selectedId);
    const title = (id: number) => classifications.get(id)!.title;
    const change = (areaId: number, classIds: (old: number[]) => number[]) =>
        setChosen(old => old.map(area => area.id === areaId ? { ...area, classIds: classIds(area.classIds) } : area));
    const removeButton = (name: string, onClick: () => void) => (
        <button type="button" className="remove" aria-label={message('tagCause.remove').replace('{0}', name)} onClick={onClick}>&times;</button>
    );

    return (
        <FormDialog
            id="tagcause-modal"
            title={message('tagCause.title')}
            onClose={onClose}
            onSubmit={() => {
                const classifications = areas.flatMap(({ id, classIds }) => classIds.map(childId => ({ parentId: id, childId })));
                void save(apiRequest('PUT', `${causeUrl}/classifications`, { classifications }), onClose);
            }}
            buttons={<button type="submit" id="tagCauseButton" className="btn success">{message('tagCause.title')}</button>}
        >
            <div className="classify">
                <div id="tagAreaLeft">
                    <h4>{message('tagCause.processArea')}</h4>
                    {all.filter(it => it.dimension === 'PROCESS_AREA' && !areas.some(({ id }) => id === it.id)).map(({ id, title }) => (
                        <button key={id} type="button" onClick={() => {
                            setChosen(old => [...old.filter(area => area.id !== id), { id, classIds: [] }]);
                            setSelectedId(id);
                        }}>{title}</button>
                    ))}
                </div>
                <div id="tagAreaMiddle">
                    {areas.map(({ id, classIds }) => (
                        <div key={id} className={id === selectedId ? 'tagAreaSection selected' : 'tagAreaSection'}>
                            <button type="button" className="tagAreaTitle" aria-pressed={id === selectedId} onClick={() => setSelectedId(id)}>{title(id)}</button>
                            {removeButton(title(id), () => setChosen(old => old.filter(area => area.id !== id)))}
                            <div className="tags">
                                {classIds.map(classId => (
                                    <span key={classId} className="tag">
                                        {title(classId)}
                                        {removeButton(title(classId), () => change(id, old => old.filter(it => it !== classId)))}
                                    </span>
                                ))}
                            </div>
                        </div>
                    ))}
                </div>
                <div id="tagAreaRight">
                    <h4>{message('tagCause.causeClass')}</h4>
                    {all.filter(it => it.dimension === 'CAUSE_CLASS' && !selected?.classIds.includes(it.id)).map(({ id, title }) => (
                        <button key={id} type="button" disabled={!selected} onClick={() => change(selected!.id, old => [...old, id])}>{title}</button>
                    ))}
                </div>
            </div>
        </FormDialog>
    );
}
