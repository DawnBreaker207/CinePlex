import http from 'k6/http';
import { check, sleep } from 'k6';

/**
 * SSE fan-out readiness probe: tests token issuance rate & stream endpoint protection.
 * Full long-lived SSE concurrency requires elevated OS fd limits (ulimit -n) on staging.
 *
 * Usage:
 *   k6 run -e BASE_URL=http://localhost:8888 -e SHOWTIME_ID=1 -e BEARER_TOKEN=<jwt> infra/k6/sse-fanout-load.js
 */
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8888';
const SHOWTIME_ID = Number(__ENV.SHOWTIME_ID || 1);
const TOKEN = __ENV.BEARER_TOKEN || '';

export const options = {
  scenarios: {
    sse_token_burst: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '15s', target: 50 },
        { duration: '30s', target: 100 },
        { duration: '15s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<200'],
  },
};

export default function () {
  if (!TOKEN) {
    // Without JWT, verify unauthenticated subscribe is rejected cleanly (401/403), never 500.
    const unauth = http.get(`${BASE_URL}/api/v1/notification/subscribe/${SHOWTIME_ID}?token=invalid`);
    check(unauth, { 'invalid sse token rejected': (r) => [401, 403].includes(r.status) });
    sleep(0.2);
    return;
  }

  const res = http.post(`${BASE_URL}/api/v1/notification/sse-token/${SHOWTIME_ID}`, null, {
    headers: { Authorization: `Bearer ${TOKEN}` },
  });
  check(res, {
    'sse token issued or throttled': (r) => [200, 429].includes(r.status),
    'no 5xx': (r) => r.status < 500,
  });
  sleep(0.1);
}
