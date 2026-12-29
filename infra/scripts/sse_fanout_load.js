import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 50,
  duration: '30s',
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500'],
  },
};

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8888';

export default function () {
  const showtimeId = __ENV.SHOWTIME_ID || '1';
  const res = http.get(`${BASE}/api/v1/seats/showtime/${showtimeId}`);
  check(res, {
    'status is 200': (r) => r.status === 200,
  });
  sleep(0.5);
}
