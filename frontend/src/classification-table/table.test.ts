import { expect, test } from 'vitest';
import type { ClassificationTableData } from '../api/models';
import { percentText, slicePath, slices } from './table';

const cell = (percentOfCauses: number, percentOfProposedCauses = 0) => ({ percentOfCauses, percentOfProposedCauses, percentOfCorrectionCauses: 0 });
const data: ClassificationTableData = {
    rowNames: ['Testing', 'Planning', 'Deployment', 'Total'],
    colNames: ['Methods', 'Tools', 'Total'],
    table: [
        [cell(50, 10), cell(0), cell(50, 10)],
        [cell(0), cell(0), cell(0)],
        [cell(20), cell(30, 30), cell(50, 30)],
        [cell(70, 10), cell(30, 30), cell(100, 40)],
    ],
};

test('percentages have one decimal at most', () => {
    expect([33.333, 50, 0.04, 0].map(percentText)).toEqual(['33.3 %', '50 %', '-', '-']);
});

test('the slices are the totals without empty ones, as shares of the pie', () => {
    expect(slices(data, 'row', 'percentOfCauses')).toEqual([{ name: 'Testing', index: 0, percent: 50 }, { name: 'Deployment', index: 2, percent: 50 }]);
    expect(slices(data, 'column', 'percentOfProposedCauses')).toEqual([{ name: 'Methods', index: 0, percent: 25 }, { name: 'Tools', index: 1, percent: 75 }]);
    expect(slices(data, 'row', 'percentOfCorrectionCauses')).toEqual([]);
});

test('a slice goes clockwise from the top, and can be the whole pie', () => {
    expect(slicePath(0, 0.25, 10)).toBe('M 0 0 L 0.00 -10.00 A 10 10 0 0 1 10.00 0.00 Z');
    expect(slicePath(0.25, 1, 10)).toBe('M 0 0 L 10.00 0.00 A 10 10 0 1 1 -0.00 -10.00 Z');
    expect(slicePath(0, 1, 10).match(/A/g)).toHaveLength(2);
});
