import { test, expect, Page } from '@playwright/test';
import * as fs from 'fs';
import * as path from 'path';

const OUT_DIR =
  process.env['SCREENSHOT_DIR'] ||
  path.join(__dirname, '..', 'test-results', 'visual-audit');

function b64url(input: string): string {
  return Buffer.from(input, 'utf8')
    .toString('base64')
    .replace(/\+/g, '-')
    .replace(/\//g, '_')
    .replace(/=+$/, '');
}

function makeAdminJwt(): string {
  const header = b64url(JSON.stringify({ alg: 'none', typ: 'JWT' }));
  const payload = b64url(
    JSON.stringify({
      sub: '1',
      username: 'admin',
      email: 'admin@cineplex.vn',
      roles: ['ADMIN'],
      exp: Math.floor(Date.now() / 1000) + 3600,
    }),
  );
  return `${header}.${payload}.sig`;
}

const ADMIN_JWT = makeAdminJwt();
const TODAY = new Date().toISOString().split('T')[0];

const MOCK_MOVIES = [
  {
    id: 1,
    title: 'Dune: Part Two',
    originalTitle: 'Dune: Part Two',
    poster: 'https://image.tmdb.org/t/p/w500/1pdfLvkbY9ohJlCjQH2CZjjYVvJ.jpg',
    backdrop: 'https://image.tmdb.org/t/p/w1280/xOMo8BRK7PfcJv9JCnx7s5hj0PX.jpg',
    overview: 'Paul Atreides unites with Chani and the Fremen while on a warpath of revenge.',
    duration: 166,
    rating: 8.6,
    language: 'Tiếng Anh - Phụ đề Việt',
    country: 'USA',
    genres: ['Khoa học viễn tưởng', 'Hành động'],
    releaseDate: '2024-03-01',
  },
  {
    id: 2,
    title: 'Lật Mặt 7: Một Điều Ước',
    originalTitle: 'Lat Mat 7',
    poster: 'https://image.tmdb.org/t/p/w500/kYgQzzjNis5jJalYtIHgrom0gOx.jpg',
    backdrop: '',
    overview: 'Câu chuyện gia đình đầy cảm xúc về tình mẫu tử.',
    duration: 138,
    rating: 8.2,
    language: 'Tiếng Việt',
    country: 'Việt Nam',
    genres: ['Tâm lý', 'Gia đình'],
    releaseDate: '2024-04-26',
  },
  {
    id: 3,
    title: 'Inside Out 2',
    originalTitle: 'Inside Out 2',
    poster: 'https://image.tmdb.org/t/p/w500/vpnVM9B6NMmQpWeZvzLvDESb2QY.jpg',
    backdrop: '',
    overview: 'Riley bước vào tuổi thiếu niên với những cảm xúc hoàn toàn mới.',
    duration: 96,
    rating: 8.1,
    language: 'Lồng tiếng / Phụ đề',
    country: 'USA',
    genres: ['Hoạt hình', 'Hài'],
    releaseDate: '2024-06-14',
  },
];

const MOCK_THEATERS = [
  { id: 1, name: 'CinePlex Quận 1', location: 'TP. Hồ Chí Minh', capacity: 180 },
  { id: 2, name: 'CinePlex Cầu Giấy', location: 'Hà Nội', capacity: 150 },
];

const MOCK_SHOWTIMES = [
  {
    id: 513,
    movieId: 1,
    movieTitle: 'Dune: Part Two',
    moviePosterUrl: MOCK_MOVIES[0].poster,
    theaterId: 1,
    theaterName: 'CinePlex Quận 1',
    theaterLocation: 'TP. Hồ Chí Minh',
    showDate: TODAY,
    showTime: '23:15:00',
    price: 95000,
    totalSeats: 60,
    availableSeats: 42,
    roomName: 'IMAX 01',
  },
  {
    id: 514,
    movieId: 1,
    movieTitle: 'Dune: Part Two',
    moviePosterUrl: MOCK_MOVIES[0].poster,
    theaterId: 1,
    theaterName: 'CinePlex Quận 1',
    theaterLocation: 'TP. Hồ Chí Minh',
    showDate: TODAY,
    showTime: '23:45:00',
    price: 95000,
    totalSeats: 60,
    availableSeats: 3,
    roomName: 'Phòng 02',
  },
  {
    id: 515,
    movieId: 2,
    movieTitle: 'Lật Mặt 7: Một Điều Ước',
    moviePosterUrl: MOCK_MOVIES[1].poster,
    theaterId: 1,
    theaterName: 'CinePlex Quận 1',
    theaterLocation: 'TP. Hồ Chí Minh',
    showDate: TODAY,
    showTime: '00:05:00',
    price: 85000,
    totalSeats: 60,
    availableSeats: 20,
    roomName: 'Phòng 03',
  },
];

function buildSeats() {
  const rows = ['A', 'B', 'C', 'D', 'E', 'F'];
  const seats: Array<{
    id: number;
    showtimeId: number;
    seatNumber: string;
    seatType: string;
    status: string;
  }> = [];
  let id = 1;
  for (const r of rows) {
    for (let c = 1; c <= 10; c++) {
      let status = 'AVAILABLE';
      if (r === 'B' && (c === 4 || c === 5)) status = 'BOOKED';
      if (r === 'C' && c === 6) status = 'HOLD';
      const seatType = r === 'D' || r === 'E' ? 'VIP' : r === 'F' ? 'COUPLE' : 'NORMAL';
      seats.push({
        id: id++,
        showtimeId: 513,
        seatNumber: `${r}${c}`,
        seatType,
        status,
      });
    }
  }
  return seats;
}

const MOCK_SEATS = buildSeats();

async function setupApiMocks(page: Page) {
  await page.route('**/api/v1/**', async (route) => {
    const req = route.request();
    const url = req.url();

    const json = (data: unknown, status = 200) =>
      route.fulfill({
        status,
        contentType: 'application/json',
        body: JSON.stringify({ code: 'OK', message: 'success', data }),
      });

    if (url.includes('/auth/refresh-token')) {
      return json({ accessToken: ADMIN_JWT });
    }
    if (url.includes('/user/email/')) {
      return json({
        userId: 1,
        username: 'admin',
        email: 'admin@cineplex.vn',
        fullName: 'Quản trị viên',
        roles: ['ADMIN'],
      });
    }
    if (url.includes('/permissions')) {
      return json(['CONTENT', 'PRICING', 'FINANCE']);
    }
    if (url.includes('/user/1')) {
      return json({
        userId: 1,
        username: 'admin',
        email: 'admin@cineplex.vn',
        fullName: 'Quản trị viên',
        roles: ['ADMIN'],
      });
    }
    if (url.includes('/user')) {
      return json({
        content: [
          {
            userId: 1,
            username: 'admin',
            email: 'admin@cineplex.vn',
            isActive: true,
            createdAt: TODAY,
            role: 'ADMIN',
          },
          {
            userId: 2,
            username: 'nhanvien01',
            email: 'staff01@cineplex.vn',
            isActive: true,
            createdAt: TODAY,
            role: 'STAFF',
          },
        ],
        pagination: { pageNumber: 0, pageSize: 10, totalElements: 2, totalPages: 1 },
      });
    }
    if (url.includes('/audit')) {
      return json({
        content: [
          {
            id: 1,
            actorId: 1,
            action: 'MOVIE_CREATED',
            entity: 'MOVIE',
            entityId: '1',
            status: 'OK',
            createdAt: new Date().toISOString(),
          },
        ],
        pagination: { pageNumber: 0, pageSize: 10, totalElements: 1, totalPages: 1 },
      });
    }
    if (url.includes('/seats/showtime')) return json(MOCK_SEATS);

    if (url.includes('/showtime/available/movies/')) return json(MOCK_SHOWTIMES.slice(0, 2));
    if (url.includes('/showtime/theaters/')) {
      return json({
        content: MOCK_SHOWTIMES,
        pagination: { pageNumber: 0, pageSize: 100, totalElements: 3, totalPages: 1 },
      });
    }
    if (url.includes('/showtime/513')) return json(MOCK_SHOWTIMES[0]);
    if (url.includes('/showtime')) {
      return json({
        content: MOCK_SHOWTIMES,
        pagination: { pageNumber: 0, pageSize: 100, totalElements: 3, totalPages: 1 },
      });
    }

    if (url.includes('/movie/1')) return json(MOCK_MOVIES[0]);
    if (url.includes('/movie/2')) return json(MOCK_MOVIES[1]);
    if (url.includes('/movie/3')) return json(MOCK_MOVIES[2]);
    if (url.includes('/movie')) {
      return json({
        content: MOCK_MOVIES,
        pagination: { pageNumber: 0, pageSize: 100, totalElements: 3, totalPages: 1 },
      });
    }
    if (url.includes('/recommend')) return json(MOCK_MOVIES);

    if (url.includes('/theater/1')) return json(MOCK_THEATERS[0]);
    if (url.includes('/theater')) {
      return json({
        content: MOCK_THEATERS,
        pagination: { pageNumber: 0, pageSize: 10, totalElements: 2, totalPages: 1 },
      });
    }
    if (url.includes('/room/theater/')) {
      return json([
        { id: 1, name: 'Phòng 01', roomType: 'IMAX' },
        { id: 2, name: 'Phòng 02', roomType: '2D' },
      ]);
    }
    if (/\/article\/\d+/.test(url)) {
      return json({
        id: 1,
        title: 'Tuần lễ phim khoa học viễn tưởng tại CinePlex',
        summary: 'Trải nghiệm các siêu phẩm điện ảnh với âm thanh vòm và màn hình lớn chuẩn rạp.',
        type: 'NEWS',
        author: 'Ban Biên Tập',
        createdAt: TODAY,
        views: 1240,
        status: 'PUBLISHED',
        content:
          '<p>CinePlex trân trọng giới thiệu Tuần lễ phim khoa học viễn tưởng với các suất chiếu đặc biệt chuẩn IMAX và Dolby Atmos tại toàn bộ hệ thống rạp.</p><p>Khách hàng đặt vé online trong tuần lễ sẽ được áp dụng ưu đãi giảm trực tiếp khi nhập mã khuyến mãi ở bước xác nhận đơn hàng.</p>',
      });
    }
    if (url.includes('/article')) {
      return json({
        content: [
          {
            id: 1,
            title: 'Tuần lễ phim khoa học viễn tưởng tại CinePlex',
            summary: 'Trải nghiệm các siêu phẩm điện ảnh với âm thanh vòm và màn hình lớn chuẩn rạp.',
            type: 'TIN TỨC',
            author: 'Ban Biên Tập',
            createdAt: TODAY,
            views: 1240,
            status: 'PUBLISHED',
            content: '<p>Nội dung chi tiết sự kiện.</p>',
          },
        ],
        pagination: { pageNumber: 0, pageSize: 10, totalElements: 1, totalPages: 1 },
      });
    }
    if (url.includes('/voucher/public') || url.includes('/voucher')) {
      return json({
        content: [
          {
            id: 1,
            code: 'CINEWEEKEND',
            name: 'Ưu đãi cuối tuần giảm 30.000đ',
            discountType: 'FIXED',
            discountValue: 30000,
            quantityUsed: 42,
            quantityTotal: 100,
            startAt: TODAY,
            endAt: TODAY,
            category: 'CAMPAIGN',
            status: 'ACTIVE',
            isActive: true,
          },
        ],
        pagination: { pageNumber: 0, pageSize: 20, totalElements: 1, totalPages: 1 },
      });
    }

    if (url.includes('/reservation/init')) {
      return json({
        reservationCode: 'CP-AUDIT-01',
        showtimeId: 513,
        ttl: 900,
        expiredAt: new Date(Date.now() + 900_000).toISOString(),
      });
    }
    if (url.includes('/reservation/CP-AUDIT-01/restore')) {
      return json({
        reservationId: 'CP-AUDIT-01',
        reservationCode: 'CP-AUDIT-01',
        showtimeId: 513,
        ttl: 820,
        expiredAt: new Date(Date.now() + 820_000).toISOString(),
        seats: [],
      });
    }
    if (url.includes('/reservation/CP-AUDIT-01') || url.includes('/reservation/CP-TEST-01')) {
      return json({
        id: 'CP-AUDIT-01',
        reservationCode: 'CP-AUDIT-01',
        status: 'PAID',
        totalAmount: 190000,
        seats: ['D5', 'D6'],
        showtime: {
          id: 513,
          movieTitle: 'Dune: Part Two',
          theaterName: 'CinePlex Quận 1',
          showDate: TODAY,
          showTime: '23:15:00',
          roomName: 'IMAX 01',
        },
        user: { username: 'khachhang01', email: 'khach@cineplex.vn' },
      });
    }
    if (url.includes('/reservation/seatHold')) return json(null);

    if (url.includes('/dashboard/summary')) {
      return json({
        metrics: {
          totalRevenue: 148500000,
          ticketsSold: 1520,
          activeTheaters: 4,
          seatUtilization: 74.5,
        },
        revenues: [
          { date: `${TODAY}T00:00:00`, revenue: 18000000 },
          { date: `${TODAY}T00:00:00`, revenue: 24500000 },
          { date: `${TODAY}T00:00:00`, revenue: 32000000 },
        ],
        movies: [
          { movieName: 'Dune: Part Two', ticketSold: 720, revenue: 72000000 },
          { movieName: 'Lật Mặt 7', ticketSold: 540, revenue: 51000000 },
        ],
        theaters: [
          { theaterName: 'CinePlex Quận 1', ticketsSold: 960, totalRevenue: 92000000 },
          { theaterName: 'CinePlex Cầu Giấy', ticketsSold: 560, totalRevenue: 56500000 },
        ],
        payments: [
          { method: 'VNPAY', amount: 82000000 },
          { method: 'MOMO', amount: 48500000 },
          { method: 'CASH', amount: 18000000 },
        ],
      });
    }
    if (url.includes('/dashboard/metrics')) {
      return json({
        revenue: 148500000,
        revenueGrowth: 14.2,
        tickets: 1520,
        ticketsGrowth: 9.8,
        users: 640,
        usersGrowth: 6.1,
        occupancy: 74.5,
      });
    }
    if (url.includes('/dashboard/revenue')) {
      return json([
        { date: 'T2', revenue: 18000000 },
        { date: 'T3', revenue: 21000000 },
        { date: 'T4', revenue: 24500000 },
        { date: 'T5', revenue: 32000000 },
      ]);
    }
    if (url.includes('/dashboard/top-movies')) {
      return json([
        { title: 'Dune: Part Two', revenue: 72000000, tickets: 720 },
        { title: 'Lật Mặt 7', revenue: 51000000, tickets: 540 },
      ]);
    }
    if (url.includes('/dashboard/top-theaters')) {
      return json([
        { name: 'CinePlex Quận 1', revenue: 92000000, tickets: 960 },
        { name: 'CinePlex Cầu Giấy', revenue: 56500000, tickets: 560 },
      ]);
    }
    if (url.includes('/api/v1/combos')) {
      return json([
        { id: 1, code: 'COMBO-SOLO', name: 'Solo Bắp Nước', description: '1 bắp rang bơ cỡ vừa + 1 nước ngọt cỡ vừa', price: 79000, sortOrder: 1 },
        { id: 2, code: 'COMBO-DUO', name: 'Duo Couple', description: '1 bắp rang cỡ lớn (2 vị) + 2 nước ngọt cỡ lớn', price: 139000, sortOrder: 2 },
        { id: 3, code: 'COMBO-FAMILY', name: 'Family Feast', description: '2 bắp rang cỡ lớn + 4 nước ngọt + 2 snack giòn', price: 219000, sortOrder: 3 },
        { id: 4, code: 'COMBO-DRINK', name: 'Nước Ngọt Lớn', description: '1 ly Coca-Cola / Sprite / Fanta cỡ lớn', price: 35000, sortOrder: 4 },
      ]);
    }
    if (url.includes('/reservation/') && url.includes('/combos')) {
      return json({
        reservationCode: 'CP-AUDIT-01',
        comboAmount: 79000,
        items: [{ comboId: 1, code: 'COMBO-SOLO', name: 'Solo Bắp Nước', quantity: 1, unitPrice: 79000, subtotal: 79000 }],
      });
    }
    if (url.includes('/dashboard/payment-distribution')) {
      return json([
        { method: 'VNPAY', count: 820, amount: 82000000 },
        { method: 'MOMO', count: 490, amount: 48500000 },
        { method: 'CASH', count: 210, amount: 18000000 },
      ]);
    }

    if (url.includes('/notification/subscribe/')) {
      return route.fulfill({
        status: 200,
        contentType: 'text/event-stream',
        body: 'event: heartbeat\ndata: ok\n\n',
      });
    }

    return json([]);
  });
}

async function captureThemeShots(page: Page, name: string) {
  fs.mkdirSync(OUT_DIR, { recursive: true });
  await page.evaluate(() => document.documentElement.classList.remove('dark'));
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(OUT_DIR, `${name}-light.png`), fullPage: false });
  await page.evaluate(() => document.documentElement.classList.add('dark'));
  await page.waitForTimeout(400);
  await page.screenshot({ path: path.join(OUT_DIR, `${name}-dark.png`), fullPage: false });
}

test.describe('CinePlex 7-Screen Data-Rich Visual Audit', () => {
  test('1-2. Home & Showtimes with real data (Light, Dark, Mobile 375px)', async ({ page }) => {
    await setupApiMocks(page);
    await page.setViewportSize({ width: 1440, height: 900 });

    await page.goto('/home');
    await expect(page.getByText('Dune: Part Two').first()).toBeVisible();
    await expect(page.getByText('Mất kết nối máy chủ')).toHaveCount(0);
    await captureThemeShots(page, '01-home-1440');

    // Full-page audit for Editorial Cinema homepage
    await page.evaluate(() => document.documentElement.classList.remove('dark'));
    await page.waitForTimeout(300);
    await page.screenshot({ path: path.join(OUT_DIR, '01-home-full-1440-light.png'), fullPage: true });
    await page.evaluate(() => document.documentElement.classList.add('dark'));
    await page.waitForTimeout(300);
    await page.screenshot({ path: path.join(OUT_DIR, '01-home-full-1440-dark.png'), fullPage: true });

    // Verify Header theater selector dropdown opens and displays theaters
    await page.locator('app-theater-select button').first().click();
    await expect(page.getByRole('menuitem', { name: 'CinePlex Cầu Giấy' })).toBeVisible();
    await page.screenshot({ path: path.join(OUT_DIR, '01-home-header-dropdown.png'), fullPage: false });
    await page.keyboard.press('Escape');

    // Quick Booking is now a clean 1-row bar (Movie · Theater · Date · Showtime · Book)
    await expect(page.getByRole('button', { name: 'Đặt vé', exact: true }).first()).toBeVisible();

    await page.setViewportSize({ width: 375, height: 812 });
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(OUT_DIR, '01-home-375-dark.png') });

    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/showtimes');
    await expect(page.getByText('23:15').first()).toBeVisible();
    await captureThemeShots(page, '02-showtimes-1440');

    await page.goto('/movies');
    await expect(page.getByText('Dune: Part Two').first()).toBeVisible();
    await captureThemeShots(page, '02b-movies-1440');

    await page.goto('/movie/detail/1');
    await expect(page.getByRole('heading', { name: 'Dune: Part Two' })).toBeVisible();
    await captureThemeShots(page, '02c-detail-1440');

    await page.goto('/theaters');
    await expect(page.getByRole('heading', { name: 'CinePlex Quận 1', exact: true })).toBeVisible();
    await page.waitForTimeout(800);
    await captureThemeShots(page, '02d-theaters-1440');
    await page.screenshot({ path: path.join(OUT_DIR, '02d-theaters-full-1440-dark.png'), fullPage: true });
    await page.evaluate(() => document.documentElement.classList.remove('dark'));
    await page.waitForTimeout(250);
    await page.screenshot({ path: path.join(OUT_DIR, '02d-theaters-full-1440-light.png'), fullPage: true });

    await page.goto('/pricing');
    await expect(page.locator('figure svg[role="img"]')).toBeVisible();
    await captureThemeShots(page, '02e-pricing-1440');

    await page.goto('/news');
    await expect(page.getByText('CINEWEEKEND').first()).toBeVisible();
    await captureThemeShots(page, '02f-news-1440');

    await page.goto('/news/1');
    await expect(page.getByRole('heading', { name: 'Tuần lễ phim khoa học viễn tưởng tại CinePlex' })).toBeVisible();
    await captureThemeShots(page, '02f2-news-detail-1440');

    await page.goto('/news/offer/CINEWEEKEND');
    await expect(page.getByRole('heading', { name: 'Ưu đãi cuối tuần giảm 30.000đ' })).toBeVisible();
    await captureThemeShots(page, '02f3-offer-detail-1440');

    await page.goto('/favorites');
    await expect(page.locator('h1').first()).toBeVisible();
    await captureThemeShots(page, '02g-favorites-1440');

    await page.goto('/profile');
    await expect(page.locator('h1').first()).toBeVisible();
    await captureThemeShots(page, '02h-profile-1440');

    // Clear session and capture /login in Light and Dark mode
    await page.route('**/api/v1/auth/refresh-token', (route) =>
      route.fulfill({ status: 401, contentType: 'application/json', body: '{}' }),
    );
    await page.evaluate(() => localStorage.clear());
    await page.goto('/login');
    await expect(page.locator('form input').first()).toBeVisible();
    await captureThemeShots(page, '02i-login-1440');
  });

  test('3-4. Reservation 3-Step Flow (Seat Map, Review & Voucher, Payment)', async ({ page }) => {
    await setupApiMocks(page);
    await page.addInitScript(() => {
      localStorage.setItem(
        'reservationState',
        JSON.stringify({
          reservationId: 'CP-AUDIT-01',
          userId: 1,
          showtimeId: 513,
          theaterId: 1,
        }),
      );
    });
    await page.setViewportSize({ width: 1440, height: 900 });
    await page.goto('/reservation/CP-AUDIT-01/513');

    // Quick-pick bar must be removed; click D5 & D6 directly and verify zero layout shift
    await expect(page.getByText('Chọn nhanh ghế đẹp')).toHaveCount(0);
    const seatD5 = page.locator('button', { hasText: 'D5' }).first();
    const seatD6 = page.locator('button', { hasText: 'D6' }).first();
    await expect(seatD5).toBeVisible();
    const beforeBox = await seatD5.boundingBox();
    // Click D4 then D6 to trigger orphan-seat warning at D5 without shifting grid
    const seatD4 = page.locator('button', { hasText: 'D4' }).first();
    await seatD4.click();
    await seatD6.click();
    await page.waitForTimeout(150);
    const afterBox = await seatD5.boundingBox();
    expect(Math.abs((afterBox?.y ?? 0) - (beforeBox?.y ?? 0))).toBeLessThanOrEqual(1);
    await seatD4.click();
    await seatD5.click();
    await expect(page.getByText('GHẾ NGỒI')).toBeVisible();
    await captureThemeShots(page, '03-reservation-seat-1440');

    // Step 1 -> Step 2 (Real Combo catalog)
    await page.getByRole('button', { name: /Giữ ghế|holdSeat/i }).first().click();
    await expect(page.locator('app-combo')).toBeVisible();
    await expect(page.getByText('Solo Bắp Nước')).toBeVisible();
    await page.locator('app-combo button[aria-label]').nth(1).click();
    await captureThemeShots(page, '03b-reservation-combo-1440');

    // Step 2 -> Step 3 (Review & Voucher) via single primary CTA in summary sidebar
    await page.locator('app-detail-film').getByRole('button', { name: /Tiếp tục|comboContinue/i }).click();
    await expect(page.locator('app-confirm')).toBeVisible();
    await captureThemeShots(page, '04a-reservation-review-1440');

    // Step 3 -> Step 4 (Payment methods incl. VietQR)
    await page.getByRole('button', { name: /Tiếp tục thanh toán|continueToPayment/i }).first().click();
    await expect(page.getByText('VietQR').first()).toBeVisible();
    await captureThemeShots(page, '04-reservation-confirm-1440');

    await page.setViewportSize({ width: 375, height: 812 });
    await page.waitForTimeout(400);
    await page.screenshot({ path: path.join(OUT_DIR, '03-reservation-confirm-375.png') });
  });

  test('5-7. Admin Dashboard, Counter-Sale & Check-in with real data', async ({ page }) => {
    await setupApiMocks(page);
    await page.setViewportSize({ width: 1440, height: 900 });

    await page.goto('/admin/dashboard');
    await expect(page.locator('nz-layout').first()).toBeVisible();
    await page.waitForTimeout(800);
    await captureThemeShots(page, '05-admin-dashboard');

    await page.goto('/admin/pos');
    await expect(page.locator('h2').first()).toBeVisible();
    await page.waitForTimeout(800);
    await captureThemeShots(page, '06-admin-counter-sale');

    await page.goto('/admin/checkin');
    const codeInput = page.locator('#checkin-code');
    await expect(codeInput).toBeVisible();
    await codeInput.fill('CP-AUDIT-01');
    await codeInput.press('Enter');
    await expect(page.getByText('Dune: Part Two').first()).toBeVisible();
    await captureThemeShots(page, '07-admin-check-in');
  });

  test('8. Admin CRUD pages visual audit (Light & Dark)', async ({ page }) => {
    await setupApiMocks(page);
    await page.setViewportSize({ width: 1440, height: 900 });

    const routes = [
      { path: '/admin/movie', shot: '08-admin-movie' },
      { path: '/admin/theater', shot: '09-admin-theater' },
      { path: '/admin/reservation', shot: '10-admin-reservation' },
      { path: '/admin/voucher', shot: '11-admin-voucher' },
      { path: '/admin/user', shot: '12-admin-user' },
      { path: '/admin/audit-logs', shot: '13-admin-audit' },
      { path: '/admin/permission', shot: '14-admin-permission' },
    ];

    for (const r of routes) {
      await page.goto(r.path);
      await expect(page.locator('h1').first()).toBeVisible();
      await page.waitForLoadState('networkidle').catch(() => undefined);
      await page.waitForTimeout(450);
      await page.locator('.ant-spin-spinning').first().waitFor({ state: 'detached', timeout: 5000 }).catch(() => undefined);
      await captureThemeShots(page, r.shot);
    }
  });
});
