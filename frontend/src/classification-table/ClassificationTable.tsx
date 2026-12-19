import type { ClassificationTableData } from '../api/models';
import { message, type MessageKey } from '../shared/messages';
import { PieChart } from './PieChart';
import { percentText, SHARES, slices, type Share } from './table';

export const SHARE_TEXTS: Record<Share, { name: MessageKey; byRow: MessageKey; byColumn: MessageKey }> = {
    percentOfCauses: {
        name: 'classificationTablePage.causes',
        byRow: 'classificationTablePage.piechartforprocessareacauses', byColumn: 'classificationTablePage.piechartforcauseclasscauses',
    },
    percentOfProposedCauses: {
        name: 'classificationTablePage.liked',
        byRow: 'classificationTablePage.piechartforprocessarealiked', byColumn: 'classificationTablePage.piechartforcauseclassliked',
    },
    percentOfCorrectionCauses: {
        name: 'classificationTablePage.corrections',
        byRow: 'classificationTablePage.piechartforprocessareacorrections', byColumn: 'classificationTablePage.piechartforcauseclasscorrections',
    },
};

/** The shares of causes by process area and cause class, also as charts. Shown on its own page and in monitoring. */
export function ClassificationTable({ data, shown }: { data: ClassificationTableData; shown: ReadonlySet<Share> }) {
    const shares = SHARES.map(({ share }) => share).filter(share => shown.has(share));
    if (shares.length === 0) return null;
    return (
        <>
            <div className="scrolled">
                <table id="classificationTable" className="condensed-table bordered-table">
                    <thead>
                        <tr><th>#</th>{data.colNames.map((name, i) => <th key={i} scope="col" colSpan={shares.length}>{name}</th>)}</tr>
                    </thead>
                    <tbody>
                        {data.rowNames.map((name, row) => (
                            <tr key={row}>
                                <th scope="row">{name}</th>
                                {data.table[row]!.map((cell, column) => shares.map(share => (
                                    <td key={`${column} ${share}`} title={message(SHARE_TEXTS[share].name)}>{percentText(cell[share])}</td>
                                )))}
                            </tr>
                        ))}
                    </tbody>
                </table>
            </div>
            <div className="pie-charts">
                {shares.map(share => (
                    <div key={share}>
                        <PieChart title={message(SHARE_TEXTS[share].byRow)} slices={slices(data, 'row', share)} />
                        <PieChart title={message(SHARE_TEXTS[share].byColumn)} slices={slices(data, 'column', share)} />
                    </div>
                ))}
            </div>
        </>
    );
}
