import http from 'k6/http';
import { check, sleep } from 'k6';

/**
 * Combined soak + mixed read/write load scenario inspired by Auction's soak_and_race.js.
 * Checks that latency stays flat and error rate stays near zero over sustained traffic
 * (no connection pool leak, no memory creep, no L1/L2 cache regression).
 *
 * Usage:
 *   k6 run -e BASE_URL=http://localhost:8888 -e DURATION=5m infra/k6/soak-and-race.js
 */
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8888';
const DURATION = __ENV.DURATION || '2m';

export const options = {
  scenarios: {
    sustained_browse: {
      executor: 'constant-vus',
      vus: Number(__ENV.BROWSE_VUS || 40),
      duration: DURATION,
      exec: 'browse',
    },
    hot_seatmap_poll: {
      executor: 'constant-vus',
      vus: Number(__ENV.SEAT_VUS || 20),
      duration: DURATION,
      exec: 'pollSeatMap',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<250', 'p(99)<500'],
  },
};

export function browse() {
  const pricing = http.get(`${BASE_URL}/api/v1/pricing`);
  check(pricing, {
    'pricing 200': (r) => r.status === 200,
    'pricing cacheable': (r) => (r.headers['Cache-Control'] || '').includes('max-age=30'),
  });

  const campaigns = http.get(`${BASE_URL}/api/v1/campaigns`);
  check(campaigns, { 'campaigns 200': (r) => r.status === 200 });
  sleep(0.2);
}

export function pollSeatMap() {
  const seats = http.get(`${BASE_URL}/api/v1/seats/showtime/1`);
  check(seats, {
    'seatmap 200': (r) => r.status === 200,
    'seatmap not cached': (r) => (r.headers['Cache-Control'] || '').includes('no-store'),
  });

  const summary = http.get(`${BASE_URL}/api/v1/showtime/1/summary`);
  check(summary, { 'summary 200': (r) => r.status === 200 });
  sleep(0.15);
}
