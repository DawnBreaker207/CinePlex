import { test, expect } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

const OUT_DIR =
  process.env['SCREENSHOT_DIR'] ||
  path.join(__dirname, '..', 'test-results', 'live-e2e');

test.describe('CinePlex REAL Live Backend E2E (no API mocks)', () => {
  test('real login, home, profile 2FA status, VietQR QR PNG, forgot-password', async ({ page }) => {
    fs.mkdirSync(OUT_DIR, { recursive: true });
    const serverErrors: string[] = [];
    const consoleErrors: string[] = [];

    page.on('response', (res) => {
      if (res.status() >= 500) {
        serverErrors.push(`${res.status()} ${res.url()}`);
      }
    });
    page.on('console', (msg) => {
      if (msg.type() === 'error') {
        consoleErrors.push(msg.text());
      }
    });

    await page.setViewportSize({ width: 1440, height: 900 });

    // 1. Live Home (real MySQL catalog via :8888)
    await page.goto('/home');
    await expect(page.getByText('Mất kết nối máy chủ')).toHaveCount(0);
    await page.waitForTimeout(800);
    await page.screenshot({ path: path.join(OUT_DIR, 'live-01-home.png'), fullPage: false });

    // 2. Forgot password route renders cleanly
    await page.goto('/forgot-password');
    await expect(page.getByText('Quên mật khẩu')).toBeVisible();
    await page.waitForTimeout(500);
    await page.screenshot({ path: path.join(OUT_DIR, 'live-04-forgot-password.png'), fullPage: false });

    // 3. Real Login as seeded user1 / user1234 (RS256 JWKS JWT)
    await page.goto('/login');
    await page.locator('input[formcontrolname="identifier"]').fill('user1');
    await page.locator('input[formcontrolname="password"]').fill('user1234');
    const loginRespPromise = page.waitForResponse(
      (r) => r.url().includes('/api/v1/auth/login') && r.request().method() === 'POST',
    );
    await page.locator('button[nzType="primary"]').first().click();
    const loginResp = await loginRespPromise;
    expect(loginResp.status()).toBe(200);
    await expect(page).toHaveURL(/\/home/);

    // 4. Profile -> Bảo mật (2FA) hits real GET /api/v1/auth/mfa/status
    await page.goto('/profile');
    const mfaPromise = page.waitForResponse((r) => r.url().includes('/api/v1/auth/mfa/status'));
    await page.getByText('Bảo mật (2FA)').click();
    const mfaResp = await mfaPromise;
    expect(mfaResp.status()).toBe(200);
    await expect(page.getByText('Xác thực 2 lớp (TOTP 2FA)')).toBeVisible();
    await page.evaluate(() => window.scrollTo(0, 0));
    await page.waitForTimeout(500);
    await page.screenshot({ path: path.join(OUT_DIR, 'live-02-profile-2fa.png'), fullPage: false });

    // 5. Real VietQR Checkout hits real GET /api/v1/payment/vietqr/qr -> real PNG QR
    const qrPromise = page.waitForResponse((r) => r.url().includes('/api/v1/payment/vietqr/qr'));
    await page.goto('/payment/vietqr?txnRef=CP-E2E-LIVE&reservationId=RES-E2E-LIVE&amount=120000');
    const qrResp = await qrPromise;
    expect(qrResp.status()).toBe(200);
    const qrImg = page.locator('img[alt="Mã VietQR thanh toán"]');
    await expect(qrImg).toBeVisible();
    const src = await qrImg.getAttribute('src');
    expect(src?.startsWith('data:image/png;base64,')).toBe(true);
    await page.waitForTimeout(500);
    await page.screenshot({ path: path.join(OUT_DIR, 'live-03-vietqr.png'), fullPage: false });

    // Ensure zero HTTP 5xx during the entire live flow
    expect(serverErrors, `Unexpected 5xx responses: ${serverErrors.join(', ')}`).toEqual([]);
  });
});
