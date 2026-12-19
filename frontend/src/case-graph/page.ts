import type { ClassificationDimension } from '../api/models';
import type { MessageKey } from '../shared/messages';

/** What the server puts in `window.arca`: RcaCaseGraphBootstrapService.kt and graph.html. */
export interface PageData {
    currentUser: number | null;
    ownerId: number;
    rootNodeId: number;
    /** The last event that graphJson already includes. */
    lastReceived: number;
    graphJson: PageCause[];
    classifications: Record<string, Classification>;
    canEdit: boolean;
    urls: { api: string; classifications: string; events: string; dimensions: string; table: string; images: string };
    messages: Record<MessageKey, string>;
}

export interface PageCause {
    id: string;
    name: string;
    data: {
        hasCorrections: boolean;
        parent: string;
        creatorId: string;
        /** Empty for the root, which is at 0, 0. */
        xCoordinate: number | '';
        yCoordinate: number | '';
        likeCount: number;
        hasUserLiked: boolean;
        classifications: number[][];
    };
    /** Without data nodeTo is a cause of this one, and with data a consequence, which only the root has. */
    adjacencies: { nodeTo: string; data?: unknown }[];
}

export interface Classification {
    id: number;
    title: string;
    dimension: ClassificationDimension;
    abbreviation: string;
    explanation: string;
}
