import { slicePath, type Slice } from './table';

// Neighbours differ also for the color-blind. The legend has the names and values of all.
const COLORS = ['#257de0', '#f47230', '#00b894', '#f2a600', '#ee7fac', '#008a17', '#6a4ce2', '#ec4647'];
const OTHER_COLOR = '#8a8a8a';

const percentText = (percent: number) => `${Math.round(percent * 10) / 10} %`;

export function PieChart({ title, slices }: { title: string; slices: Slice[] }) {
    let end = 0;
    return (
        <figure className="pie-chart">
            <figcaption>{title}</figcaption>
            {slices.length === 0 ? <p className="no-data">–</p> : (
                <div>
                    <svg viewBox="-82 -82 164 164" aria-hidden>
                        {slices.map(({ name, index, percent }) => {
                            const start = end;
                            end += percent / 100;
                            return (
                                <path key={index} d={slicePath(start, end, 80)} fill={COLORS[index] ?? OTHER_COLOR}>
                                    <title>{`${name}: ${percentText(percent)}`}</title>
                                </path>
                            );
                        })}
                    </svg>
                    <ul>
                        {slices.map(({ name, index, percent }) => (
                            <li key={index}>
                                <span className="color" style={{ background: COLORS[index] ?? OTHER_COLOR }} />
                                <span className="name">{name}</span>
                                <span className="value">{percentText(percent)}</span>
                            </li>
                        ))}
                    </ul>
                </div>
            )}
        </figure>
    );
}
