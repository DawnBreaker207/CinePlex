import { test, expect } from '@playwright/test';

test.describe('06-admin-rbac-pos-checkin (live backend, no mocks)', () => {
  test('unauthenticated request to audit verify returns 401', async ({ request }) => {
    const res = await request.get('http://127.0.0.1:8888/api/v1/audit-logs/verify');
    expect(res.status()).toBe(401);
  });

  test('regular USER is blocked from /admin/dashboard and audit verify API', async ({ page }) => {
    await page.goto('/login');
    await page.locator('input[formcontrolname="identifier"]').fill('user1');
    await page.locator('input[formcontrolname="password"]').fill('user1234');
    const loginResp = await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/v1/auth/login') && r.status() === 200),
      page.locator('button[nzType="primary"]').first().click(),
    ]);
    const loginBody = await loginResp[0].json();
    const token = loginBody?.data?.accessToken as string;
    expect(token).toBeTruthy();

    const verifyRes = await page.request.get('http://127.0.0.1:8888/api/v1/audit-logs/verify', {
      headers: { Authorization: `Bearer ${token}` },
    });
    expect(verifyRes.status()).toBe(403);

    await page.goto('/admin/dashboard');
    await expect(page).not.toHaveURL(/\/admin\/dashboard$/);
  });
});
