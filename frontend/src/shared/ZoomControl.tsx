import { useReactFlow, useViewport } from '@xyflow/react';
import { useEffect } from 'react';
import { message } from './messages';

export const MIN_ZOOM = 1 / 32;
export const MAX_ZOOM = 2;
const STEPS = 64;

export function ZoomControl({ images }: { images: string }) {
    const { zoom } = useViewport();
    const flow = useReactFlow();
    const step = (zoom - MIN_ZOOM) / (MAX_ZOOM - MIN_ZOOM) * STEPS;
    const zoomTo = (step: number) => void flow.zoomTo(MIN_ZOOM + Math.max(0, Math.min(STEPS, step)) / STEPS * (MAX_ZOOM - MIN_ZOOM));
    return (
        <div id="zoomSlider">
            <button type="button" id="zoomin" aria-label={message('editor.zoomIn')} onClick={() => zoomTo(step + 1)}>
                <img src={`${images}/zoom-in.png`} alt="" />
            </button>
            <input
                id="slider-vertical" type="range" min={0} max={STEPS} step="any" value={step} aria-label={message('editor.zoom')}
                onChange={event => zoomTo(Number(event.target.value))}
                // The arrow keys would move it by a hundredth of its length
                onKeyDown={event => {
                    const change = { ArrowUp: 1, ArrowRight: 1, ArrowDown: -1, ArrowLeft: -1 }[event.key];
                    if (change) {
                        event.preventDefault();
                        zoomTo(step + change);
                    }
                }}
            />
            <button type="button" id="zoomout" aria-label={message('editor.zoomOut')} onClick={() => zoomTo(step - 1)}>
                <img src={`${images}/zoom-out.png`} alt="" />
            </button>
        </div>
    );
}

/** Keeps what is in the middle of the window there when the size of the window changes. */
export function KeepCentered() {
    const flow = useReactFlow();
    useEffect(() => {
        let width = window.innerWidth, height = window.innerHeight;
        const onResize = () => {
            const { x, y, zoom } = flow.getViewport();
            void flow.setViewport({ x: x + (window.innerWidth - width) / 2, y: y + (window.innerHeight - height) / 2, zoom });
            width = window.innerWidth;
            height = window.innerHeight;
        };
        window.addEventListener('resize', onResize);
        return () => window.removeEventListener('resize', onResize);
    }, [flow]);
    return null;
}
