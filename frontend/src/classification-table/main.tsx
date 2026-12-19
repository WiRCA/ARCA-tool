import '../shared/topbar.css';
import './classification-table.css';
import './table-page.css';
import { createRoot } from 'react-dom/client';
import { pageData } from '../shared/page';
import { TablePage, type PageData } from './TablePage';

createRoot(document.getElementById('app')!).render(<TablePage page={pageData<PageData>()} />);
