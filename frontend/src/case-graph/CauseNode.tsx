import type { Node, NodeProps } from '@xyflow/react';
import { message } from '../shared/messages';
import type { Point, Size } from '../shared/arrow';
import type { Cause } from './graph';
import type { PageState } from './store';

export type CauseFlowNode = Node<{ cause: Cause }, 'cause'>;

/** What is inside the box. The box itself is the element of React Flow, with the classes from `boxClasses`. */
export function CauseNode({ data: { cause } }: NodeProps<CauseFlowNode>) {
    return (
        <>
            {cause.name}
            {cause.likes > 0 && (
                <span className="likeBoxWrapper">
                    <span className="likeBox label success">
                        {cause.likes} {message(cause.likes > 1 ? 'editor.multiplePoints' : 'editor.singlePoint')}
                    </span>
                </span>
            )}
        </>
    );
}

function boxClasses(cause: Cause, isRoot: boolean, isSelected: boolean): string {
    return [
        // React Flow would move the view when a box is dragged that stays in its place
        'nopan',
        isRoot ? 'rootNodeBox' : 'nodeBox',
        cause.corrected && 'corrected',
        cause.classifications.length > 0 && 'classified',
        isSelected && 'nodeBoxSelected',
    ].filter(Boolean).join(' ');
}

interface Drawn {
    cause: Cause;
    size: Size | undefined;
    offset: Point | undefined;
    isSelected: boolean;
    node: CauseFlowNode;
}

/**
 * Turns causes into nodes of React Flow. An unchanged cause keeps its node, because React Flow draws every new node
 * again.
 */
export class NodeMaker {
    private drawn = new Map<string, Drawn>();

    constructor(private readonly canEdit: boolean) {
    }

    make({ graph, sizes, offsets }: PageState, selectedId: string | null): CauseFlowNode[] {
        const drawn = new Map<string, Drawn>();
        for (const cause of graph.causes.values()) {
            const { id } = cause, size = sizes.get(id), offset = offsets.get(id), isSelected = id === selectedId;
            const old = this.drawn.get(id);
            if (old && old.cause === cause && old.size === size && old.offset === offset && old.isSelected === isSelected) {
                drawn.set(id, old);
                continue;
            }
            const isRoot = id === graph.rootId;
            const node: CauseFlowNode = {
                id,
                type: 'cause',
                position: { x: cause.x + (offset?.x ?? 0), y: cause.y + (offset?.y ?? 0) },
                data: old?.cause === cause ? old.node.data : { cause },
                className: boxClasses(cause, isRoot, isSelected),
                draggable: this.canEdit && !isRoot,
                ariaRole: 'button',
                measured: size,
            };
            drawn.set(id, { cause, size, offset, isSelected, node });
        }
        this.drawn = drawn;
        return [...drawn.values()].map(({ node }) => node);
    }
}
