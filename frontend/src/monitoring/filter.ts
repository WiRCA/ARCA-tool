import type { CauseStatus, CorrectionStatus } from '../api/models';
import type { MessageKey } from '../shared/messages';

export interface MonitoredCase {
    id: number;
    name: string;
    mine: boolean;
}

export interface Filter {
    causes: boolean;
    causeStatuses: ReadonlySet<CauseStatus>;
    corrections: boolean;
    /** Only without causes: a cause has all of its corrective actions with it. */
    correctionStatuses: ReadonlySet<CorrectionStatus>;
    myCases: boolean;
    sharedCases: boolean;
    diagram: boolean;
    table: boolean;
    /** Ids. They are remembered also when their kind of cases is not shown. */
    chosen: ReadonlySet<number>;
}

// In the order of the choices
export const CAUSE_STATUSES: Record<CauseStatus, MessageKey> = {
    DETECTED: 'monitoring.statusCause.DETECTED',
    ELIMINATION: 'monitoring.statusCause.ELIMINATION',
    WILL_NOT_FIX: 'monitoring.statusCause.WILL_NOT_FIX',
    FIXED: 'monitoring.statusCause.FIXED',
};

export const CORRECTION_STATUSES: Record<CorrectionStatus, MessageKey> = {
    IDEA: 'monitoring.statusCorrection.IDEA',
    WILL_BE_IMPLEMENTED: 'monitoring.statusCorrection.WILL_BE_IMPLEMENTED',
    IMPLEMENTED: 'monitoring.statusCorrection.IMPLEMENTED',
    REJECTED: 'monitoring.statusCorrection.REJECTED',
};

export function initialFilter(loggedIn: boolean): Filter {
    return {
        causes: true, causeStatuses: new Set(), corrections: false, correctionStatuses: new Set(),
        myCases: loggedIn, sharedCases: loggedIn, diagram: true, table: true, chosen: new Set(),
    };
}

export function shownCases(cases: readonly MonitoredCase[], { myCases, sharedCases }: Filter): MonitoredCase[] {
    return cases.filter(({ mine }) => mine ? myCases : sharedCases);
}

export interface Urls {
    api: string;
    csv: string;
    images: string;
}

/** The addresses of what the filter asks for. What is not shown is null. */
export function requests(filter: Filter, cases: readonly MonitoredCase[], { api, csv }: Urls) {
    const ids = shownCases(cases, filter).map(({ id }) => id).filter(id => filter.chosen.has(id));
    if (ids.length === 0) return { causes: null, corrections: null, csv: null, diagram: null, table: null };
    const { causes, corrections } = filter;
    const correctionStatuses = causes ? [] : [...filter.correctionStatuses];
    const query = (name: string, statuses: readonly string[] = []) =>
        `${api}/monitoring/${name}?cases=${ids}${statuses.length > 0 ? `&statuses=${statuses}` : ''}`;
    const csvQuery = new URLSearchParams({
        whatToShow: [causes && 'causes', corrections && 'corrections'].filter(Boolean).join(),
        selectedCases: ids.join(),
        selectedCauseStatuses: [...filter.causeStatuses].join(),
        selectedCorrectionStatuses: correctionStatuses.join(),
    });
    return {
        causes: causes ? query('causes', [...filter.causeStatuses]) : null,
        corrections: corrections ? query('corrections', correctionStatuses) : null,
        csv: causes || corrections ? `${csv}?${csvQuery}` : null,
        diagram: filter.diagram ? query('dimension-diagram') : null,
        table: filter.table ? query('classification-table') : null,
    };
}
