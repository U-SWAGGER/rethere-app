import { defineConfig } from '@playwright/test';

export default defineConfig({
  testDir: '.',
  outputDir: 'results', // 실패하면 그때의 화면이 남는다
  reporter: 'list',
  timeout: 90_000,
  expect: { timeout: 10_000 },
  use: {
    baseURL: process.env.E2E_URL,
    channel: 'chrome', // PC와 GitHub에 깔려 있는 Chrome을 쓴다. 브라우저를 따로 받지 않는다
    viewport: { width: 1440, height: 900 },
    locale: 'ko-KR',
    timezoneId: 'Asia/Seoul',
    actionTimeout: 10_000,
    screenshot: 'only-on-failure',
  },
});
