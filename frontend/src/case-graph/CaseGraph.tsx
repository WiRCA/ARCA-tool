import { ReactFlow, ViewportPortal, type OnNodesChange } from '@xyflow/react';
import { useCallback, useEffect, useMemo, useRef, useState, type KeyboardEvent } from 'react';
import type { CaseChange, LikeState } from '../api/models';
import { ChangeFailed, useChanges } from '../shared/Changes';
import { PageLinks } from '../shared/PageLinks';
import { DotButtons, RoundMenu, type MenuItem } from '../shared/RoundMenu';
import { KeepCentered, MAX_ZOOM, MIN_ZOOM, ZoomControl } from '../shared/ZoomControl';
import { apiRequest } from '../shared/api';
import { dotPlace, meetBox, type Point } from '../shared/arrow';
import { message } from '../shared/messages';
import { AddCauseDialog, CorrectionsDialog, RenameCauseDialog } from './CauseDialogs';
import { CauseNode, NodeMaker, type CauseFlowNode } from './CauseNode';
import { AddClassificationDialog, EditClassificationDialog, RemoveClassificationDialog } from './ClassificationDialogs';
import { ClassifyDialog } from './ClassifyDialog';
import { Connections } from './Connections';
import { ClassificationButtons } from './ClassificationButtons';
import { branch, readGraph, type Cause, type Relation } from './graph';
import { useLiveUpdates } from './liveUpdates';
import { NoticeMessage, RelationModeMessage, type Notice } from './Notices';
import type { PageData } from './page';
import { PageStore, usePageState } from './store';

/** What has the round menu around it. */
type Selection =
    | { kind: 'cause'; id: string; byKeyboard: boolean }
    | { kind: 'connection'; key: string; byKeyboard: boolean };

type OpenDialog =
    | { kind: 'addCause' | 'renameCause' | 'corrections' | 'classify'; causeId: string }
    | { kind: 'addClassification' | 'editClassification' | 'removeClassification' };

const nodeTypes = { cause: CauseNode };
const noEdges: never[] = [];
const MOVE_KEYS: Record<string, [number, number]> = { ArrowUp: [0, -10], ArrowDown: [0, 10], ArrowLeft: [-10, 0], ArrowRight: [10, 0] };

function focusCause(id: string) {
    document.querySelector<HTMLElement>(`.react-flow__node[data-id="${id}"]`)?.focus({ preventScroll: true });
}

export function CaseGraph({ page }: { page: PageData }) {
    const { canEdit, urls } = page;
    const isOwner = page.currentUser === page.ownerId;
    const [store] = useState(() => new PageStore(readGraph(page)));
    const [nodeMaker] = useState(() => new NodeMaker(canEdit));
    const state = usePageState(store);
    const { graph, sizes } = state;
    const { save } = useChanges();

    const [selection, setSelection] = useState<Selection | null>(null);
    const [dialog, setDialog] = useState<OpenDialog | null>(null);
    const [notice, setNotice] = useState<Notice | null>('help');
    /** In the relation mode, the cause whose consequence is chosen next. */
    const [relationFrom, setRelationFrom] = useState<string | null>(null);
    /** The causes that I am moving: what others do to them meanwhile would only make them jump. */
    const held = useRef<ReadonlySet<string>>(new Set());
    const movedByKey = useRef<string | null>(null);
    const focusNext = useRef<string | null>(null);
    const closeNotice = useCallback(() => setNotice(null), []);
    const causeUrl = (id: string) => `${urls.api}/causes/${id}`;

    useLiveUpdates(urls.events, page.lastReceived, useCallback((change: CaseChange) => {
        if (change.type === 'nodemovedevent' && held.current.has(change.causeId)) return;
        store.receive(change);
        if (change.type === 'addcauseevent' && change.classify && page.currentUser !== null && change.creatorId === String(page.currentUser)) {
            setDialog({ kind: 'classify', causeId: change.causeTo });
        }
    }, [store, page]));

    const selectedCause = selection?.kind === 'cause' ? graph.causes.get(selection.id) : undefined;
    const selectedId = selectedCause?.id ?? null;
    const nodes = useMemo(() => nodeMaker.make(state, selectedId), [nodeMaker, state, selectedId]);
    const places = useMemo(() => new Map(nodes.map(({ id, position }) => [id, position])), [nodes]);
    const dotOf = ({ from, to }: Relation): Point => {
        const start = places.get(from)!;
        return dotPlace(start, meetBox(start, places.get(to)!, sizes.get(to) ?? { width: 0, height: 0 }));
    };

    // Moving

    const onNodesChange: OnNodesChange<CauseFlowNode> = useCallback(changes => {
        const sizes = changes.getByType('dimensions').flatMap(({ id, dimensions: size }) => size ? [{ id, size }] : []);
        if (sizes.length > 0) store.measured(sizes);
        changes.getByType('position').forEach(({ id, position }) => {
            if (position) store.dispatch({ type: 'moveBranch', id, ...position });
        });
    }, [store]);

    const startMove = (id: string) => {
        setSelection(null);
        held.current = new Set(branch(store.get().graph, id).map(cause => cause.id));
    };

    const endMove = (id: string) => {
        store.dispatch({ type: 'roundBranch', id });
        held.current = new Set();
        branch(store.get().graph, id).forEach(({ id, x, y }) => void save(apiRequest('PUT', `${causeUrl(id)}/position`, { x, y })));
    };

    // Choosing

    const chooseCause = (id: string, byKeyboard: boolean) => {
        setNotice(null);
        if (!canEdit) {
            setNotice('login');
        } else if (relationFrom === null) {
            setSelection({ kind: 'cause', id, byKeyboard });
        } else if (relationFrom !== id) {
            void save(apiRequest('POST', `${causeUrl(relationFrom)}/relations`, { toId: Number(id) }));
            setRelationFrom(null);
        }
    };

    const chooseConnection = useCallback((key: string) => {
        setNotice(null);
        setSelection({ kind: 'connection', key, byKeyboard: false });
    }, []);

    const closeDialog = () => {
        // The dialog that was open when this was made, and not one that an event has opened since
        setDialog(open => open === dialog ? null : open);
        if (dialog && 'causeId' in dialog) focusNext.current = dialog.causeId;
    };

    useEffect(() => {
        // The page cannot have the focus before the dialog is gone
        if (dialog || focusNext.current === null) return;
        focusCause(focusNext.current);
        focusNext.current = null;
    }, [dialog]);

    useEffect(() => {
        const onKeyDown = (event: globalThis.KeyboardEvent) => {
            // An open dialog closes itself
            if (event.key !== 'Escape' || dialog) return;
            if (relationFrom !== null) {
                setRelationFrom(null);
            } else if (selection) {
                setSelection(null);
                if (selection.kind === 'cause') focusCause(selection.id);
            }
        };
        document.addEventListener('keydown', onKeyDown);
        return () => document.removeEventListener('keydown', onKeyDown);
    }, [dialog, relationFrom, selection]);

    const onNodeKeyDown = (event: KeyboardEvent) => {
        const id = (event.target as HTMLElement).closest<HTMLElement>('.react-flow__node')?.dataset.id;
        if (!id) return;
        if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            chooseCause(id, true);
        } else if (MOVE_KEYS[event.key] && canEdit && id !== graph.rootId) {
            event.preventDefault();
            if (movedByKey.current !== id) startMove(id);
            movedByKey.current = id;
            const [dx, dy] = MOVE_KEYS[event.key]!, { x, y } = store.get().graph.causes.get(id)!, speed = event.shiftKey ? 4 : 1;
            store.dispatch({ type: 'moveBranch', id, x: x + dx * speed, y: y + dy * speed });
        }
    };

    const onNodeKeyUp = (event: KeyboardEvent) => {
        if (movedByKey.current === null || !MOVE_KEYS[event.key]) return;
        endMove(movedByKey.current);
        movedByKey.current = null;
    };

    // The round menu

    const openDialog = (dialog: OpenDialog) => {
        setSelection(null);
        setDialog(dialog);
    };

    const like = (id: string, method: 'PUT' | 'DELETE') => {
        // The owner may like a cause many times
        if (!isOwner) setSelection(null);
        void save(apiRequest<LikeState>(method, `${causeUrl(id)}/like`), ({ count: likes, hasLiked: likedByMe }) =>
            store.dispatch({ type: 'liked', id, likes, likedByMe }));
    };

    const causeMenu = ({ id, creatorId, likedByMe }: Cause): (MenuItem | false)[] => {
        const isLoggedIn = page.currentUser !== null;
        const canChange = id !== graph.rootId && isLoggedIn && (isOwner || creatorId === String(page.currentUser));
        const icon = (name: string) => `${urls.images}/icons/${name}.png`;
        return [
            { id: 'addCause', icon: icon('add_2'), label: message('editor.addCause'), run: () => openDialog({ kind: 'addCause', causeId: id }) },
            {
                id: 'addRelation', icon: icon('back_1'), label: message('editor.addRelation'), run: () => {
                    setSelection(null);
                    setRelationFrom(id);
                    focusCause(id);
                },
            },
            { id: 'addCorrection', icon: icon('light_bulb'), label: message('editor.addCorrection'), run: () => openDialog({ kind: 'corrections', causeId: id }) },
            canChange && {
                id: 'removeCause', icon: icon('trash'), label: message('editor.delete'), run: () => {
                    setSelection(null);
                    void save(apiRequest('DELETE', causeUrl(id)));
                },
            },
            canChange && { id: 'renameCause', icon: icon('edit'), label: message('editor.renameCause'), run: () => openDialog({ kind: 'renameCause', causeId: id }) },
            isLoggedIn && (!likedByMe || isOwner) && { id: 'likeCause', icon: icon('thumb_up'), label: message('editor.likeCause'), run: () => like(id, 'PUT') },
            isLoggedIn && likedByMe && { id: 'dislikeCause', icon: icon('thumb_down'), label: message('editor.dislikeCause'), run: () => like(id, 'DELETE') },
            { id: 'tagCause', icon: `${urls.images}/tag.png`, label: message('tagCause.title'), run: () => openDialog({ kind: 'classify', causeId: id }) },
        ];
    };

    const removeRelation = ({ from, to }: Relation): MenuItem => ({
        id: 'removeRelation', icon: `${urls.images}/icons/trash.png`, label: message('editor.deleteRelation'), run: () => {
            setSelection(null);
            void save(apiRequest('DELETE', `${causeUrl(from)}/relations/${to}`));
        },
    });

    const selectedRelation = selection?.kind === 'connection' ? graph.relations.get(selection.key) : undefined;

    return (
        <>
            <ReactFlow
                nodes={nodes}
                edges={noEdges}
                nodeTypes={nodeTypes}
                onNodesChange={onNodesChange}
                onNodeDragStart={(_, { id }) => startMove(id)}
                onNodeDragStop={(_, { id }) => endMove(id)}
                onNodeClick={(_, { id }) => chooseCause(id, false)}
                onPaneClick={() => {
                    setNotice(null);
                    setSelection(null);
                }}
                onKeyDown={onNodeKeyDown}
                onKeyUp={onNodeKeyUp}
                nodeOrigin={[0.5, 0.5]}
                defaultViewport={{ x: window.innerWidth / 2, y: window.innerHeight / 2, zoom: 1 }}
                minZoom={MIN_ZOOM}
                maxZoom={MAX_ZOOM}
                zoomOnDoubleClick={false}
                nodesConnectable={false}
                elementsSelectable={false}
                // A tap is seldom quite still
                nodeDragThreshold={3}
                deleteKeyCode={null}
                selectionKeyCode={null}
                ariaLabelConfig={{ 'node.a11yDescription.default': canEdit ? message('editor.keyboardHelp') : '' }}
                forceColorMode="light"
                className={relationFrom === null ? undefined : 'relation-mode'}
            >
                <ViewportPortal>
                    <Connections
                        relations={graph.relations} placeOf={id => places.get(id)!} sizes={sizes} selectedId={selectedId}
                        onChoose={canEdit ? chooseConnection : undefined}
                    />
                </ViewportPortal>
                <KeepCentered />
                <ZoomControl images={urls.images} />
                {selectedCause && (
                    <RoundMenu
                        key={selectedCause.id}
                        center={places.get(selectedCause.id)!}
                        radius={zoom => {
                            const { width, height } = sizes.get(selectedCause.id) ?? { width: 0, height: 0 };
                            return Math.max(60, Math.hypot(width, height) / 2 * zoom + 35);
                        }}
                        items={causeMenu(selectedCause)}
                        focus={selection!.byKeyboard}
                    />
                )}
                {selectedCause && (
                    <DotButtons
                        dots={[...graph.relations].filter(([, { from, to }]) => from === selectedId || to === selectedId).map(([key, relation]) => ({
                            key,
                            place: dotOf(relation),
                            label: `${message('editor.deleteRelation')}: ${graph.causes.get(relation.from)!.name} → ${graph.causes.get(relation.to)!.name}`,
                        }))}
                        onChoose={key => setSelection({ kind: 'connection', key, byKeyboard: true })}
                    />
                )}
                {selectedRelation && (
                    <RoundMenu key={`${selectedRelation.from} ${selectedRelation.to}`} center={dotOf(selectedRelation)} radius={() => 0} items={[removeRelation(selectedRelation)]} focus={selection!.byKeyboard} />
                )}
            </ReactFlow>

            <PageLinks urls={urls} current="graph" />
            {isOwner && (
                <ClassificationButtons
                    images={urls.images}
                    onAdd={() => openDialog({ kind: 'addClassification' })}
                    onEdit={() => openDialog({ kind: 'editClassification' })}
                    onRemove={() => openDialog({ kind: 'removeClassification' })}
                />
            )}

            {notice && <NoticeMessage notice={notice} onClose={closeNotice} />}
            {relationFrom !== null && <RelationModeMessage />}
            {!dialog && <ChangeFailed />}
            {dialog && renderDialog(dialog)}
        </>
    );

    function renderDialog(dialog: OpenDialog) {
        const props = { onClose: closeDialog };
        const classifications = { ...props, url: urls.classifications, classifications: graph.classifications };
        switch (dialog.kind) {
            case 'addClassification':
                return <AddClassificationDialog {...classifications} />;
            case 'editClassification':
                return <EditClassificationDialog {...classifications} />;
            case 'removeClassification':
                return <RemoveClassificationDialog {...classifications} />;
        }
        const cause = graph.causes.get(dialog.causeId);
        const causeProps = { ...props, causeUrl: causeUrl(dialog.causeId) };
        switch (dialog.kind) {
            case 'addCause':
                return <AddCauseDialog key={dialog.causeId} {...causeProps} canClassify={page.currentUser !== null} />;
            case 'renameCause':
                return <RenameCauseDialog key={dialog.causeId} {...causeProps} oldName={cause?.name ?? ''} />;
            case 'classify':
                return <ClassifyDialog key={dialog.causeId} {...causeProps} classifications={graph.classifications} pairs={cause?.classifications ?? []} />;
            case 'corrections':
                return <CorrectionsDialog key={dialog.causeId} {...causeProps} api={urls.api} canLike={page.currentUser !== null} onAdded={() => {
                    closeDialog();
                    setNotice('correctionAdded');
                }} />;
        }
    }
}
