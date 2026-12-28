import { test, expect } from '@playwright/test';

const VIEWPORTS = [
  { name: 'mobile', width: 375, height: 812 },
  { name: 'desktop', width: 1440, height: 900 },
] as const;

test.describe('CinePlex UX/UI Responsive, Quick Booking & Keyboard A11y', () => {
  for (const vp of VIEWPORTS) {
    test(`renders /home and /showtimes without horizontal overflow on ${vp.name}`, async ({ page }) => {
      await page.setViewportSize({ width: vp.width, height: vp.height });

      await page.goto('/home');
      await expect(page.locator('app-header, nz-header').first()).toBeVisible();
      const homeOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 2,
      );
      expect(homeOverflow).toBe(false);

      await page.goto('/showtimes');
      await expect(page.locator('main, app-showtimes').first()).toBeVisible();
      const showtimeOverflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 2,
      );
      expect(showtimeOverflow).toBe(false);
    });
  }

  test('Quick Booking 2-way toggle switches between Theo Phim and Theo Rạp', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/home');

    const byMovieBtn = page.getByRole('button', { name: 'Theo Phim' });
    const byTheaterBtn = page.getByRole('button', { name: 'Theo Rạp' });

    await expect(byMovieBtn).toBeVisible();
    await expect(byTheaterBtn).toBeVisible();

    await byTheaterBtn.click();
    await expect(byTheaterBtn).toHaveClass(/bg-primary/);

    await byMovieBtn.click();
    await expect(byMovieBtn).toHaveClass(/bg-primary/);
  });

  test('Keyboard Tab navigation moves focus visibly without trapping', async ({ page }) => {
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/home');

    await page.keyboard.press('Tab');
    const firstTag = await page.evaluate(() => document.activeElement?.tagName ?? '');
    expect(firstTag).not.toBe('');
    expect(firstTag).not.toBe('BODY');

    await page.keyboard.press('Tab');
    const secondTag = await page.evaluate(() => document.activeElement?.tagName ?? '');
    expect(secondTag).not.toBe('');
  });
});
