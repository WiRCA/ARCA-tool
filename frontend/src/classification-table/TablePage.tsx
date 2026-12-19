import { useState } from 'react';
import type { ClassificationTableData } from '../api/models';
import { message } from '../shared/messages';
import { PageLinks, type CaseUrls } from '../shared/PageLinks';
import { ClassificationTable, SHARE_TEXTS } from './ClassificationTable';
import { SHARES, type Share } from './table';

/** See ClassificationTableController/index.html. */
export interface PageData {
    classificationTable: ClassificationTableData;
    urls: CaseUrls;
}

export function TablePage({ page: { classificationTable, urls } }: { page: PageData }) {
    const [shown, setShown] = useState<ReadonlySet<Share>>(new Set(SHARES.map(({ share }) => share)));
    return (
        <>
            <PageLinks urls={urls} current="table" />
            <div id="classificationTableView">
                <h2 id="classificationTableHeader">{message('classificationTablePage.title')}</h2>
                <div id="classificationCheckbox">
                    {SHARES.map(({ share, id }) => (
                        <label key={id} className="checkbox">
                            <input
                                id={id} type="checkbox" checked={shown.has(share)}
                                onChange={event => setShown(new Set(event.target.checked ? [...shown, share] : [...shown].filter(it => it !== share)))}
                            />{' '}
                            {message(SHARE_TEXTS[share].name)}
                        </label>
                    ))}
                </div>
                <ClassificationTable data={classificationTable} shown={shown} />
            </div>
        </>
    );
}
