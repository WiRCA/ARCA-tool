import { useSyncExternalStore } from 'react';
import type { CaseChange } from '../api/models';
import type { Point, Size } from '../shared/arrow';
import { update, type Action, type CaseGraph } from './graph';

export interface PageState {
    graph: CaseGraph;
    /** How large the boxes of the causes are on the page, measured by React Flow. */
    sizes: ReadonlyMap<string, Size>;
    /** How far from their places the causes are that are moving there now. */
    offsets: ReadonlyMap<string, Point>;
}

const MOVE_MILLIS = 400;

/**
 * The state that changes while the page is open. It is outside React, so that events and dragging always build on the
 * newest state, also between two redraws.
 */
export class PageStore {
    private state: PageState;
    private readonly listeners = new Set<() => void>();
    private readonly moves = new Map<string, Point & { start: number }>();

    constructor(graph: CaseGraph) {
        this.state = { graph, sizes: new Map(), offsets: new Map() };
    }

    readonly get = (): PageState => this.state;

    readonly subscribe = (listener: () => void) => {
        this.listeners.add(listener);
        return () => {
            this.listeners.delete(listener);
        };
    };

    readonly dispatch = (action: Action): void => {
        this.set({ graph: update(this.state.graph, action) });
    };

    /** Like dispatch, but causes move smoothly to their new places, so that others see what happened. */
    readonly receive = (change: CaseChange): void => {
        const id = change.type === 'nodemovedevent' ? change.causeId : change.type === 'addcauseevent' ? change.causeTo : null;
        const start = id === null ? null : this.placeOf(id) ?? (change.type === 'addcauseevent' ? this.placeOf(change.causeFrom) : null);
        const before = this.state.graph;
        this.dispatch(change);
        const cause = id === null ? null : this.state.graph.causes.get(id);
        if (start && cause && this.state.graph !== before) this.move(cause.id, { x: start.x - cause.x, y: start.y - cause.y });
    };

    readonly measured = (sizes: { id: string; size: Size }[]): void => {
        const all = new Map(this.state.sizes);
        sizes.forEach(({ id, size }) => all.set(id, size));
        this.set({ sizes: all });
    };

    private placeOf(id: string): Point | null {
        const cause = this.state.graph.causes.get(id), offset = this.state.offsets.get(id);
        return cause ? { x: cause.x + (offset?.x ?? 0), y: cause.y + (offset?.y ?? 0) } : null;
    }

    private move(id: string, offset: Point) {
        if (Math.hypot(offset.x, offset.y) < 1 || matchMedia('(prefers-reduced-motion: reduce)').matches) return;
        const idle = this.moves.size === 0;
        this.moves.set(id, { ...offset, start: performance.now() });
        this.set({ offsets: new Map(this.state.offsets).set(id, offset) });
        if (idle) requestAnimationFrame(this.step);
    }

    private readonly step = () => {
        const now = performance.now(), offsets = new Map<string, Point>();
        for (const [id, { x, y, start }] of this.moves) {
            const left = 1 - Math.max(0, now - start) / MOVE_MILLIS;
            if (left <= 0) this.moves.delete(id);
            else offsets.set(id, { x: x * left ** 3, y: y * left ** 3 });
        }
        this.set({ offsets });
        if (this.moves.size > 0) requestAnimationFrame(this.step);
    };

    private set(changes: Partial<PageState>) {
        this.state = { ...this.state, ...changes };
        this.listeners.forEach(listener => listener());
    }
}

export function usePageState(store: PageStore): PageState {
    return useSyncExternalStore(store.subscribe, store.get);
}
