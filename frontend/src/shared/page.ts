/** What the template of the page puts in `window.arca` for it. */
export function pageData<T>(): T {
    return window.arca as T;
}
