import type { PageData } from './case-graph/page';

declare global {
    interface Window {
        arca: PageData;
    }
}
