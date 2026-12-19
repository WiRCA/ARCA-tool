import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
    base: '/app/',
    plugins: [react()],
    build: {
        outDir: '../build/generated/frontend/public/app',
        emptyOutDir: true,
        // FrontendAssets.kt finds the built files with this
        manifest: true,
        rolldownOptions: {
            // One for each page
            input: ['case-graph', 'diagram', 'classification-table', 'monitoring'].map(page => `src/${page}/main.tsx`),
        },
    },
});
