import { test, expect } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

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
    await expect(page.locator('nz-header a').first()).toBeVisible();

    await page.keyboard.press('Tab');
    const firstTag = await page.evaluate(() => document.activeElement?.tagName ?? '');
    expect(firstTag).not.toBe('');
    expect(firstTag).not.toBe('BODY');

    await page.keyboard.press('Tab');
    const secondTag = await page.evaluate(() => document.activeElement?.tagName ?? '');
    expect(secondTag).not.toBe('');
  });

  test('captures Light & Dark screenshots when SCREENSHOT_DIR is set', async ({ page }) => {
    const outDir = process.env['SCREENSHOT_DIR'];
    if (!outDir) return;
    fs.mkdirSync(outDir, { recursive: true });

    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/home');
    await page.waitForTimeout(800);
    await page.evaluate(() => document.documentElement.classList.remove('dark'));
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(outDir, 'home-desktop-light.png') });
    await page.evaluate(() => document.documentElement.classList.add('dark'));
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(outDir, 'home-desktop-dark.png') });

    await page.setViewportSize({ width: 375, height: 812 });
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(outDir, 'home-mobile-375.png') });

    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/showtimes');
    await page.waitForTimeout(800);
    await page.evaluate(() => document.documentElement.classList.remove('dark'));
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(outDir, 'showtimes-desktop-light.png') });
    await page.evaluate(() => document.documentElement.classList.add('dark'));
    await page.waitForTimeout(350);
    await page.screenshot({ path: path.join(outDir, 'showtimes-desktop-dark.png') });
  });
});
