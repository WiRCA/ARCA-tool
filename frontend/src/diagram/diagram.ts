import type { ClassificationRelationMapData, RelationData } from '../api/models';
import type { Point } from '../shared/arrow';

/** How the relations are drawn, and how many per cent of the weakest are hidden. */
export interface Options {
    weight: boolean;
    color: boolean;
    glow: boolean;
    hideNodes: number;
    hideRelations: number;
}

export const ALL_SHOWN: Options = { weight: true, color: true, glow: true, hideNodes: 0, hideRelations: 0 };

export const ROOT = '0';

/** The problem, a process area, or a cause class beside a process area whose relation has been opened. */
export interface DiagramNode {
    id: string;
    kind: 'root' | 'area' | 'class';
    label: string;
    /** The whole name, if the label is an abbreviation. */
    title?: string;
    /** Of a cause class. */
    areaId?: string;
}

export interface DiagramLine {
    key: string;
    kind: 'root' | 'areas' | 'classes';
    from: string;
    to: string;
    color: string;
    width: number;
    glow: number;
}

export interface Diagram {
    nodes: DiagramNode[];
    lines: DiagramLine[];
}

/** Keys of the relations between process areas that are shown as relations between their cause classes. */
export type Opened = ReadonlySet<string>;

const CLASS_STEP = 22;
const CLASS_DISTANCE = 24;
const RADIUS = 200;

/** The same for both directions. */
export function relationKey(first: string, second: string): string {
    return Number(first) <= Number(second) ? `${first}-${second}` : `${second}-${first}`;
}

const areaOf = (classNodeId: string) => classNodeId.split(':')[0]!;

/** The relation between process areas that a line between cause classes is a part of. */
export function areaRelation({ from, to }: DiagramLine): string {
    return relationKey(areaOf(from), areaOf(to));
}

export function colorOf(likes: number): string {
    if (likes > 15) return '#FF0000';
    if (likes > 9) return '#FF3399';
    if (likes > 5) return '#FF66FF';
    if (likes > 2) return '#CCCCFF';
    return likes > 0 ? '#6666FF' : '#000099';
}

export function glowOf(corrections: number): number {
    if (corrections > 15) return 25;
    if (corrections > 9) return 20;
    if (corrections > 5) return 15;
    if (corrections > 2) return 10;
    return corrections > 0 ? 5 : 0;
}

/** What is shown of the data. */
export function drawDiagram(data: ClassificationRelationMapData, rootName: string, options: Options, opened: Opened): Diagram {
    const { simpleRelations, pairRelations, rootRelations } = data.map;
    const relations = Object.entries(simpleRelations).flatMap(([first, others]) =>
        Object.entries(others).map(([second, relation]) => ({ first, second, relation })));
    const roots = Object.entries(rootRelations);

    const areaIds = [...new Set([...relations.flatMap(({ first, second }) => [first, second]), ...roots.map(([id]) => id)])]
        .sort((a, b) => Number(a) - Number(b));
    const relevance = (id: string) => data.classifications[id]!.relevance;
    // A little over the largest, so that nothing is left at 100 %
    const least = (values: number[], percent: number) => percent / 100 * (Math.max(0, ...values) + 0.01);
    const leastRelevance = least(areaIds.map(relevance), options.hideNodes);
    const leastStrength = least([...relations.map(({ relation }) => relation), ...roots.map(([, relation]) => relation)]
        .map(({ strength }) => strength), options.hideRelations);
    const shown = new Set(areaIds.filter(id => relevance(id) >= leastRelevance));

    const look = ({ strength, likes, corrections }: RelationData) => ({
        color: options.color ? colorOf(likes) : '#0000aa',
        width: options.weight ? 1 + Math.log2(strength) : 1,
        glow: options.glow ? glowOf(corrections) : 0,
    });

    const classes = new Map<string, DiagramNode>();
    const addClass = (id: string) => {
        const [areaId, classId] = id.split(':') as [string, string];
        const { title, abbreviation } = data.classifications[classId]!;
        classes.set(id, { id, kind: 'class', label: abbreviation || title.slice(0, 2), title, areaId });
    };

    // The lines to the problem are under the others
    const lines: DiagramLine[] = roots
        .filter(([id, { strength }]) => shown.has(id) && strength >= leastStrength)
        .map(([id, relation]) => ({ key: `${id}-${ROOT}`, kind: 'root', from: id, to: ROOT, ...look(relation), glow: 0 }));
    for (const { first, second, relation } of relations) {
        if (!shown.has(first) || !shown.has(second) || relation.strength < leastStrength) continue;
        const key = relationKey(first, second);
        if (!opened.has(key)) {
            lines.push({ key, kind: 'areas', from: first, to: second, ...look(relation), ...(first === second && { glow: 0 }) });
            continue;
        }
        for (const [from, others] of pairRelations.flatMap(it => Object.entries(it))) {
            for (const to of Object.keys(others)) {
                if (relationKey(areaOf(from), areaOf(to)) !== key) continue;
                [from, to].forEach(addClass);
                lines.push({ key: `${from}-${to}`, kind: 'classes', from, to, ...look(relation) });
            }
        }
    }
    return {
        nodes: [
            { id: ROOT, kind: 'root', label: rootName },
            ...[...shown].map((id): DiagramNode => ({ id, kind: 'area', label: data.classifications[id]!.title })),
            ...classes.values(),
        ],
        lines,
    };
}

/**
 * Where the nodes are: the process areas in a circle around the problem, except those in `moved`, and the cause classes
 * in a row over or under their process area, on the side of the other end of their relation.
 */
export function placeNodes({ nodes, lines }: Diagram, moved: ReadonlyMap<string, Point>): Map<string, Point> {
    const places = new Map<string, Point>([[ROOT, moved.get(ROOT) ?? { x: 0, y: 0 }]]);
    const areas = nodes.filter(({ kind }) => kind === 'area');
    areas.forEach(({ id }, i) => {
        const angle = (i + 1) * 2 * Math.PI / areas.length;
        places.set(id, moved.get(id) ?? { x: RADIUS * Math.cos(angle), y: RADIUS * Math.sin(angle) });
    });
    for (const { id: areaId } of areas) {
        const row = nodes.filter(node => node.areaId === areaId), area = places.get(areaId)!;
        row.forEach(({ id }, i) => {
            const line = lines.findLast(({ from, to }) => from === id || to === id)!;
            const other = places.get(areaOf(line.from === id ? line.to : line.from))!;
            places.set(id, {
                x: area.x + (i - (row.length - 1) / 2) * CLASS_STEP,
                y: area.y + (other.y < area.y ? -CLASS_DISTANCE : CLASS_DISTANCE),
            });
        });
    }
    return places;
}

/** The names of the causes behind a line from or between process areas. */
export function relatedCauses(data: ClassificationRelationMapData, { kind, from, to }: DiagramLine): string[] {
    const causes = data.classifications[from]!.causeNames;
    const names = Object.values(causes).flatMap(({ name, neighbourCauseIds }) => {
        if (kind === 'root') return Object.values(neighbourCauseIds).some(({ isProblem }) => isProblem) ? [name] : [];
        const others = data.classifications[to]!.causeNames;
        const related = Object.keys(neighbourCauseIds).flatMap(id => others[id]?.name ?? []);
        return related.length > 0 ? [name, ...related] : [];
    });
    return [...new Set(names)];
}
