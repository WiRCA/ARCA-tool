import { message, type MessageKey } from './messages';

export interface CaseUrls {
    images: string;
    graph: string;
    dimensions: string;
    table: string;
}

type Page = 'graph' | 'dimensions' | 'table';

const PAGES: { page: Page; id: string; image: string; label: MessageKey }[] = [
    { page: 'graph', id: 'RCAgraphButton', image: 'causetreebutton.png', label: 'causeGraph.link' },
    { page: 'dimensions', id: 'dimensionButton', image: 'dimensiondiagrambutton.png', label: 'dimensionDiagram.link' },
    { page: 'table', id: 'tableButton', image: 'icons/classification_table_link.png', label: 'classificationTable.link' },
];

/** The pages of the case. */
export function PageLinks({ urls, current }: { urls: CaseUrls; current: Page }) {
    return PAGES.map(({ page, id, image, label }) => {
        const picture = <img height="50" width="43" src={`${urls.images}/${image}`} alt={page === current ? '' : message(label)} />;
        return <div key={page} id={id}>{page === current ? picture : <a href={urls[page]}>{picture}</a>}</div>;
    });
}
