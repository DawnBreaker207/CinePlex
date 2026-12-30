import { test, expect, Page } from '@playwright/test';
import { execFileSync } from 'child_process';
import * as fs from 'fs';
import * as path from 'path';

const USER_EMAIL = process.env['E2E_USER_EMAIL'] || 'user5@test.com';
const USER_PASSWORD = process.env['E2E_USER_PASSWORD'] || 'user1234';
const KEEP_TEST_ORDER = process.env['E2E_KEEP_ORDER'] === '1';
const SHOT_DIR =
  process.env['SCREENSHOT_DIR'] ||
  path.join(__dirname, '..', 'test-results', 'client-e2e');

function ensureShotDir() {
  fs.mkdirSync(SHOT_DIR, { recursive: true });
}

async function shot(page: Page, name: string) {
  ensureShotDir();
  await page.screenshot({ path: path.join(SHOT_DIR, `${name}.png`), fullPage: false });
}

function attachNetworkAndConsoleWatchers(page: Page) {
  const consoleErrors: string[] = [];
  const serverErrors: string[] = [];
  const unexpectedNotFound: string[] = [];

  page.on('console', (msg) => {
    if (msg.type() !== 'error') return;
    const text = msg.text();
    if (text.startsWith('Failed to load resource: the server responded with a status of')) {
      return;
    }
    consoleErrors.push(text);
  });

  page.on('response', (res) => {
    const url = res.url();
    if (res.status() >= 500) {
      serverErrors.push(`${res.status()} ${url}`);
    } else if (
      res.status() === 404 &&
      !url.includes('/assets/config.json') &&
      !url.includes('/auth/refresh-token')
    ) {
      unexpectedNotFound.push(`${res.status()} ${url}`);
    }
  });

  return { consoleErrors, serverErrors, unexpectedNotFound };
}

async function loginAsClient(page: Page, email = USER_EMAIL, password = USER_PASSWORD) {
  await page.goto('/login', { waitUntil: 'domcontentloaded' });
  await expect(page.locator('input[formcontrolname="identifier"]')).toBeVisible();
  await page.locator('input[formcontrolname="identifier"]').fill(email);
  await page.locator('input[formcontrolname="password"]').fill(password);
  await page.getByRole('button', { name: /Đăng nhập/i }).click();
  await page.waitForURL((url) => !url.pathname.includes('/login'), { timeout: 15_000 });
}

function cleanupReservationByCode(code: string) {
  if (!code || KEEP_TEST_ORDER || !/^CP-[A-Z0-9-]+$/i.test(code)) return;
  try {
    const cid = execFileSync(
      'docker',
      ['ps', '--filter', 'name=mysql', '-q'],
      { encoding: 'utf8' },
    )
      .trim()
      .split(/\r?\n/)[0];
    if (!cid) return;
    const sql = [
      `UPDATE seat_instance si JOIN reservation r ON r.id = si.reservation_id SET si.status = 'AVAILABLE', si.reservation_id = NULL WHERE r.reservation_code = '${code}';`,
      `DELETE t FROM ticket t JOIN reservation r ON r.id = t.reservation_id WHERE r.reservation_code = '${code}';`,
      `DELETE FROM payment WHERE reservation_code = '${code}';`,
      `DELETE FROM reservation WHERE reservation_code = '${code}';`,
    ].join('\n');
    execFileSync(
      'docker',
      [
        'exec',
        '-i',
        cid,
        'sh',
        '-c',
        'mysql --default-character-set=utf8mb4 -u root -p"$MYSQL_ROOT_PASSWORD" booking_ticket',
      ],
      { input: sql, stdio: ['pipe', 'ignore', 'pipe'] },
    );
  } catch (e) {
    console.warn(`Cleanup skipped for ${code}:`, e);
  }
}

test.describe.serial('CinePlex Client Real E2E Journey', () => {
  test('1. Edge cases: guest redirect with returnUrl + wrong password message', async ({ page }) => {
    const { serverErrors } = attachNetworkAndConsoleWatchers(page);

    // Guest hitting /profile must redirect to /login with returnUrl
    await page.goto('/profile', { waitUntil: 'domcontentloaded' });
    await page.waitForURL(/\/login/);
    expect(page.url()).toContain('returnUrl=');

    // Use a fresh non-demo identifier so LoginLockoutService never locks user5
    await page.locator('input[formcontrolname="identifier"]').fill('e2e-nonexistent@test.com');
    await page.locator('input[formcontrolname="password"]').fill('wrongpass999');
    await page.getByRole('button', { name: /Đăng nhập/i }).click();

    await expect(
      page.locator('nz-alert, .ant-notification, .ant-message').first(),
    ).toBeVisible({ timeout: 10_000 });
    await shot(page, '01-login-wrong-password');
    expect(serverErrors).toEqual([]);
  });

  test('2. Discovery pages live data, Light/Dark & Mobile 375px overflow', async ({ page }) => {
    const { consoleErrors, serverErrors, unexpectedNotFound } = attachNetworkAndConsoleWatchers(page);
    await page.setViewportSize({ width: 1440, height: 900 });

    // /home loads movies & posters with real backend
    await page.goto('/home', { waitUntil: 'networkidle' });
    await expect(page.locator('app-movie-item').first()).toBeVisible({ timeout: 15_000 });
    await shot(page, '02-home-desktop-light');

    // Quick Booking 2-way toggle
    await page.getByRole('button', { name: 'Theo Rạp' }).click();
    await expect(page.getByRole('button', { name: 'Theo Rạp' })).toHaveClass(/bg-primary/);
    await page.getByRole('button', { name: 'Theo Phim' }).click();

    // /movies loads catalog
    await page.goto('/movies', { waitUntil: 'networkidle' });
    await expect(page.locator('app-movie-item').first()).toBeVisible({ timeout: 15_000 });
    expect(await page.locator('app-movie-item').count()).toBeGreaterThanOrEqual(5);
    await shot(page, '03-movies-desktop');

    // /showtimes loads real showtimes for today & tomorrow
    await page.goto('/showtimes', { waitUntil: 'networkidle' });
    await expect(page.locator('app-showtimes')).toBeVisible();
    // Click tomorrow in 7-day calendar strip (2nd button inside strip)
    const tomorrowBtn = page.locator('app-showtimes button[aria-pressed]').nth(1);
    await expect(tomorrowBtn).toBeVisible();
    await tomorrowBtn.click();
    await expect(page.locator('app-showtimes a[href*="/movie/detail/"]').first()).toBeVisible({
      timeout: 15_000,
    });
    await shot(page, '04-showtimes-tomorrow-light');

    // Dark mode check on /showtimes
    await page.evaluate(() => document.documentElement.classList.add('dark'));
    await page.waitForTimeout(250);
    await shot(page, '05-showtimes-tomorrow-dark');
    await page.evaluate(() => document.documentElement.classList.remove('dark'));

    // /movie/detail/1 shows real theaters & showtimes even without pre-selected theater
    await page.goto('/movie/detail/1', { waitUntil: 'networkidle' });
    await expect(page.locator('app-showtime-section')).toBeVisible({ timeout: 15_000 });
    await shot(page, '06-movie-detail-1');

    // Secondary pages load cleanly without 5xx
    for (const route of ['/theaters', '/pricing', '/news', '/favorites']) {
      await page.goto(route, { waitUntil: 'networkidle' });
      const overflow = await page.evaluate(
        () => document.documentElement.scrollWidth > window.innerWidth + 2,
      );
      expect(overflow, `Desktop overflow on ${route}`).toBe(false);
    }

    // Mobile 375px check on /home and /showtimes
    await page.setViewportSize({ width: 375, height: 812 });
    await page.goto('/home', { waitUntil: 'networkidle' });
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 2),
      'Mobile overflow on /home',
    ).toBe(false);
    await shot(page, '07-home-mobile-375');

    await page.goto('/showtimes', { waitUntil: 'networkidle' });
    expect(
      await page.evaluate(() => document.documentElement.scrollWidth > window.innerWidth + 2),
      'Mobile overflow on /showtimes',
    ).toBe(false);

    expect(serverErrors, `Server 5xx errors: ${serverErrors.join(', ')}`).toEqual([]);
    expect(unexpectedNotFound, `Unexpected 404s: ${unexpectedNotFound.join(', ')}`).toEqual([]);
    expect(consoleErrors, `Unexpected console errors: ${consoleErrors.join(' | ')}`).toEqual([]);
  });

  test('3. Full real booking journey: Login -> Showtime -> Seat -> Combo -> Voucher -> Mock Payment -> /profile', async ({
    page,
  }) => {
    const { serverErrors } = attachNetworkAndConsoleWatchers(page);
    await page.setViewportSize({ width: 1440, height: 900 });

    await loginAsClient(page);
    await shot(page, '08-after-login-home');

    // Pick tomorrow's showtime from /showtimes so slots are guaranteed upcoming & 100% free
    await page.goto('/showtimes', { waitUntil: 'networkidle' });
    const tomorrowBtn = page.locator('app-showtimes button[aria-pressed]').nth(1);
    await tomorrowBtn.click();

    const firstSlot = page
      .locator('app-showtimes button:not([disabled])')
      .filter({ hasText: /\d{2}:\d{2}/ })
      .first();
    await expect(firstSlot).toBeVisible({ timeout: 15_000 });
    await firstSlot.click();

    await page.waitForURL(/\/reservation\/.+\/\d+/, { timeout: 20_000 });
    const reservationCode = page.url().match(/\/reservation\/([^/]+)\//)?.[1] ?? '';
    expect(reservationCode).toMatch(/^CP-[A-Z0-9-]+$/i);

    try {
      // Step 0: Seat selection using quick best-seat picker (1 ghế)
      await expect(page.locator('app-seat')).toBeVisible({ timeout: 15_000 });
      await page.getByRole('button', { name: '1 ghế' }).click();
      await page.waitForTimeout(220);
      await shot(page, '09-reservation-seat-selected');
      await page.evaluate(() => document.documentElement.classList.add('dark'));
      await page.waitForTimeout(200);
      await shot(page, '09b-reservation-seat-dark');
      await page.evaluate(() => document.documentElement.classList.remove('dark'));

      // Hold seat & advance to Step 1 (Combo)
      const holdBtn = page
        .locator('aside button[nz-button]')
        .filter({ hasText: /Giữ ghế|Tiếp tục|Hold/i })
        .first();
      await expect(holdBtn).toBeEnabled({ timeout: 10_000 });
      await holdBtn.click();

      await expect(page.locator('app-combo')).toBeVisible({ timeout: 15_000 });
      await shot(page, '10-reservation-combo');

      // Increase first combo qty by 1
      await page.locator('app-combo button[aria-label*="Tăng"], app-combo button[aria-label*="Increase"]').first().click();

      // Advance to Step 2 (Confirm)
      await page
        .locator('app-combo button, aside button[nz-button]')
        .filter({ hasText: /Tiếp tục|Continue/i })
        .first()
        .click();

      await expect(page.locator('app-confirm')).toBeVisible({ timeout: 15_000 });

      // Invalid voucher check
      const voucherInput = page.locator('app-confirm input[nz-input]');
      await voucherInput.fill('INVALID_E2E_CODE');
      await page.locator('app-confirm button').filter({ hasText: /Áp dụng|Apply/i }).click();
      await expect(page.locator('app-confirm').getByText(/không|invalid|not found|hết hạn|tồn tại/i).first()).toBeVisible({
        timeout: 10_000,
      });

      // Valid seeded voucher check (DAWN10)
      await voucherInput.fill('DAWN10');
      await page.locator('app-confirm button').filter({ hasText: /Áp dụng|Apply/i }).click();
      await expect(page.locator('app-confirm').getByText(/DAWN10/).first()).toBeVisible({
        timeout: 10_000,
      });

      // Select Mock payment gateway (local-only flag)
      const mockRadio = page.locator('app-confirm label[nz-radio]').last();
      await mockRadio.click();
      await shot(page, '11-reservation-confirm-voucher-mock');

      // Pay now -> Confirm modal -> Mock callback -> /paymentResult
      const payBtn = page
        .locator('aside button[nz-button]')
        .filter({ hasText: /Thanh toán|Pay/i })
        .first();
      await expect(payBtn).toBeEnabled({ timeout: 10_000 });
      await payBtn.click();

      const confirmModalOk = page.locator('.ant-modal-confirm-btns button.ant-btn-primary');
      await expect(confirmModalOk).toBeVisible({ timeout: 10_000 });
      await confirmModalOk.click();

      await page.waitForURL(/\/paymentResult/, { timeout: 25_000 });
      await page.waitForLoadState('networkidle');
      await shot(page, '12-payment-result');
      await expect(page.getByText(reservationCode).first()).toBeVisible({ timeout: 10_000 });
      // Wait for silent refresh cookie rotation to finish before full navigation to /profile
      await expect(page.locator('nz-header').getByText(/user5/i).first()).toBeVisible({
        timeout: 15_000,
      });

      // Verify booking appears in /profile -> "Lịch sử đặt vé" tab (poll for ~5s Outbox confirmation)
      await expect(async () => {
        await page.goto('/profile', { waitUntil: 'networkidle' });
        await page.getByRole('tab', { name: /Lịch sử đặt vé|Booking history/i }).click();
        await expect(page.getByText(reservationCode).first()).toBeVisible({ timeout: 3_000 });
      }).toPass({ timeout: 25_000, intervals: [2_000, 3_000, 4_000] });
      await shot(page, '13-profile-booking-history');

      expect(serverErrors, `Server 5xx errors: ${serverErrors.join(', ')}`).toEqual([]);
    } finally {
      cleanupReservationByCode(reservationCode);
    }
  });
});
