import { test, expect } from '@playwright/test';

test.describe('02-register-verify (live backend, no mocks)', () => {
  test('forgot-password screen matches editorial layout and accepts email submit', async ({ page }) => {
    await page.goto('/forgot-password');
    await expect(page.getByText('Quên mật khẩu')).toBeVisible();
    await page.locator('input[formcontrolname="email"]').fill('verify-probe@cineplex.invalid');
    await page.locator('button[nzType="primary"]').first().click();
    await expect(page.getByText('Đã tiếp nhận yêu cầu')).toBeVisible();
  });

  test('reset-password rejects missing token cleanly', async ({ page }) => {
    await page.goto('/reset-password');
    await expect(page.getByText('Đặt lại mật khẩu')).toBeVisible();
    await page.locator('input[formcontrolname="newPassword"]').fill('NewPass123!');
    await page.locator('input[formcontrolname="confirmPassword"]').fill('NewPass123!');
    await page.locator('button[nzType="primary"]').first().click();
    await expect(page.getByText('không hợp lệ')).toBeVisible();
  });
});
