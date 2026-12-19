import { describe, expect, test } from 'vitest';
import { arrowHead, meetBox } from './arrow';

const box = { width: 100, height: 40 };

describe('an arrow ends at the edge of the box', () => {
    test.each([
        ['from the right', { x: 200, y: 0 }, { x: 50, y: 0 }],
        ['from the left', { x: -200, y: 0 }, { x: -50, y: 0 }],
        ['from below', { x: 0, y: 200 }, { x: 0, y: 20 }],
        ['through a corner', { x: 500, y: 200 }, { x: 50, y: 20 }],
        ['through the top', { x: 100, y: -200 }, { x: 10, y: -20 }],
    ])('%s', (_, from, edge) => {
        expect(meetBox(from, { x: 0, y: 0 }, box)).toEqual(edge);
    });

    test('or in the middle, if the other cause is on top of it', () => {
        expect(meetBox({ x: 10, y: 5 }, { x: 0, y: 0 }, box)).toEqual({ x: 0, y: 0 });
        expect(meetBox({ x: 0, y: 0 }, { x: 0, y: 0 }, box)).toEqual({ x: 0, y: 0 });
    });
});

test('the arrow head points at its end', () => {
    expect(arrowHead({ x: 0, y: 0 }, { x: 100, y: 0 }, 10)).toEqual([{ x: 90, y: 5 }, { x: 90, y: -5 }, { x: 100, y: 0 }]);
    expect(arrowHead({ x: 5, y: 5 }, { x: 5, y: 5 }, 10).flatMap(({ x, y }) => [x, y]).every(Number.isFinite)).toBe(true);
});
