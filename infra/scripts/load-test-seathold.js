import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

/**
 * Flash-sale seat-hold contention load test.
 * Usage:
 *   k6 run -e BASE_URL=http://localhost:8888 -e TOKEN=<jwt> -e RESERVATION_ID=<id> -e SEAT_ID=101 infra/scripts/load-test-seathold.js
 */
export const options = {
  scenarios: {
    flash_sale_contend: {
      executor: 'shared-iterations',
      vus: 20,
      iterations: 20,
      maxDuration: '15s',
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<500'],
    server_errors: ['count==0'],
    winners: ['count<=1'],
  },
};

const winners = new Counter('winners');
const serverErrors = new Counter('server_errors');

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8888';
const TOKEN = __ENV.TOKEN || '';
const RESERVATION_ID = __ENV.RESERVATION_ID || 'RES-LOAD-TEST';
const SEAT_ID = Number(__ENV.SEAT_ID || '1');

export default function () {
  const url = `${BASE_URL}/api/v1/reservation/seatHold`;
  const payload = JSON.stringify({
    reservationId: RESERVATION_ID,
    seatIds: [SEAT_ID],
  });

  const params = {
    headers: {
      'Content-Type': 'application/json',
      ...(TOKEN ? { Authorization: `Bearer ${TOKEN}` } : {}),
    },
  };

  const res = http.post(url, payload, params);

  if (res.status === 200) {
    winners.add(1);
  }
  if (res.status >= 500) {
    serverErrors.add(1);
  }

  check(res, {
    'no 5xx server error': (r) => r.status < 500,
    'either won (200) or rejected cleanly (400/401/403/409)': (r) =>
      [200, 400, 401, 403, 409].includes(r.status),
  });
}
