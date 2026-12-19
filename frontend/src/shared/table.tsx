import { useState } from 'react';
import { message } from './messages';

export interface Sort<Column extends string> {
    column: Column;
    descending: boolean;
}

interface SortHeaderProps<Column extends string> {
    column: Column;
    label: string;
    sort: Sort<Column>;
    onSort: (sort: Sort<Column>) => void;
}

/** The heading of a column that the table can be sorted by. */
export function SortHeader<Column extends string>({ column, label, sort, onSort }: SortHeaderProps<Column>) {
    const sorted = sort.column === column;
    return (
        <th scope="col" className="sortable" aria-sort={!sorted ? undefined : sort.descending ? 'descending' : 'ascending'}>
            <button type="button" onClick={() => onSort({ column, descending: sorted && !sort.descending })}>{label}</button>
        </th>
    );
}

/** Sorts by what `valueOf` gives. Rows with the same value keep their order. */
export function sorted<Row, Column extends string>(rows: readonly Row[], { column, descending }: Sort<Column>, valueOf: (row: Row, column: Column) => string | number): Row[] {
    const compare = (a: string | number, b: string | number) =>
        typeof a === 'number' && typeof b === 'number' ? a - b : String(a).localeCompare(String(b), undefined, { numeric: true });
    return rows.toSorted((a, b) => compare(valueOf(a, column), valueOf(b, column)) * (descending ? -1 : 1));
}

/** Divides rows into pages. The page stays within them when there are fewer rows. */
export function usePages<Row>(rows: readonly Row[], size: number) {
    const [chosen, setPage] = useState(1);
    const count = Math.max(1, Math.ceil(rows.length / size)), page = Math.min(chosen, count), start = (page - 1) * size;
    return { page, count, setPage, start, shown: rows.slice(start, start + size) };
}

interface PaginationProps {
    id: string;
    page: number;
    count: number;
    onChange: (page: number) => void;
    /** In place of the numbers of the pages. */
    text?: string;
}

/** Nothing if there is only one page. */
export function Pagination({ id, page, count, onChange, text }: PaginationProps) {
    if (count === 1) return null;
    const step = (className: string, label: string, to: number) => {
        const disabled = to < 1 || to > count;
        return <li className={disabled ? `${className} disabled` : className}><button type="button" disabled={disabled} onClick={() => onChange(to)}>{label}</button></li>;
    };
    return (
        <nav className="center pagination" id={id}>
            <ul>
                {step('prev', `← ${message('button.prev')}`, page - 1)}
                {text !== undefined
                    ? <li><span className="pagedisplay">{text}</span></li>
                    : Array.from({ length: count }, (_, i) => i + 1).map(number => (
                        <li key={number} className={number === page ? 'active' : undefined}>
                            <button type="button" aria-current={number === page ? 'page' : undefined} onClick={() => onChange(number)}>{number}</button>
                        </li>
                    ))}
                {step('next', `${message('button.next')} →`, page + 1)}
            </ul>
        </nav>
    );
}
