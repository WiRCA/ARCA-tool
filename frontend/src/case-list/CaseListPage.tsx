import { useState } from 'react';
import { message } from '../shared/messages';
import { Pagination, SortHeader, sorted, usePages, type Sort } from '../shared/table';
import { ShareDialog } from './ShareDialog';

const CASES_PER_PAGE = 10;

interface ListedDate {
    iso: string;
    text: string;
}

export interface ListedCase {
    id: number;
    urlHash: string;
    name: string;
    description: string;
    ownerName: string;
    mine: boolean;
    updated: ListedDate;
    created: ListedDate;
}

/** See UserController/index.html. */
export interface PageData {
    cases: ListedCase[];
    /** Of the user. */
    email: string;
    urls: { api: string; cases: string };
}

type Column = 'name' | 'updated' | 'created' | 'ownerName';

function valueOf(row: ListedCase, column: Column): string | number {
    return column === 'updated' || column === 'created' ? Date.parse(row[column].iso) : row[column];
}

export function CaseListPage({ page: { cases, email, urls } }: { page: PageData }) {
    const [sort, setSort] = useState<Sort<Column>>({ column: 'updated', descending: true });
    const [shared, setShared] = useState<ListedCase | null>(null);
    const { page, count, setPage, start, shown } = usePages(sorted(cases, sort, valueOf), CASES_PER_PAGE);
    if (cases.length === 0) return <p>{message('user.noRCACases')}</p>;

    const onSort = (sort: Sort<Column>) => {
        setSort(sort);
        setPage(1);
    };
    return (
        <>
            <Pagination id="pager" page={page} count={count} onChange={setPage} text={`${start + 1} - ${start + shown.length} / ${cases.length}`} />
            <table id="casesTable" className="table zebra-striped condensed-table">
                <thead>
                    <tr>
                        <SortHeader column="name" label={message('user.table.title.caseName')} sort={sort} onSort={onSort} />
                        <SortHeader column="updated" label={message('user.table.title.modified')} sort={sort} onSort={onSort} />
                        <SortHeader column="created" label={message('user.table.title.created')} sort={sort} onSort={onSort} />
                        <SortHeader column="ownerName" label={message('user.table.title.owner')} sort={sort} onSort={onSort} />
                        <th scope="col">{message('user.table.title.actions')}</th>
                    </tr>
                </thead>
                <tbody>
                    {shown.map(row => {
                        const url = `${urls.cases}/${row.urlHash}`;
                        return (
                            <tr key={row.id}>
                                <td><a className="ellipsis caseTitle" id={`show-rcacase-${row.id}-link`} href={url} title={row.description}>{row.name}</a></td>
                                <td>{row.updated.text}</td>
                                <td>{row.created.text}</td>
                                <td>{row.ownerName}</td>
                                <td className="actions">
                                    {row.mine && (
                                        <button type="button" id={`rcacase-share-${row.id}`} className="btn small primary" onClick={() => setShared(row)}>
                                            {message('rcacase.share')}
                                        </button>
                                    )}{' '}
                                    <a className="btn small" href={`${url}/edit`}>{message('editRCA.link')}</a>{' '}
                                    <a className="btn small" href={`${url}/export.csv`}>{message('rcaCase.csv.exportCSV')}</a>
                                </td>
                            </tr>
                        );
                    })}
                </tbody>
            </table>
            {shared && <ShareDialog caseUrl={`${urls.api}/cases/${shared.urlHash}`} email={email} onClose={() => setShared(null)} />}
        </>
    );
}
