import { useReactFlow, useViewport } from '@xyflow/react';
import { useEffect, useRef } from 'react';
import type { Point } from './arrow';

export interface MenuItem {
    /** The id of the button is `radmenu-event-` and this. */
    id: string;
    icon: string;
    label: string;
    run: () => void;
}

interface Props {
    /** The middle of the menu in the graph. */
    center: Point;
    /** The distance of the buttons from it on the screen, for the zoom level. */
    radius: (zoom: number) => number;
    /** Every place in the circle, beginning from the bottom. A missing item leaves its place empty. */
    items: (MenuItem | null | false)[];
    /** Whether the first button gets the focus, which is for those who use the keyboard. */
    focus: boolean;
}

const BUTTON = 40;
const TOP_BAR = 40;

/** Buttons in a circle around something in the graph. They keep their size when the graph is zoomed. */
export function RoundMenu({ center, radius, items, focus }: Props) {
    const { x: left, y: top, zoom } = useViewport();
    const flow = useReactFlow();
    const menu = useRef<HTMLDivElement>(null);
    const distance = radius(zoom);
    const middle = { x: center.x * zoom + left, y: center.y * zoom + top };

    useEffect(() => {
        // Moves the graph if some of the buttons would be outside it
        const { clientWidth: width, clientHeight: height } = menu.current!.closest('.react-flow')!;
        const reach = distance + BUTTON / 2 + 4;
        const x = Math.max(reach, Math.min(width - reach, middle.x));
        const y = Math.max(TOP_BAR + reach, Math.min(height - reach, middle.y));
        if (x !== middle.x || y !== middle.y) void flow.setViewport({ x: left + x - middle.x, y: top + y - middle.y, zoom }, { duration: 200 });
        if (focus) menu.current?.querySelector('button')?.focus();
        // Only when the menu opens
    }, []);

    return (
        <div ref={menu} className="round-menu" style={{ left: middle.x, top: middle.y }}>
            {items.map((item, i) => {
                if (!item) return null;
                const angle = Math.PI / 2 + i / items.length * 2 * Math.PI;
                return (
                    <button
                        key={item.id} id={`radmenu-event-${item.id}`} type="button" aria-label={item.label} onClick={item.run}
                        style={{ left: Math.cos(angle) * distance, top: Math.sin(angle) * distance }}
                    >
                        <img src={item.icon} alt="" />
                        <span className="tooltip" aria-hidden>{item.label}</span>
                    </button>
                );
            })}
        </div>
    );
}

interface DotButtonsProps {
    dots: { key: string; place: Point; label: string }[];
    onChoose: (key: string) => void;
}

/** The dots of relations, for the keyboard. */
export function DotButtons({ dots, onChoose }: DotButtonsProps) {
    const { x: left, y: top, zoom } = useViewport();
    return dots.map(({ key, place, label }) => (
        <button
            key={key} type="button" className="dot-button" data-dot={key} aria-label={label} onClick={() => onChoose(key)}
            style={{ left: place.x * zoom + left, top: place.y * zoom + top }}
        />
    ));
}
