import { ReactFlow, ViewportPortal, type Node, type NodeProps, type OnNodesChange } from '@xyflow/react';
import { useCallback, useEffect, useMemo, useRef, useState, type ReactNode } from 'react';
import type { ClassificationRelationMapData } from '../api/models';
import type { Point, Size } from '../shared/arrow';
import { FormDialog } from '../shared/FormDialog';
import { message } from '../shared/messages';
import { DotButtons, RoundMenu, type MenuItem } from '../shared/RoundMenu';
import { MAX_ZOOM, MIN_ZOOM } from '../shared/ZoomControl';
import { areaRelation, drawDiagram, placeNodes, relatedCauses, type DiagramLine, type DiagramNode, type Options } from './diagram';
import { useOpenedRelations } from './openedRelations';

type FlowNode = Node<{ node: DiagramNode }, 'classification'>;

const CLASSES = { root: 'rootNodeBox', area: 'nodeBox', class: 'whatNodeBox' };
const LOOP_RADIUS = 25;

const nodeTypes = { classification: ({ data: { node } }: NodeProps<FlowNode>) => <span title={node.title}>{node.label}</span> };
const noEdges: never[] = [];

interface Props {
    data: ClassificationRelationMapData;
    rootName: string;
    options: Options;
    images: string;
    /** The opened relations are remembered for this until the browser is closed. */
    storageId: string;
    size: Size;
    /** Whether the graph is a part of a page that is scrolled with the mouse wheel. */
    embedded?: boolean;
    children?: ReactNode;
}

/** How the process areas of causes are related. The case has a page for it, and monitoring shows it for many cases. */
export function DiagramGraph({ data, rootName, options, images, storageId, size, embedded, children }: Props) {
    const { opened, open, close } = useOpenedRelations(storageId);
    const [moved, setMoved] = useState<ReadonlyMap<string, Point>>(new Map());
    const [sizes, setSizes] = useState<ReadonlyMap<string, Size>>(new Map());
    const [selection, setSelection] = useState<{ key: string; byKeyboard: boolean } | null>(null);
    const [shownCauses, setShownCauses] = useState<DiagramLine | null>(null);
    const focusNext = useRef<string | null>(null);
    const frame = useRef<HTMLDivElement>(null);

    const diagram = useMemo(() => drawDiagram(data, rootName, options, opened), [data, rootName, options, opened]);
    const places = useMemo(() => placeNodes(diagram, moved), [diagram, moved]);
    const nodes = useMemo(() => diagram.nodes.map((node): FlowNode => ({
        id: node.id,
        type: 'classification',
        position: places.get(node.id)!,
        data: { node },
        className: `nopan ${CLASSES[node.kind]}`,
        draggable: node.kind !== 'class',
        measured: sizes.get(node.id),
    })), [diagram, places, sizes]);

    const onNodesChange: OnNodesChange<FlowNode> = useCallback(changes => {
        const measured = changes.getByType('dimensions').flatMap(({ id, dimensions }) => dimensions ? [[id, dimensions] as const] : []);
        if (measured.length > 0) setSizes(sizes => new Map([...sizes, ...measured]));
        const dragged = changes.getByType('position').flatMap(({ id, position }) => position ? [[id, position] as const] : []);
        if (dragged.length > 0) setMoved(moved => new Map([...moved, ...dragged]));
    }, []);

    useEffect(() => {
        const onKeyDown = (event: KeyboardEvent) => {
            if (event.key === 'Escape') setSelection(null);
        };
        document.addEventListener('keydown', onKeyDown);
        return () => document.removeEventListener('keydown', onKeyDown);
    }, []);

    useEffect(() => {
        // The page cannot have the focus before the dialog is gone
        if (shownCauses || focusNext.current === null) return;
        frame.current?.querySelector<HTMLElement>(`[data-dot="${focusNext.current}"]`)?.focus();
        focusNext.current = null;
    }, [shownCauses]);

    const choose = (key: string, byKeyboard: boolean) => setSelection({ key, byKeyboard });
    const line = diagram.lines.find(({ key }) => key === selection?.key);
    const label = (id: string) => {
        const node = diagram.nodes.find(node => node.id === id)!;
        return node.title ?? node.label;
    };

    const menu = (line: DiagramLine): (MenuItem | false)[] => {
        const item = (id: string, icon: string, label: string, run: () => void): MenuItem => ({
            id, label, icon: `${images}/icons/${icon}.png`, run: () => {
                setSelection(null);
                run();
            },
        });
        if (line.kind === 'classes') return [item('closeEdge', 'closing', message('editor.closeEdge'), () => close(areaRelation(line)))];
        return [
            line.kind === 'areas' && item('openEdge', 'opening', message('editor.openEdge'), () => open(line.key)),
            item('showRelatedCauseNames', 'cause_list', message('editor.showRelatedCauseNames'), () => setShownCauses(line)),
        ];
    };

    return (
        <div ref={frame} className="diagram" style={embedded ? size : undefined}>
            <ReactFlow
                nodes={nodes}
                edges={noEdges}
                nodeTypes={nodeTypes}
                onNodesChange={onNodesChange}
                onNodeDragStart={() => setSelection(null)}
                onPaneClick={() => setSelection(null)}
                nodeOrigin={[0.5, 0.5]}
                defaultViewport={{ x: size.width / 2, y: size.height / 2, zoom: 1 }}
                minZoom={MIN_ZOOM}
                maxZoom={MAX_ZOOM}
                zoomOnDoubleClick={false}
                zoomOnScroll={!embedded}
                preventScrolling={!embedded}
                nodesConnectable={false}
                nodesFocusable={false}
                elementsSelectable={false}
                nodeDragThreshold={3}
                deleteKeyCode={null}
                selectionKeyCode={null}
                forceColorMode="light"
            >
                <ViewportPortal>
                    <svg className="connections">
                        {diagram.lines.map(line => <Line key={line.key} line={line} places={places} onChoose={() => choose(line.key, false)} />)}
                    </svg>
                </ViewportPortal>
                {children}
                <DotButtons
                    dots={diagram.lines.map(line => ({ key: line.key, place: dotOf(line, places), label: `${label(line.from)} – ${label(line.to)}` }))}
                    onChoose={key => choose(key, true)}
                />
                {line && <RoundMenu key={line.key} center={dotOf(line, places)} radius={() => 30} items={menu(line)} focus={selection!.byKeyboard} />}
            </ReactFlow>
            {shownCauses && (
                <FormDialog
                    id="showCauses-modal" title={message('relatedCauses')} closeLabel={message('dialog.ok')}
                    onClose={() => {
                        focusNext.current = shownCauses.key;
                        setShownCauses(null);
                    }}
                >
                    <ol className="causeNameList" id="causeNameList">
                        {relatedCauses(data, shownCauses).map(name => <li key={name}>{name}</li>)}
                    </ol>
                </FormDialog>
            )}
        </div>
    );
}

function dotOf({ from, to }: DiagramLine, places: ReadonlyMap<string, Point>): Point {
    const start = places.get(from)!, end = places.get(to)!;
    return from === to ? { x: start.x, y: start.y - 12 - LOOP_RADIUS } : { x: (start.x + end.x) / 2, y: (start.y + end.y) / 2 };
}

function Line({ line, places, onChoose }: { line: DiagramLine; places: ReadonlyMap<string, Point>; onChoose: () => void }) {
    const { key, kind, from, to, color, width, glow } = line;
    const start = places.get(from)!, end = places.get(to)!, dot = dotOf(line, places);
    const path = from === to
        // A bow over the box
        ? `M ${start.x + LOOP_RADIUS} ${start.y - 12} a ${LOOP_RADIUS} ${LOOP_RADIUS} 0 0 0 ${-2 * LOOP_RADIUS} 0`
        : `M ${start.x} ${start.y} L ${end.x} ${end.y}`;
    return (
        <g data-connection={key} stroke={color} fill={color} style={glow > 0 ? { filter: `drop-shadow(0 0 ${glow / 2}px #000)` } : undefined}>
            <path d={path} fill="none" strokeWidth={width} />
            {kind === 'root'
                ? <path d={path} className="line-target nopan" onClick={onChoose} />
                : <>
                    <circle className="dot" cx={dot.x} cy={dot.y} r={6} stroke="none" />
                    <circle className="dot-target nopan" cx={dot.x} cy={dot.y} r={16} stroke="none" onClick={onChoose} />
                </>}
        </g>
    );
}
