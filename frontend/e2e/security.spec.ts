import { expect, test } from '@playwright/test';

const API = process.env['E2E_API_URL'] ?? 'http://127.0.0.1:8888/api/v1';

test.describe('API Security & Authorization Gates', () => {
  test('SEC-01: Anonymous POST /payment/create must not return 500 or 200', async ({
    request,
  }) => {
    const res = await request.post(`${API}/payment/create`, {
      data: { reservationId: 'UNAUTH-1', amount: 100000, paymentType: 'VNPAY' },
    });
    expect(res.status()).toBeLessThan(500);
    expect([400, 401, 403, 404, 409]).toContain(res.status());
  });

  test('SEC-02: Anonymous admin dashboard access must return 401/403', async ({
    request,
  }) => {
    const res = await request.get(`${API}/dashboard`);
    expect([401, 403]).toContain(res.status());
  });

  test('SEC-03: Anonymous reservation list/detail must return 401/403', async ({
    request,
  }) => {
    const res = await request.get(`${API}/reservation`);
    expect([401, 403]).toContain(res.status());
  });

  test('SEC-04: Anonymous audit log read must return 401/403', async ({
    request,
  }) => {
    const res = await request.get(`${API}/audit-logs`);
    expect([401, 403]).toContain(res.status());
  });
});
