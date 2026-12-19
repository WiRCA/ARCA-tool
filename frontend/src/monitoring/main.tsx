import '@xyflow/react/base.css';
import '../shared/topbar.css';
import '../shared/graph.css';
import '../shared/dialog.css';
import '../shared/table.css';
import '../diagram/diagram.css';
import '../classification-table/classification-table.css';
import './monitoring.css';
import { createRoot } from 'react-dom/client';
import { ChangesProvider } from '../shared/Changes';
import { pageData } from '../shared/page';
import { MonitoringPage, type PageData } from './MonitoringPage';

createRoot(document.getElementById('app')!).render(
    <ChangesProvider>
        <MonitoringPage page={pageData<PageData>()} />
    </ChangesProvider>,
);
