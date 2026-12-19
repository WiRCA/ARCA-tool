export interface Point {
    x: number;
    y: number;
}

export interface Size {
    width: number;
    height: number;
}

/** Where the line from `from` to the middle of a box at `to` meets the edge of the box. */
export function meetBox(from: Point, to: Point, { width, height }: Size): Point {
    const dx = from.x - to.x, dy = from.y - to.y;
    const scale = Math.min(width / 2 / Math.abs(dx), height / 2 / Math.abs(dy));
    // The middle of the other cause is inside the box
    if (!(scale < 1)) return to;
    return { x: to.x + dx * scale, y: to.y + dy * scale };
}

/** The corners of the arrow head at `to`. */
export function arrowHead(from: Point, to: Point, length: number): [Point, Point, Point] {
    const distance = Math.hypot(to.x - from.x, to.y - from.y) || 1;
    const dx = (to.x - from.x) / distance * length, dy = (to.y - from.y) / distance * length;
    return [
        { x: to.x - dx - dy / 2, y: to.y - dy + dx / 2 },
        { x: to.x - dx + dy / 2, y: to.y - dy - dx / 2 },
        to,
    ];
}

/** The place of the dot, a little nearer to the arrow head. */
export function dotPlace(from: Point, to: Point): Point {
    return { x: from.x + (to.x - from.x) / 1.8, y: from.y + (to.y - from.y) / 1.8 };
}
