import { useState, type ReactNode } from 'react';
import type { ClassificationRelationMapData, ClassificationTableData, MonitoredCause, MonitoredCorrection } from '../api/models';
import { ClassificationTable } from '../classification-table/ClassificationTable';
import { SHARES } from '../classification-table/table';
import { ALL_SHOWN } from '../diagram/diagram';
import { DiagramGraph } from '../diagram/DiagramGraph';
import { ChangeFailed, CloseButton } from '../shared/Changes';
import { message, type MessageKey } from '../shared/messages';
import { Pagination, usePages } from '../shared/table';
import { CAUSE_STATUSES, CORRECTION_STATUSES, initialFilter, requests, shownCases, type Filter, type MonitoredCase, type Urls } from './filter';
import { Results } from './Results';
import { useLoaded, type Loaded } from './useLoaded';

const CASES_PER_PAGE = 9;
const ALL_SHARES = new Set(SHARES.map(({ share }) => share));
const DIAGRAM_SIZE = { width: 938, height: 705 };

/** See MonitoringController/index.html. */
export interface PageData {
    loggedIn: boolean;
    cases: MonitoredCase[];
    urls: Urls;
}

export function MonitoringPage({ page: { loggedIn, cases, urls } }: { page: PageData }) {
    const [filter, setFilter] = useState(() => initialFilter(loggedIn));
    const [helping, setHelping] = useState(true);
    const change = (changes: Partial<Filter>) => setFilter(filter => ({ ...filter, ...changes }));

    const asked = requests(filter, cases, urls);
    const results = useLoaded<[MonitoredCause[] | null, MonitoredCorrection[] | null]>(asked.causes, asked.corrections);
    const table = useLoaded<[ClassificationTableData]>(asked.table);
    const diagram = useLoaded<[ClassificationRelationMapData]>(asked.diagram);

    return (
        <div className="monitoring">
            <ChangeFailed />
            {helping && (
                <div id="help-block-message" className="alert-message block-message info">
                    <CloseButton id="help-block-message-close" onClick={() => setHelping(false)} />
                    <p><strong>{message('monitoring.help1')}</strong><br />{message('monitoring.help2')}</p>
                </div>
            )}
            <FilterPanel filter={filter} loggedIn={loggedIn} onChange={change} />
            {(filter.myCases || filter.sharedCases) && <CasePanel cases={shownCases(cases, filter)} chosen={filter.chosen} onChange={chosen => change({ chosen })} />}

            <Section id="causesAndCorrectionsSection" title="monitoring.causesAndCorrections" loaded={results} asked={asked.csv !== null} images={urls.images}>
                {([causes, corrections]) => (
                    <Results key={results.version} causes={causes} corrections={corrections} api={urls.api} csv={asked.csv ?? ''} loggedIn={loggedIn} />
                )}
            </Section>
            <Section id="classificationTableSection" title="monitoring.classificationTable" loaded={table} asked={asked.table !== null} images={urls.images}>
                {([data]) => <ClassificationTable data={data} shown={ALL_SHARES} />}
            </Section>
            <Section id="dimensionDiagramSection" title="monitoring.dimensionDiagram" loaded={diagram} asked={asked.diagram !== null} images={urls.images}>
                {([data]) => (
                    <DiagramGraph data={data} rootName={message('monitoring.rootNode')} options={ALL_SHOWN} images={urls.images} storageId="monitoring" size={DIAGRAM_SIZE} embedded />
                )}
            </Section>
        </div>
    );
}

interface SectionProps<T> {
    id: string;
    title: MessageKey;
    loaded: Loaded<T>;
    asked: boolean;
    images: string;
    children: (data: T) => ReactNode;
}

function Section<T>({ id, title, loaded: { data, loading, failed }, asked, images, children }: SectionProps<T>) {
    if (!asked) return null;
    return (
        <section id={id} aria-busy={loading}>
            <h1>{message(title)}</h1>
            {failed && <div className="alert-message error" role="alert"><p>{message('monitoring.loadFailed')}</p></div>}
            {data ? children(data) : loading && <img src={`${images}/wait-spinner.gif`} alt="" />}
        </section>
    );
}

interface CheckboxProps {
    label: string;
    checked: boolean;
    onChange: (checked: boolean) => void;
    id?: string;
    name?: string;
    value?: string;
    disabled?: boolean;
}

function Checkbox({ label, onChange, ...input }: CheckboxProps) {
    return <label><input type="checkbox" {...input} onChange={event => onChange(event.target.checked)} /> <span>{label}</span></label>;
}

function toggled<T>(values: ReadonlySet<T>, value: T, on: boolean): ReadonlySet<T> {
    return new Set(on ? [...values, value] : [...values].filter(it => it !== value));
}

function FilterPanel({ filter, loggedIn, onChange }: { filter: Filter; loggedIn: boolean; onChange: (changes: Partial<Filter>) => void }) {
    const statusList = <Status extends string>(id: string, name: string, statuses: Record<Status, MessageKey>, chosen: ReadonlySet<Status>, onChoose: (chosen: ReadonlySet<Status>) => void) => (
        <ul id={id}>
            {(Object.keys(statuses) as Status[]).map(status => (
                <li key={status}>
                    <Checkbox name={name} value={status} label={message(statuses[status])} checked={chosen.has(status)} onChange={on => onChoose(toggled(chosen, status, on))} />
                </li>
            ))}
        </ul>
    );
    return (
        <div className="well" id="selectFilter">
            <h3 className="head">{message('monitoring.selectFilterTitle')}</h3>
            <div className="row">
                <div className="span5 input">
                    <ul className="inputs-list">
                        <li>
                            <Checkbox id="showCauses" label={message('monitoring.causesCheckbox')} checked={filter.causes}
                                onChange={causes => onChange({ causes, causeStatuses: new Set() })} />
                            {filter.causes && statusList('causeList', 'causeStatuses', CAUSE_STATUSES, filter.causeStatuses, causeStatuses => onChange({ causeStatuses }))}
                        </li>
                        <li>
                            <Checkbox id="showCorrections" label={message('monitoring.correctionsCheckbox')} checked={filter.corrections}
                                onChange={corrections => onChange({ corrections, correctionStatuses: new Set() })} />
                            {!filter.causes && statusList('correctionStatusesUl', 'correctionStatuses', CORRECTION_STATUSES, filter.correctionStatuses,
                                correctionStatuses => onChange({ correctionStatuses, corrections: filter.corrections || correctionStatuses.size > 0 }))}
                        </li>
                    </ul>
                </div>
                <div className="span4 input">
                    <ul className="inputs-list">
                        <li><Checkbox value="myCases" disabled={!loggedIn} label={message('monitoring.myCasesRadio')} checked={filter.myCases} onChange={myCases => onChange({ myCases })} /></li>
                        <li><Checkbox value="sharedCases" disabled={!loggedIn} label={message('monitoring.casesSharedWithMeRadio')} checked={filter.sharedCases} onChange={sharedCases => onChange({ sharedCases })} /></li>
                        <li><Checkbox id="showDimensionDiagram" label={message('monitoring.showDimensionDiagram')} checked={filter.diagram} onChange={diagram => onChange({ diagram })} /></li>
                        <li><Checkbox id="showClassificationTable" label={message('monitoring.showClassificationTable')} checked={filter.table} onChange={table => onChange({ table })} /></li>
                    </ul>
                </div>
            </div>
        </div>
    );
}

function CasePanel({ cases, chosen, onChange }: { cases: MonitoredCase[]; chosen: ReadonlySet<number>; onChange: (chosen: ReadonlySet<number>) => void }) {
    const pages = usePages(cases, CASES_PER_PAGE);
    return (
        <div className="well" id="rcaCaseSelect">
            <h3 className="head">
                {message('monitoring.selectCaseTitle')}{' '}
                <button type="button" name="selectAllCases" className="btn small primary" onClick={() => onChange(new Set([...chosen, ...cases.map(({ id }) => id)]))}>
                    {message('monitoring.selectAllCasesButton')}
                </button>
            </h3>
            <Pagination id="pagination-cases" page={pages.page} count={pages.count} onChange={pages.setPage} />
            {cases.length === 0 && <div className="alert-message warning"><p>{message('monitoring.noCasesFound')}</p></div>}
            <div className="cases inputs-list">
                {pages.shown.map(({ id, name }) => (
                    <Checkbox key={id} name="selectedCases" value={String(id)} label={name} checked={chosen.has(id)} onChange={on => onChange(toggled(chosen, id, on))} />
                ))}
            </div>
        </div>
    );
}
