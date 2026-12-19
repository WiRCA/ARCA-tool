import { useState } from 'react';
import type { ClassificationRelationMapData } from '../api/models';
import { message, type MessageKey } from '../shared/messages';
import { PageLinks, type CaseUrls } from '../shared/PageLinks';
import { KeepCentered, ZoomControl } from '../shared/ZoomControl';
import { ALL_SHOWN, type Options } from './diagram';
import { DiagramGraph } from './DiagramGraph';

/** See DimensionDiagramController/show.html. */
export interface PageData {
    caseId: number;
    problem: string;
    diagram: ClassificationRelationMapData;
    urls: CaseUrls;
}

export function DiagramPage({ page: { caseId, problem, diagram, urls } }: { page: PageData }) {
    const [options, setOptions] = useState(ALL_SHOWN);
    const [configuring, setConfiguring] = useState(false);
    const [size] = useState({ width: window.innerWidth, height: window.innerHeight });
    return (
        <>
            <DiagramGraph data={diagram} rootName={problem} options={options} images={urls.images} storageId={String(caseId)} size={size}>
                <KeepCentered />
                <ZoomControl images={urls.images} />
            </DiagramGraph>
            <PageLinks urls={urls} current="dimensions" />
            <div id="configurationButton">
                <button
                    type="button" title={message('dimensionDiagramConfiguration.link')} aria-label={message('dimensionDiagramConfiguration.link')}
                    aria-expanded={configuring} onClick={() => setConfiguring(!configuring)}
                >
                    <img id="configurationImage" height="25" width="25" src={`${urls.images}/icons/cog.png`} alt="" />
                </button>
            </div>
            {configuring && <Configuration options={options} onChange={setOptions} />}
        </>
    );
}

const SWITCHES = [
    { option: 'weight', name: 'groupCauses' },
    { option: 'color', name: 'groupProposed' },
    { option: 'glow', name: 'groupCorrections' },
] as const;

const SLIDERS = [
    { option: 'hideNodes', id: 'simplicity', label: 'dimensionDiagramConfiguration.simplicity' },
    { option: 'hideRelations', id: 'weighting', label: 'dimensionDiagramConfiguration.weighting' },
] as const;

const SWITCH_TEXTS: Record<typeof SWITCHES[number]['option'], { title: MessageKey; on: MessageKey; off: MessageKey; onHelp: MessageKey; offHelp: MessageKey }> = {
    weight: {
        title: 'dimensionDiagramConfiguration.weight', on: 'dimensionDiagramConfiguration.weightOn', off: 'dimensionDiagramConfiguration.weightOff',
        onHelp: 'dimensionDiagramConfiguration.weightOnLegend', offHelp: 'dimensionDiagramConfiguration.weightOffLegend',
    },
    color: {
        title: 'dimensionDiagramConfiguration.color', on: 'dimensionDiagramConfiguration.colorOn', off: 'dimensionDiagramConfiguration.colorOff',
        onHelp: 'dimensionDiagramConfiguration.colorOnLegend', offHelp: 'dimensionDiagramConfiguration.colorOffLegend',
    },
    glow: {
        title: 'dimensionDiagramConfiguration.glow', on: 'dimensionDiagramConfiguration.glowOn', off: 'dimensionDiagramConfiguration.glowOff',
        onHelp: 'dimensionDiagramConfiguration.glowOnLegend', offHelp: 'dimensionDiagramConfiguration.glowOffLegend',
    },
};

function Configuration({ options, onChange }: { options: Options; onChange: (options: Options) => void }) {
    return (
        <div id="configurationArea">
            {SWITCHES.map(({ option, name }) => {
                const texts = SWITCH_TEXTS[option];
                const choice = (on: boolean) => (
                    <label title={message(on ? texts.onHelp : texts.offHelp)}>
                        <input type="radio" name={name} checked={options[option] === on} onChange={() => onChange({ ...options, [option]: on })} />{' '}
                        {message(on ? texts.on : texts.off)}
                    </label>
                );
                return <fieldset key={name}><legend>{message(texts.title)}</legend>{choice(true)}{choice(false)}</fieldset>;
            })}
            {SLIDERS.map(({ option, id, label }) => (
                <div key={id}>
                    <label htmlFor={`slider-${id}`}>{message(label)}</label> <span id={id}>{options[option]} %</span>
                    <input id={`slider-${id}`} type="range" value={options[option]} onChange={event => onChange({ ...options, [option]: Number(event.target.value) })} />
                </div>
            ))}
        </div>
    );
}
