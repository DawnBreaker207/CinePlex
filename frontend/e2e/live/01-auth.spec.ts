import { test, expect } from '@playwright/test';

const API = 'http://127.0.0.1:8888/api/v1';

test.describe('01-auth (live backend, no mocks)', () => {
  test('RS256 login as seeded user1 succeeds and reaches /home', async ({ page }) => {
    await page.goto('/login');
    await page.locator('input[formcontrolname="identifier"]').fill('user1');
    await page.locator('input[formcontrolname="password"]').fill('user1234');
    const loginPromise = page.waitForResponse(
      (r) => r.url().includes('/api/v1/auth/login') && r.request().method() === 'POST',
    );
    await page.locator('button[nzType="primary"]').first().click();
    const resp = await loginPromise;
    expect(resp.status()).toBe(200);
    await expect(page).toHaveURL(/\/home/);
  });

  test('JWKS endpoint serves RSA RS256 public key without private key fields', async ({ request }) => {
    const res = await request.get('http://127.0.0.1:8888/.well-known/jwks.json');
    expect(res.status()).toBe(200);
    const body = await res.json();
    expect(Array.isArray(body.keys)).toBe(true);
    expect(body.keys.length).toBeGreaterThan(0);
    expect(body.keys[0].kty).toBe('RSA');
    expect(body.keys[0].alg).toBe('RS256');
    expect(body.keys[0].d).toBeUndefined();
  });

  test('invalid credentials return 401 without HTTP 500', async ({ request }) => {
    const res = await request.post(`${API}/auth/login`, {
      data: { identifier: 'nonexistent-e2e-user', password: 'wrongpassword' },
    });
    expect([400, 401, 429]).toContain(res.status());
  });
});
