import { defineConfig } from "@playwright/test";

export default defineConfig({
  testDir: "./tests/e2e",
  forbidOnly: !!process.env.CI,
  workers: 1,
  timeout: 60_000,
  expect: { timeout: 10_000 },
  reporter: "list",
  use: {
    baseURL: process.env.APP_ORIGIN || "http://localhost:3000",
    browserName: "chromium",
    channel: process.env.PLAYWRIGHT_CHANNEL,
    locale: "pt-BR",
    timezoneId: "Europe/Lisbon",
  },
  projects: [
    { name: "desktop", use: { viewport: { width: 1366, height: 800 } } },
    { name: "celular", use: { viewport: { width: 375, height: 812 }, isMobile: true, hasTouch: true } },
  ],
});
