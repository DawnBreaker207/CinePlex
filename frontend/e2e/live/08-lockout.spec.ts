import { test, expect } from '@playwright/test';

test.describe('08-lockout (live backend, no mocks)', () => {
  test('repeated wrong passwords on isolated probe account return 400/401/429, never 500', async ({ request }) => {
    for (let i = 0; i < 6; i++) {
      const res = await request.post('http://127.0.0.1:8888/api/v1/auth/login', {
        data: { identifier: 'lockout-probe-e2e@cineplex.invalid', password: `wrong-${i}` },
      });
      expect([400, 401, 429]).toContain(res.status());
      expect(res.status()).toBeLessThan(500);
    }
  });
});
