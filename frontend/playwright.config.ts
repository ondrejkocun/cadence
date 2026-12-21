import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end testy v skutočnom prehliadači (npm run e2e). Bežia proti spustenému serveru – predvolene
 * http://localhost:8080, inak E2E_URL. Testy si vytvoria vlastný účet a na konci ho zmažú.
 */
export default defineConfig({
  testDir: 'e2e',
  timeout: 60_000,
  fullyParallel: true, // každý test má vlastný účet
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
  use: {
    baseURL: process.env.E2E_URL ?? 'http://localhost:8080',
    locale: 'sk-SK',
    trace: 'retain-on-failure',
  },
  projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'] } }],
});
