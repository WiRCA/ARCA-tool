import type { ClassificationTableCell, ClassificationTableData } from '../api/models';

export type Share = keyof ClassificationTableCell;

/** In the order of the columns, with the id of the checkbox that shows them. */
export const SHARES = [
    { share: 'percentOfCauses', id: 'all' },
    { share: 'percentOfProposedCauses', id: 'liked' },
    { share: 'percentOfCorrectionCauses', id: 'corrections' },
] as const satisfies { share: Share; id: string }[];

/** With one decimal at most, or a line if there is nothing. */
export function percentText(percent: number): string {
    const rounded = Math.round(percent * 10) / 10;
    return rounded === 0 ? '-' : `${rounded} %`;
}

export interface Slice {
    name: string;
    /** The place of the classification in the table, so that it has the same color in every chart. */
    index: number;
    /** Of the whole pie. */
    percent: number;
}

/** The totals of the rows or the columns, which are in the last column and the last row. */
export function slices({ rowNames, colNames, table }: ClassificationTableData, by: 'row' | 'column', share: Share): Slice[] {
    const values = by === 'row'
        ? rowNames.slice(0, -1).map((name, i) => ({ name, value: table[i]!.at(-1)![share] }))
        : colNames.slice(0, -1).map((name, i) => ({ name, value: table.at(-1)![i]![share] }));
    const sum = values.reduce((sum, { value }) => sum + value, 0);
    return values.map(({ name, value }, index) => ({ name, index, percent: sum === 0 ? 0 : value / sum * 100 })).filter(({ percent }) => percent > 0);
}

/** The outline of a slice of a pie with the given radius in 0, 0. The places are from 0 to 1, clockwise from the top. */
export function slicePath(start: number, end: number, radius: number): string {
    const at = (place: number) => {
        const angle = (place - 0.25) * 2 * Math.PI;
        return `${(radius * Math.cos(angle)).toFixed(2)} ${(radius * Math.sin(angle)).toFixed(2)}`;
    };
    const arc = (from: number, to: number) => `A ${radius} ${radius} 0 ${to - from > 0.5 ? 1 : 0} 1 ${at(to)}`;
    // An arc cannot go all the way around
    if (end - start > 0.9999) return `M ${at(0)} ${arc(0, 0.5)} ${arc(0.5, 1)} Z`;
    return `M 0 0 L ${at(start)} ${arc(start, end)} Z`;
}
