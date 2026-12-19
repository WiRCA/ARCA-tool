import { defineConfig } from '@playwright/test';

export default defineConfig({
    testDir: 'tests',
    fullyParallel: true,
    forbidOnly: !!process.env.CI,
    reporter: [['list'], ['html', { open: 'never' }]],
    use: {
        baseURL: process.env.ARCA_URL ?? 'http://localhost:8080',
        channel: process.env.ARCA_BROWSER_CHANNEL ?? 'chrome',
        viewport: { width: 1280, height: 860 },
        screenshot: 'only-on-failure',
        trace: 'retain-on-failure',
    },
});
