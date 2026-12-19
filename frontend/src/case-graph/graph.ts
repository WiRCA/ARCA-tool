import type { CaseChange, ClassificationPair } from '../api/models';
import type { Classification, PageData } from './page';

export interface Cause {
    id: string;
    name: string;
    x: number;
    y: number;
    /** The cause that this one was added to, which takes it along when moved. Empty if their relation was deleted. */
    parentId: string;
    creatorId: string;
    likes: number;
    likedByMe: boolean;
    corrected: boolean;
    classifications: ClassificationPair[];
}

/** From a cause to its consequence. The line from a subcause to its parent is one too. */
export interface Relation {
    from: string;
    to: string;
}

/** A case as the page knows it. Never changed in place. */
export interface CaseGraph {
    rootId: string;
    causes: ReadonlyMap<string, Cause>;
    /** By the pair of causes: there is at most one between two of them, whichever way it points. */
    relations: ReadonlyMap<string, Relation>;
    classifications: ReadonlyMap<number, Classification>;
}

export type Action =
    | CaseChange
    /** Moves a cause and its subcauses along with it. */
    | { type: 'moveBranch'; id: string; x: number; y: number }
    /** Rounds the positions of a branch as the server stores them. */
    | { type: 'roundBranch'; id: string }
    | { type: 'liked'; id: string; likes: number; likedByMe: boolean };

export function pairKey(first: string, second: string): string {
    return Number(first) < Number(second) ? `${first}-${second}` : `${second}-${first}`;
}

export function readGraph(page: Pick<PageData, 'rootNodeId' | 'graphJson' | 'classifications'>): CaseGraph {
    const relations = new Map<string, Relation>();
    for (const { id, adjacencies } of page.graphJson) {
        for (const { nodeTo, data } of adjacencies) {
            const key = pairKey(id, nodeTo);
            // Without data it is a cause of this one, and with data a consequence
            if (!relations.has(key)) relations.set(key, data ? { from: id, to: nodeTo } : { from: nodeTo, to: id });
        }
    }
    return {
        rootId: String(page.rootNodeId),
        causes: new Map(page.graphJson.map(({ id, name, data }) => [id, {
            id,
            name,
            x: data.xCoordinate || 0,
            y: data.yCoordinate || 0,
            parentId: data.parent,
            creatorId: data.creatorId,
            likes: data.likeCount,
            likedByMe: data.hasUserLiked,
            corrected: data.hasCorrections,
            classifications: toPairs(data.classifications),
        }])),
        relations,
        classifications: new Map(Object.values(page.classifications).map(it => [it.id, it])),
    };
}

/** The graph after the action. A changed cause may already be missing, if it was deleted at the same time. */
export function update(graph: CaseGraph, action: Action): CaseGraph {
    switch (action.type) {
        case 'addcauseevent': {
            const parent = graph.causes.get(action.causeFrom);
            // The page may have been loaded after the cause was added
            if (!parent || graph.causes.has(action.causeTo)) return graph;
            return withCause({
                ...graph,
                relations: new Map(graph.relations).set(pairKey(action.causeTo, parent.id), { from: action.causeTo, to: parent.id }),
            }, {
                id: action.causeTo,
                name: action.text,
                x: parent.x + Number(action.x),
                y: parent.y + Number(action.y),
                parentId: parent.id,
                creatorId: String(action.creatorId),
                likes: 0,
                likedByMe: false,
                corrected: false,
                classifications: [],
            });
        }
        case 'causeRenameEvent':
            return changeCause(graph, action.causeId, { name: action.newName });
        case 'nodemovedevent':
            return changeCause(graph, action.causeId, { x: Number(action.x), y: Number(action.y) });
        case 'amountOfLikesEvent':
            return changeCause(graph, action.causeId, { likes: Number(action.amountOfLikes) });
        case 'liked':
            return changeCause(graph, action.id, { likes: action.likes, likedByMe: action.likedByMe });
        case 'addcorrectionevent':
            return changeCause(graph, action.correctionTo, { corrected: true });
        case 'causeclassificationevent':
            return changeCause(graph, String(action.causeId), { classifications: toPairs(action.classifications) });
        case 'deletecauseevent': {
            const causes = new Map(graph.causes);
            if (!causes.delete(action.causeId)) return graph;
            const relations = [...graph.relations].filter(([, { from, to }]) => from !== action.causeId && to !== action.causeId);
            return withParents({ ...graph, causes, relations: new Map(relations) });
        }
        case 'addrelationevent': {
            const { causeFrom: from, causeTo: to } = action;
            const key = pairKey(from, to);
            if (graph.relations.has(key) || !graph.causes.has(from) || !graph.causes.has(to)) return graph;
            return withParents({ ...graph, relations: new Map(graph.relations).set(key, { from, to }) });
        }
        case 'deleterelationevent': {
            const relations = new Map(graph.relations);
            return relations.delete(pairKey(String(action.causeId), String(action.toId))) ? withParents({ ...graph, relations }) : graph;
        }
        case 'addclassificationevent':
        case 'editclassificationevent': {
            const { id, name: title, dimension, abbreviation, explanation } = action;
            if (action.type === 'editclassificationevent' && !graph.classifications.has(id)) return graph;
            const classification = { id, title, dimension, abbreviation, explanation };
            return { ...graph, classifications: new Map(graph.classifications).set(id, classification) };
        }
        case 'removeclassificationevent': {
            const classifications = new Map(graph.classifications);
            return classifications.delete(action.id) ? { ...graph, classifications } : graph;
        }
        case 'moveBranch': {
            const moved = graph.causes.get(action.id);
            if (!moved) return graph;
            const dx = action.x - moved.x, dy = action.y - moved.y;
            return changeBranch(graph, action.id, cause => ({ ...cause, x: cause.x + dx, y: cause.y + dy }));
        }
        case 'roundBranch':
            return changeBranch(graph, action.id, cause => ({ ...cause, x: Math.round(cause.x), y: Math.round(cause.y) }));
        default:
            // A newer server may send changes that this page does not know
            return graph;
    }
}

/** The cause and everything under it. */
export function branch(graph: CaseGraph, id: string): Cause[] {
    const children = new Map<string, Cause[]>();
    for (const cause of graph.causes.values()) {
        const siblings = children.get(cause.parentId);
        if (siblings) siblings.push(cause);
        else children.set(cause.parentId, [cause]);
    }
    const root = graph.causes.get(id);
    const found = new Set(root && [root]);
    // A set also visits what is added to it meanwhile
    for (const cause of found) children.get(cause.id)?.forEach(child => found.add(child));
    return [...found];
}

/** A cause whose relation to its parent is gone belongs to the next of its consequences, as on the server. */
function withParents(graph: CaseGraph): CaseGraph {
    return [...graph.causes.values()]
        .filter(({ id, parentId }) => id !== graph.rootId && !graph.relations.has(pairKey(id, parentId)))
        .reduce((after, { id }) => {
            const next = [...graph.relations.values()].find(({ from }) => from === id);
            return changeCause(after, id, { parentId: next?.to ?? '' });
        }, graph);
}

function toPairs(pairs: number[][]): ClassificationPair[] {
    return pairs.map(([parentId, childId]) => ({ parentId: parentId!, childId: childId! }));
}

function withCause(graph: CaseGraph, cause: Cause): CaseGraph {
    return { ...graph, causes: new Map(graph.causes).set(cause.id, cause) };
}

function changeCause(graph: CaseGraph, id: string, changes: Partial<Cause>): CaseGraph {
    const cause = graph.causes.get(id);
    // My own moves and likes come back as events, which change nothing any more
    const isNew = cause && (Object.keys(changes) as (keyof Cause)[]).some(key => cause[key] !== changes[key]);
    return isNew ? withCause(graph, { ...cause, ...changes }) : graph;
}

function changeBranch(graph: CaseGraph, id: string, change: (cause: Cause) => Cause): CaseGraph {
    const causes = new Map(graph.causes);
    branch(graph, id).forEach(cause => causes.set(cause.id, change(cause)));
    return { ...graph, causes };
}
