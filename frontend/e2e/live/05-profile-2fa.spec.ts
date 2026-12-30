import { test, expect } from '@playwright/test';

test.describe('05-profile-2fa (live backend, no mocks)', () => {
  test('Profile security tab loads live TOTP MFA status', async ({ page }) => {
    await page.goto('/login');
    await page.locator('input[formcontrolname="identifier"]').fill('user1');
    await page.locator('input[formcontrolname="password"]').fill('user1234');
    await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/v1/auth/login') && r.status() === 200),
      page.locator('button[nzType="primary"]').first().click(),
    ]);
    await expect(page).toHaveURL(/\/home/);

    await page.goto('/profile');
    const mfaPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/mfa/status'));
    await page.getByText('Bảo mật (2FA)').click();
    expect((await mfaPromise).status()).toBe(200);
    await expect(page.getByText('Xác thực 2 lớp (TOTP 2FA)')).toBeVisible();
  });
});
