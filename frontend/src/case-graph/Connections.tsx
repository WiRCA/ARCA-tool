import { memo } from 'react';
import { arrowHead, dotPlace, meetBox, type Point, type Size } from '../shared/arrow';
import type { Relation } from './graph';

interface Props {
    relations: ReadonlyMap<string, Relation>;
    placeOf: (id: string) => Point;
    sizes: ReadonlyMap<string, Size>;
    /** The connections of this cause are highlighted. */
    selectedId: string | null;
    /** Not given if the user may not change the case. */
    onChoose?: (key: string) => void;
}

const NO_SIZE: Size = { width: 0, height: 0 };

/**
 * All lines of the graph in one drawing under the causes. React Flow could draw them too, but with more work for each
 * line, which counts when there are a thousand.
 */
export function Connections({ relations, placeOf, sizes, selectedId, onChoose }: Props) {
    return (
        <svg className="connections">
            {[...relations].map(([key, { from, to }]) => {
                const start = placeOf(from), middle = placeOf(to), size = sizes.get(to) ?? NO_SIZE;
                return (
                    <Line
                        key={key}
                        connectionKey={key}
                        x1={start.x} y1={start.y} x2={middle.x} y2={middle.y} width={size.width} height={size.height}
                        highlighted={selectedId === from || selectedId === to}
                        onChoose={onChoose}
                    />
                );
            })}
        </svg>
    );
}

interface LineProps {
    connectionKey: string;
    x1: number;
    y1: number;
    x2: number;
    y2: number;
    width: number;
    height: number;
    highlighted: boolean;
    onChoose?: (key: string) => void;
}

function drawLine({ connectionKey, x1, y1, x2, y2, width, height, highlighted, onChoose }: LineProps) {
    const start = { x: x1, y: y1 };
    const end = meetBox(start, { x: x2, y: y2 }, { width, height });
    const dot = dotPlace(start, end);
    return (
        <g className={highlighted ? 'connection highlighted' : 'connection'} data-connection={connectionKey}>
            <line x1={start.x} y1={start.y} x2={end.x} y2={end.y} />
            <polygon points={arrowHead(start, end, 15).map(({ x, y }) => `${x},${y}`).join(' ')} />
            <circle className="dot" cx={dot.x} cy={dot.y} r={6} />
            {onChoose && <circle className="dot-target nopan" cx={dot.x} cy={dot.y} r={16} onClick={() => onChoose(connectionKey)} />}
        </g>
    );
}

/** Draws again only when something about it has changed, as everything that it gets is a plain value. */
const Line = memo(drawLine);
