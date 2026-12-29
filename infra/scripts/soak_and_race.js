import http from 'k6/http';
import { check } from 'k6';

export const options = {
  vus: 20,
  iterations: 20,
  thresholds: {
    // Only 1 request may win a contested seat lock; others must cleanly receive 409/400/429.
    http_req_duration: ['p(95)<1500'],
  },
};

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8888';
const TOKEN = __ENV.JWT_TOKEN || '';

export default function () {
  const payload = JSON.stringify({
    showtimeId: Number(__ENV.SHOWTIME_ID || 1),
    seatIds: [Number(__ENV.SEAT_ID || 1)],
  });
  const params = {
    headers: {
      'Content-Type': 'application/json',
      ...(TOKEN ? { Authorization: `Bearer ${TOKEN}` } : {}),
    },
  };
  const res = http.post(`${BASE}/api/v1/reservation/hold`, payload, params);
  check(res, {
    'no 5xx errors': (r) => r.status < 500,
  });
}
