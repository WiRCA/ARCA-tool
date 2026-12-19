import { expect, test } from 'vitest';
import { sorted } from './table';

test('sorts numbers as numbers and names by their letters, and keeps the order of equal rows', () => {
    const rows = [{ name: 'Cause 10', likes: 2 }, { name: 'äiti', likes: 10 }, { name: 'cause 9', likes: 2 }];
    const by = (column: 'name' | 'likes', descending = false) => sorted(rows, { column, descending }, (row, column) => row[column]).map(({ name }) => name);
    expect(by('likes')).toEqual(['Cause 10', 'cause 9', 'äiti']);
    expect(by('likes', true)).toEqual(['äiti', 'Cause 10', 'cause 9']);
    expect(by('name').slice(-2)).toEqual(['cause 9', 'Cause 10']);
});
