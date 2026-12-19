import { describe, expect, test } from 'vitest';
import type { CaseChange } from '../api/models';
import { branch, readGraph, update, type CaseGraph } from './graph';
import type { PageCause } from './page';

function cause(id: string, parent: string, x: number | '', y: number | '', adjacencies: PageCause['adjacencies'] = []): PageCause {
    return {
        id,
        name: `Cause ${id}`,
        data: {
            hasCorrections: false, parent, creatorId: '7', xCoordinate: x, yCoordinate: y, likeCount: 0, hasUserLiked: false,
            classifications: [],
        },
        adjacencies,
    };
}

/** 1 is the root, 2 and 3 are under it and 4 is under 2. 4 also causes 3, and the root causes 4. */
const graph = readGraph({
    rootNodeId: 1,
    graphJson: [
        cause('1', '', '', '', [{ nodeTo: '2' }, { nodeTo: '3' }, { nodeTo: '4', data: {} }]),
        cause('2', '1', 100, 50, [{ nodeTo: '4' }]),
        cause('3', '1', -100, 50, [{ nodeTo: '4' }]),
        cause('4', '2', 200, 150),
    ],
    classifications: { 10: { id: 10, title: 'Testing', dimension: 'PROCESS_AREA', abbreviation: 'Te', explanation: '' } },
});

const lines = (of: CaseGraph) => [...of.relations.values()].map(({ from, to }) => `${from}>${to}`).sort();
const place = (of: CaseGraph, id: string) => [of.causes.get(id)!.x, of.causes.get(id)!.y];
const added: CaseChange = {
    type: 'addcauseevent', text: 'New <b>', causeFrom: '2', causeTo: '5', creatorId: '7',
    x: '10', y: '100', absoluteX: '110', absoluteY: '150', classify: false,
};

test('the root is in the middle and lines point from a cause to its consequence', () => {
    expect(place(graph, '1')).toEqual([0, 0]);
    expect(lines(graph)).toEqual(['1>4', '2>1', '3>1', '4>2', '4>3']);
});

describe('changes by anyone', () => {
    test('a new cause is placed in relation to its parent', () => {
        const after = update(graph, added);
        expect(after.causes.get('5')).toMatchObject({ name: 'New <b>', parentId: '2', creatorId: '7', likes: 0 });
        expect(place(after, '5')).toEqual([110, 150]);
        expect(lines(after)).toContain('5>2');
    });

    test('a cause that the page already has is not added again', () => {
        const after = update(update(graph, added), { type: 'causeRenameEvent', causeId: '5', newName: 'Renamed' });
        expect(update(after, added)).toBe(after);
    });

    test('renaming, moving, likes and corrections change only their cause', () => {
        const changes: CaseChange[] = [
            { type: 'causeRenameEvent', causeId: '2', newName: 'Renamed' },
            { type: 'nodemovedevent', causeId: '2', x: '-5', y: '6' },
            { type: 'amountOfLikesEvent', causeId: '2', amountOfLikes: '3' },
            { type: 'addcorrectionevent', correctionTo: '2', name: 'Automate', description: 'All' },
        ];
        const after = changes.reduce(update, graph);
        expect(after.causes.get('2')).toMatchObject({ name: 'Renamed', x: -5, y: 6, likes: 3, corrected: true });
        expect(after.causes.get('4')).toBe(graph.causes.get('4'));
        expect(graph.causes.get('2')!.name).toBe('Cause 2');
    });

    test('a deleted cause takes its lines with it but not its subcauses', () => {
        const after = update(graph, { type: 'deletecauseevent', causeId: '2', text: 'Cause 2' });
        expect([...after.causes.keys()]).toEqual(['1', '3', '4']);
        expect(lines(after)).toEqual(['1>4', '3>1', '4>3']);
        // 4 goes on under the cause that it also causes
        expect(after.causes.get('4')!.parentId).toBe('3');
    });

    test('a relation is drawn once and can be deleted from either end', () => {
        const related = update(graph, { type: 'addrelationevent', causeFrom: '2', causeTo: '3' });
        expect(lines(related)).toContain('2>3');
        expect(update(related, { type: 'addrelationevent', causeFrom: '3', causeTo: '2' })).toBe(related);
        expect(lines(update(related, { type: 'deleterelationevent', causeId: 3, toId: 2 }))).toEqual(lines(graph));
    });

    test('a cause without its relation to the parent no longer moves with it, until it is related again', () => {
        const alone = update(graph, { type: 'deleterelationevent', causeId: 2, toId: 1 });
        expect(branch(alone, '1').map(it => it.id)).toEqual(['1', '3']);
        const under3 = update(alone, { type: 'addrelationevent', causeFrom: '2', causeTo: '3' });
        expect(branch(under3, '1').map(it => it.id)).toEqual(['1', '3', '2', '4']);
    });

    test('classifications are added, changed and deleted', () => {
        const texts = { abbreviation: '', explanation: '' };
        const two = update(graph, { type: 'addclassificationevent', id: 11, name: 'Tools', dimension: 'CAUSE_CLASS', ...texts });
        expect([...two.classifications.values()].map(it => it.title)).toEqual(['Testing', 'Tools']);
        const edited = update(two, { type: 'editclassificationevent', id: 10, name: 'Reviews', dimension: 'CAUSE_CLASS', ...texts });
        expect(edited.classifications.get(10)).toMatchObject({ title: 'Reviews', dimension: 'CAUSE_CLASS' });
        const removed = update(edited, { type: 'removeclassificationevent', id: 10, dimension: 'CAUSE_CLASS' });
        expect([...removed.classifications.keys()]).toEqual([11]);
    });

    test('a cause gets its classifications', () => {
        const after = update(graph, { type: 'causeclassificationevent', causeId: 2, classifications: [[10, 11]] });
        expect(after.causes.get('2')!.classifications).toEqual([{ parentId: 10, childId: 11 }]);
    });
});

test.each<CaseChange>([
    { ...added, causeFrom: '99' },
    { type: 'causeRenameEvent', causeId: '99', newName: 'x' },
    { type: 'nodemovedevent', causeId: '99', x: '1', y: '1' },
    { type: 'amountOfLikesEvent', causeId: '99', amountOfLikes: '1' },
    { type: 'deletecauseevent', causeId: '99', text: 'x' },
    { type: 'addcorrectionevent', correctionTo: '99', name: 'x', description: 'x' },
    { type: 'causeclassificationevent', causeId: 99, classifications: [] },
    { type: 'addrelationevent', causeFrom: '1', causeTo: '99' },
    { type: 'deleterelationevent', causeId: 1, toId: 99 },
    { type: 'editclassificationevent', id: 99, name: 'x', dimension: 'CAUSE_CLASS', abbreviation: '', explanation: '' },
    { type: 'removeclassificationevent', id: 99, dimension: 'CAUSE_CLASS' },
    { type: 'somethingnewevent' } as unknown as CaseChange,
])('$type of something that the page does not have changes nothing', change => {
    expect(update(graph, change)).toBe(graph);
});

describe('my own changes', () => {
    test('a moved cause takes its whole branch with it', () => {
        const after = update(graph, { type: 'moveBranch', id: '2', x: 110.4, y: 45.5 });
        expect([place(after, '2'), place(after, '3'), place(after, '4')]).toEqual([[110.4, 45.5], [-100, 50], [210.4, 145.5]]);
        expect(place(update(after, { type: 'roundBranch', id: '2' }), '4')).toEqual([210, 146]);
    });

    test('are not drawn again when they come back as events', () => {
        expect(update(graph, { type: 'nodemovedevent', causeId: '2', x: '100', y: '50' })).toBe(graph);
        expect(update(graph, { type: 'amountOfLikesEvent', causeId: '2', amountOfLikes: '0' })).toBe(graph);
    });

    test('liking tells also whether I have liked', () => {
        expect(update(graph, { type: 'liked', id: '2', likes: 1, likedByMe: true }).causes.get('2')).toMatchObject({ likes: 1, likedByMe: true });
    });
});

test('a branch is the cause and everything under it, also if the parents form a circle', () => {
    expect(branch(graph, '1').map(it => it.id)).toEqual(['1', '2', '3', '4']);
    expect(branch(graph, '99')).toEqual([]);
    const circle = readGraph({ rootNodeId: 1, graphJson: [cause('1', '2', '', ''), cause('2', '1', 1, 1)], classifications: {} });
    expect(branch(circle, '1').map(it => it.id)).toEqual(['1', '2']);
});
