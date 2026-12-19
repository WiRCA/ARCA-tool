import { Fragment, useState } from 'react';
import type { CauseStatus, CorrectionStatus, LikeState, MonitoredCause, MonitoredCorrection } from '../api/models';
import { apiRequest } from '../shared/api';
import { useChanges } from '../shared/Changes';
import { message, type MessageKey } from '../shared/messages';
import { Pagination, SortHeader, sorted, usePages, type Sort } from '../shared/table';
import { CAUSE_STATUSES, CORRECTION_STATUSES } from './filter';

const ROWS_PER_PAGE = 10;

type Kind = 'cause' | 'correction';
type Column = 'corrections' | 'name' | 'case' | 'status' | 'score';

interface Props {
    /** Null if causes are not shown. Then there is a row for each corrective action. */
    causes: MonitoredCause[] | null;
    corrections: MonitoredCorrection[] | null;
    api: string;
    csv: string;
    loggedIn: boolean;
}

const STATUSES: Record<Kind, Record<string, MessageKey>> = { cause: CAUSE_STATUSES, correction: CORRECTION_STATUSES };

export function Results(props: Props) {
    const { api, csv, loggedIn } = props;
    const kind: Kind = props.causes ? 'cause' : 'correction';
    const initialSort: Sort<Column> = { column: 'score', descending: true };
    const valueOf = (row: MonitoredCause | MonitoredCorrection, column: Column) => {
        switch (column) {
            case 'corrections': return 'correctionCount' in row ? row.correctionCount : 0;
            case 'name': return row.name;
            case 'case': return row.caseName;
            case 'status': return message(STATUSES[kind][row.status]!);
            case 'score': return row.likeCount;
        }
    };
    const [sort, setSort] = useState(initialSort);
    // Kept in their order, so that a row does not jump away when it is liked
    const [rows, setRows] = useState<(MonitoredCause | MonitoredCorrection)[]>(() => sorted(props.causes ?? props.corrections ?? [], initialSort, valueOf));
    const [corrections, setCorrections] = useState(props.corrections ?? []);
    const [open, setOpen] = useState<ReadonlySet<number>>(new Set());
    const pages = usePages(rows, ROWS_PER_PAGE);

    if (rows.length === 0 && corrections.length === 0) {
        return <div className="alert-message warning"><p>{message('monitoring.noMatchingItemsFound')}</p></div>;
    }

    const changeCause = (id: number, change: Partial<MonitoredCause>) =>
        setRows(rows => rows.map(row => row.id === id ? { ...row, ...change } as MonitoredCause : row));
    const changeCorrection = (id: number, change: Partial<MonitoredCorrection>) => {
        const changed = (row: MonitoredCorrection) => row.id === id ? { ...row, ...change } : row;
        if (kind === 'correction') setRows(rows => (rows as MonitoredCorrection[]).map(changed));
        else setCorrections(corrections => corrections.map(changed));
    };
    const header = (column: Column, label: MessageKey) => (
        <SortHeader
            column={column} label={message(label)} sort={sort}
            onSort={sort => {
                setSort(sort);
                setRows(sorted(rows, sort, valueOf));
                pages.setPage(1);
            }}
        />
    );
    const withCorrections = kind === 'cause' && props.corrections !== null;
    const shared = { api, loggedIn };

    return (
        <>
            <a id="export-csv-link" className="btn primary" href={csv}>{message('monitoring.csv.exportCSV')}</a>
            <Pagination
                id={`pagination-${kind}s`} page={pages.page} count={pages.count}
                onChange={page => {
                    pages.setPage(page);
                    setOpen(new Set());
                }}
            />
            <table className="condensed-table bordered-table" id="cause-table">
                <thead>
                    <tr>
                        {withCorrections && header('corrections', 'monitoring.numberOfCorrections')}
                        {header('name', kind === 'cause' ? 'monitoring.causeName' : 'monitoring.correctionNameAndDescription')}
                        {header('case', 'monitoring.relatedCase')}
                        {header('status', 'monitoring.status')}
                        {header('score', 'monitoring.score')}
                        {loggedIn && <th scope="col">{message('monitoring.commands')}</th>}
                    </tr>
                </thead>
                <tbody>
                    {pages.shown.map(row => {
                        if (!('correctionCount' in row)) {
                            return (
                                <tr key={row.id} id={`correction-${row.id}`}>
                                    <td><Description correction={row} /></td>
                                    <td>{row.caseName}</td>
                                    <StatusAndLikes {...shared} kind="correction" row={row} onChange={change => changeCorrection(row.id, change as Partial<MonitoredCorrection>)} />
                                </tr>
                            );
                        }
                        const isOpen = open.has(row.id);
                        return (
                            <Fragment key={row.id}>
                                <tr id={`cause-${row.id}`}>
                                    {withCorrections && (
                                        <td className="toggleCorrections">
                                            <button
                                                type="button" aria-expanded={isOpen} aria-label={`${message('monitoring.numberOfCorrections')}: ${row.correctionCount}`}
                                                disabled={row.correctionCount === 0}
                                                onClick={() => setOpen(isOpen ? new Set([...open].filter(id => id !== row.id)) : new Set([...open, row.id]))}
                                            >
                                                {row.correctionCount}
                                            </button>
                                        </td>
                                    )}
                                    <td>{row.name}</td>
                                    <td>{row.caseName}</td>
                                    <StatusAndLikes {...shared} kind="cause" row={row} onChange={change => changeCause(row.id, change as Partial<MonitoredCause>)} />
                                </tr>
                                {isOpen && corrections.filter(({ causeId }) => causeId === row.id).map(correction => (
                                    <tr key={correction.id} id={`correction-${correction.id}`}>
                                        <td colSpan={3}><Description correction={correction} /></td>
                                        <StatusAndLikes {...shared} kind="correction" row={correction} onChange={change => changeCorrection(correction.id, change as Partial<MonitoredCorrection>)} />
                                    </tr>
                                ))}
                            </Fragment>
                        );
                    })}
                </tbody>
            </table>
        </>
    );
}

function Description({ correction: { name, description } }: { correction: MonitoredCorrection }) {
    return <dl><dt>{name}</dt><dd>{description}</dd></dl>;
}

interface StatusAndLikesProps {
    kind: Kind;
    row: { id: number; name: string; status: CauseStatus | CorrectionStatus; likeCount: number; hasLiked: boolean; isOwner: boolean };
    api: string;
    loggedIn: boolean;
    onChange: (change: { status: string } | { likeCount: number; hasLiked: boolean }) => void;
}

/** The last cells of a row. They are the same for a cause and a corrective action. */
function StatusAndLikes({ kind, row: { id, name, status, likeCount, hasLiked, isOwner }, api, loggedIn, onChange }: StatusAndLikesProps) {
    const { save } = useChanges();
    const url = `${api}/${kind}s/${id}`, statuses = STATUSES[kind];
    const like = (method: 'PUT' | 'DELETE') =>
        void save(apiRequest<LikeState>(method, `${url}/like`), ({ count, hasLiked }) => onChange({ likeCount: count, hasLiked }));
    return (
        <>
            <td className={`${kind}-status`}>
                {!isOwner ? message(statuses[status]!) : (
                    <select
                        value={status} aria-label={`${message('monitoring.status')}: ${name}`}
                        onChange={event => {
                            const status = event.target.value;
                            void save(apiRequest('PUT', `${url}/status`, { status }), () => onChange({ status }));
                        }}
                    >
                        {Object.entries(statuses).map(([value, label]) => <option key={value} value={value}>{message(label)}</option>)}
                    </select>
                )}
            </td>
            <td id={`${kind}-${id}-likes`}>{likeCount}</td>
            {loggedIn && (
                <td className="likes">
                    {/* The owner may like many times */}
                    {(!hasLiked || isOwner) && <button type="button" className="btn success like" aria-label={`+1: ${name}`} onClick={() => like('PUT')}>+1</button>}
                    {hasLiked && <button type="button" className="btn danger like" aria-label={`-1: ${name}`} onClick={() => like('DELETE')}>-1</button>}
                </td>
            )}
        </>
    );
}
