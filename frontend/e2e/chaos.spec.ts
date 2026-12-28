import { expect, test } from '@playwright/test';

const API = process.env['E2E_API_URL'] ?? 'http://127.0.0.1:8888/api/v1';

test.describe('API Chaos & Input Fuzzing', () => {
  test('CHAOS-01: Invalid numeric query param must return 400 not 500', async ({
    request,
  }) => {
    const res = await request.get(`${API}/movie?page=notanumber&size=abc`);
    expect(res.status()).toBeLessThan(500);
  });

  test('CHAOS-02: Huge page size is clamped (max-page-size=100) and never 500', async ({
    request,
  }) => {
    const res = await request.get(`${API}/movie?page=0&size=99999`);
    expect(res.status()).toBe(200);
    const body = await res.json();
    const content = body?.data?.content ?? [];
    expect(content.length).toBeLessThanOrEqual(100);
  });

  test('CHAOS-03: Wrong Content-Type on JSON POST must return 415/401/400 not 500', async ({
    request,
  }) => {
    const res = await request.post(`${API}/auth/login`, {
      headers: { 'Content-Type': 'text/plain' },
      data: 'not-json',
    });
    expect(res.status()).toBeLessThan(500);
    expect([400, 415]).toContain(res.status());
  });

  test('CHAOS-04: Malformed JSON body must return 400 not 500', async ({
    request,
  }) => {
    const res = await request.post(`${API}/auth/login`, {
      headers: { 'Content-Type': 'application/json' },
      data: '{broken-json',
    });
    expect(res.status()).toBe(400);
  });
});
