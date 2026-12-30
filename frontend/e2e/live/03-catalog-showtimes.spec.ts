import { test, expect } from '@playwright/test';

test.describe('03-catalog-showtimes (live backend, no mocks)', () => {
  test('home, movies, theaters, pricing, and news render with zero HTTP 5xx', async ({ page }) => {
    const serverErrors: string[] = [];
    page.on('response', (res) => {
      if (res.status() >= 500) {
        serverErrors.push(`${res.status()} ${res.url()}`);
      }
    });

    await page.setViewportSize({ width: 1440, height: 900 });
    for (const route of ['/home', '/movies', '/theaters', '/pricing', '/news']) {
      await page.goto(route);
      await page.waitForLoadState('networkidle').catch(() => undefined);
      await expect(page.getByText('Mất kết nối máy chủ')).toHaveCount(0);
    }

    expect(serverErrors, `Unexpected 5xx: ${serverErrors.join(', ')}`).toEqual([]);
  });

  test('public combos API returns seeded active cinema combos', async ({ request }) => {
    const res = await request.get('http://127.0.0.1:8888/api/v1/combos');
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(Array.isArray(body.data)).toBe(true);
    expect(body.data.length).toBeGreaterThanOrEqual(4);
    expect(body.data[0].price).toBeGreaterThan(0);
  });
});
