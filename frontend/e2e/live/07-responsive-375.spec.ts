import { test, expect } from '@playwright/test';

test.describe('07-responsive-375 (live backend, no mocks)', () => {
  test('Light default home renders cleanly at 375px without horizontal overflow', async ({ page }) => {
    await page.setViewportSize({ width: 375, height: 812 });
    await page.goto('/home');
    await page.evaluate(() => localStorage.removeItem('cineplex.theme'));
    await page.reload();
    await page.waitForTimeout(500);

    const isDark = await page.evaluate(() => document.documentElement.classList.contains('dark'));
    expect(isDark).toBe(false);

    const overflow = await page.evaluate(
      () => document.documentElement.scrollWidth - document.documentElement.clientWidth,
    );
    expect(overflow).toBeLessThanOrEqual(2);
  });
});
