import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

/**
 * High-contention seat-hold race stress test (500-1000 VUs racing the SAME seat).
 * Requires pre-seeded valid JWTs in TOKENS env (comma-separated) or single BEARER_TOKEN
 * and target SHOWTIME_ID / SEAT_ID.
 *
 * Usage:
 *   k6 run -e BASE_URL=http://localhost:8888 -e SHOWTIME_ID=1 -e SEAT_ID=1 -e BEARER_TOKEN=<jwt> infra/k6/seat-hold-race.js
 *   k6 run -e VUS=1000 -e BASE_URL=http://localhost:8888 -e SHOWTIME_ID=1 -e SEAT_ID=1 -e TOKENS="t1,t2,..." infra/k6/seat-hold-race.js
 *
 * Pass criteria (strict == 1, never >= 1):
 *   - winners == 1
 *   - server_errors (5xx) == 0
 */
const winners = new Counter('seat_hold_winners');
const conflicts = new Counter('seat_hold_conflicts');
const rateLimited = new Counter('seat_hold_429');
const serverErrors = new Counter('seat_hold_5xx');

const TARGET_VUS = Number(__ENV.VUS || 500);
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8888';
const SHOWTIME_ID = Number(__ENV.SHOWTIME_ID || 1);
const SEAT_ID = Number(__ENV.SEAT_ID || 1);
const TOKENS = (__ENV.TOKENS || __ENV.BEARER_TOKEN || '').split(',').map((s) => s.trim()).filter(Boolean);

export const options = {
  scenarios: {
    flash_sale_burst: {
      executor: 'per-vu-iterations',
      vus: TARGET_VUS,
      iterations: 1,
      maxDuration: '30s',
    },
  },
  thresholds: {
    seat_hold_winners: ['count==1'],
    seat_hold_5xx: ['count==0'],
  },
};

export default function () {
  const token = TOKENS.length > 0 ? TOKENS[(__VU - 1) % TOKENS.length] : '';
  const headers = { 'Content-Type': 'application/json' };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const payload = JSON.stringify({
    showtimeId: SHOWTIME_ID,
    seatIds: [SEAT_ID],
  });

  const res = http.post(`${BASE_URL}/api/v1/seats/hold`, payload, { headers });
  if (res.status === 200 || res.status === 201) {
    winners.add(1);
  } else if (res.status === 409) {
    conflicts.add(1);
  } else if (res.status === 429) {
    rateLimited.add(1);
  } else if (res.status >= 500) {
    serverErrors.add(1);
  }

  check(res, {
    'no 5xx under flash-sale burst': (r) => r.status < 500,
    'expected outcome (200/201/401/409/429)': (r) => [200, 201, 401, 409, 429].includes(r.status),
  });
  sleep(0.05);
}
