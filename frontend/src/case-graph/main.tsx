import '@xyflow/react/base.css';
import './case-graph.css';
import { createRoot } from 'react-dom/client';
import { ChangesProvider } from '../shared/Changes';
import { CaseGraph } from './CaseGraph';

createRoot(document.getElementById('case-graph')!).render(
    <ChangesProvider>
        <CaseGraph page={window.arca} />
    </ChangesProvider>,
);
