import { defineConfig } from '@playwright/test';
export default defineConfig({
  testDir: './e2e', timeout: 60000, expect: {timeout: 12000}, workers: 1,
  forbidOnly: !!process.env['CI'], retries: 0,
  reporter: [['list'], ['html', {open: 'never'}]],
  use: {
    baseURL: process.env['BASE_URL'] ?? 'http://localhost:4200',
    browserName: 'chromium', viewport: {width: 1440, height: 1050},
    trace: 'retain-on-failure', screenshot: 'only-on-failure'
  }
});
