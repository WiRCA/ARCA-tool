import { describe, expect, test } from 'vitest';
import type { ClassificationRelationMapData, DiagramClassification, RelationData } from '../api/models';
import { ALL_SHOWN, drawDiagram, placeNodes, relatedCauses, relationKey, type Diagram } from './diagram';

const relation = (strength: number, likes = 0, corrections = 0): RelationData => ({ strength, likes, corrections, name: '' });

function classification(id: number, title: string, relevance: number, causeNames: DiagramClassification['causeNames'] = {}): DiagramClassification {
    return { id, title, relevance, causeNames, abbreviation: '', explanation: '', dimension: 'PROCESS_AREA' };
}

const cause = (name: string, ...neighbours: string[]) => ({
    name, neighbourCauseIds: Object.fromEntries(neighbours.map(id => [id, { name: `Cause ${id}`, isProblem: id === '100' }])),
});

/** The areas 1, 2 and 3, of which 1 is related to the others and to itself, and the cause classes 8 and 9. */
const data: ClassificationRelationMapData = {
    map: {
        simpleRelations: { 1: { 1: relation(1), 2: relation(4, 3, 1), 3: relation(2) } },
        pairRelations: [{ '1:8': { '1:8': relation(1), '2:9': relation(3), '3:8': relation(2) } }, { '1:9': { '2:9': relation(1) } }],
        rootRelations: { 3: relation(8, 20, 20) },
    },
    classifications: {
        1: classification(1, 'Testing', 10, { 101: cause('Cause 101', '102', '100'), 103: cause('Cause 103', '100') }),
        2: classification(2, 'Deployment', 5, { 102: cause('Cause 102', '101', '100') }),
        3: classification(3, 'Planning', 1, { 104: cause('Cause 104', '100') }),
        8: { ...classification(8, 'Methods', 0), abbreviation: 'M' },
        9: classification(9, 'Tools', 0),
    },
};
const draw = (options = {}, opened: string[] = []) => drawDiagram(data, 'Late release', { ...ALL_SHOWN, ...options }, new Set(opened));
const labels = ({ nodes }: Diagram) => nodes.map(({ label }) => label);
const keys = ({ lines }: Diagram) => lines.map(({ key }) => key).sort();

describe('drawing', () => {
    test('shows the problem, the process areas and their relations', () => {
        expect(labels(draw())).toEqual(['Late release', 'Testing', 'Deployment', 'Planning']);
        expect(keys(draw())).toEqual(['1-1', '1-2', '1-3', '3-0']);
    });

    test('shows likes as colors, strength as width and corrections as glow, unless turned off', () => {
        const line = (options = {}) => draw(options).lines.find(({ key }) => key === '1-2')!;
        expect(line()).toMatchObject({ color: '#CCCCFF', width: 3, glow: 5 });
        expect(line({ color: false, weight: false, glow: false })).toMatchObject({ color: '#0000aa', width: 1, glow: 0 });
    });

    test('hides the least relevant areas and the weakest relations first, and everything at 100 %', () => {
        expect(labels(draw({ hideNodes: 20 }))).toEqual(['Late release', 'Testing', 'Deployment']);
        expect(keys(draw({ hideNodes: 20 }))).toEqual(['1-1', '1-2']);
        expect(keys(draw({ hideRelations: 50 }))).toEqual(['3-0']);
        expect(draw({ hideNodes: 100 })).toMatchObject({ nodes: [{ id: '0' }], lines: [] });
        expect(draw({ hideRelations: 100 }).lines).toEqual([]);
    });

    test('an opened relation is drawn between the cause classes of the areas', () => {
        const opened = draw({}, ['1-2']);
        expect(keys(opened)).toEqual(['1-1', '1-3', '1:8-2:9', '1:9-2:9', '3-0']);
        expect(opened.nodes.filter(({ kind }) => kind === 'class').map(({ id, label }) => `${id} ${label}`)).toEqual(['1:8 M', '2:9 To', '1:9 To']);
    });

    test('the key of a relation does not depend on its direction', () => {
        expect(relationKey('10', '9')).toBe('9-10');
        expect(relationKey('9', '10')).toBe('9-10');
    });
});

test('cause classes stay beside their area, on the side of the other one, when the area is moved', () => {
    const opened = draw({}, ['1-2']);
    const place = (y: number) => placeNodes(opened, new Map([['1', { x: 50, y: 0 }], ['2', { x: 0, y }]]));
    expect(place(100).get('1:8')).toEqual({ x: 39, y: 24 });
    expect(place(100).get('1:9')).toEqual({ x: 61, y: 24 });
    expect(place(-100).get('1:8')).toEqual({ x: 39, y: -24 });
    expect(place(100).get('2:9')).toEqual({ x: 0, y: 76 });
});

test('the causes of a relation are those that are related to each other', () => {
    const names = (key: string) => relatedCauses(data, draw().lines.find(line => line.key === key)!);
    expect(names('1-2')).toEqual(['Cause 101', 'Cause 102']);
    expect(names('1-3')).toEqual([]);
    expect(names('3-0')).toEqual(['Cause 104']);
});
