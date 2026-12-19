import '../shared/dialog.css';
import '../shared/table.css';
import './case-list.css';
import { createRoot } from 'react-dom/client';
import { ChangesProvider } from '../shared/Changes';
import { pageData } from '../shared/page';
import { CaseListPage, type PageData } from './CaseListPage';

createRoot(document.getElementById('app')!).render(
    <ChangesProvider>
        <CaseListPage page={pageData<PageData>()} />
    </ChangesProvider>,
);
