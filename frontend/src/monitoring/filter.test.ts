import { describe, expect, test } from 'vitest';
import { initialFilter, requests, type Filter } from './filter';

const cases = [{ id: 1, name: 'Mine', mine: true }, { id: 2, name: 'Shared', mine: false }, { id: 3, name: 'Not chosen', mine: true }];
const urls = { api: '/api', csv: '/csv', images: '/images' };
const ask = (changes: Partial<Filter> = {}) => requests({ ...initialFilter(true), chosen: new Set([1, 2]), ...changes }, cases, urls);

describe('what is asked from the server', () => {
    test('nothing before a case is chosen', () => {
        expect(Object.values(ask({ chosen: new Set() })).every(url => url === null)).toBe(true);
    });

    test('only the chosen cases that are shown', () => {
        expect(ask().causes).toBe('/api/monitoring/causes?cases=1,2');
        expect(ask({ sharedCases: false }).causes).toBe('/api/monitoring/causes?cases=1');
        expect(ask({ sharedCases: false, myCases: false }).diagram).toBeNull();
    });

    test('only what is chosen to be shown', () => {
        expect(ask()).toMatchObject({ corrections: null, diagram: '/api/monitoring/dimension-diagram?cases=1,2', table: '/api/monitoring/classification-table?cases=1,2' });
        expect(ask({ causes: false, diagram: false })).toMatchObject({ causes: null, csv: null, diagram: null });
    });

    test('corrective actions are limited by their status only when they are shown without causes', () => {
        const filter = { corrections: true, correctionStatuses: new Set(['IDEA', 'REJECTED'] as const), causeStatuses: new Set(['FIXED'] as const) };
        expect(ask(filter)).toMatchObject({ causes: '/api/monitoring/causes?cases=1,2&statuses=FIXED', corrections: '/api/monitoring/corrections?cases=1,2' });
        expect(ask({ ...filter, causes: false }).corrections).toBe('/api/monitoring/corrections?cases=1,2&statuses=IDEA,REJECTED');
        expect(new URLSearchParams(ask(filter).csv!.split('?')[1]).get('whatToShow')).toBe('causes,corrections');
    });
});
