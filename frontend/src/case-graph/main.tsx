import '@xyflow/react/base.css';
import '../shared/topbar.css';
import '../shared/graph.css';
import '../shared/dialog.css';
import './case-graph.css';
import { createRoot } from 'react-dom/client';
import { ChangesProvider } from '../shared/Changes';
import { pageData } from '../shared/page';
import { CaseGraph } from './CaseGraph';
import type { PageData } from './page';

createRoot(document.getElementById('app')!).render(
    <ChangesProvider>
        <CaseGraph page={pageData<PageData>()} />
    </ChangesProvider>,
);
