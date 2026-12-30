import { test, expect } from '@playwright/test';

test.describe('04-booking-4step-vietqr (live backend, no mocks)', () => {
  test('authenticated user opens VietQR checkout and gets real PNG QR code', async ({ page }) => {
    await page.goto('/login');
    await page.locator('input[formcontrolname="identifier"]').fill('user1');
    await page.locator('input[formcontrolname="password"]').fill('user1234');
    await Promise.all([
      page.waitForResponse((r) => r.url().includes('/api/v1/auth/login') && r.status() === 200),
      page.locator('button[nzType="primary"]').first().click(),
    ]);
    await expect(page).toHaveURL(/\/home/);

    const qrPromise = page.waitForResponse((r) => r.url().includes('/api/v1/payment/vietqr/qr'));
    await page.goto('/payment/vietqr?txnRef=CP-E2E-04&reservationId=RES-E2E-04&amount=158000');
    expect((await qrPromise).status()).toBe(200);

    const qrImg = page.locator('img[alt="Mã VietQR thanh toán"]');
    await expect(qrImg).toBeVisible();
    const src = await qrImg.getAttribute('src');
    expect(src?.startsWith('data:image/png;base64,')).toBe(true);
  });
});
