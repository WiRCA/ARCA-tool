import '@xyflow/react/base.css';
import '../shared/topbar.css';
import '../shared/graph.css';
import '../shared/dialog.css';
import './diagram.css';
import { createRoot } from 'react-dom/client';
import { ChangesProvider } from '../shared/Changes';
import { pageData } from '../shared/page';
import { DiagramPage, type PageData } from './DiagramPage';

createRoot(document.getElementById('app')!).render(
    <ChangesProvider>
        <DiagramPage page={pageData<PageData>()} />
    </ChangesProvider>,
);
