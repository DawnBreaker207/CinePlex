import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    storm: {
      executor: 'ramping-vus',
      startVUs: 10,
      stages: [
        { duration: '15s', target: 50 },
        { duration: '20s', target: 100 },
        { duration: '10s', target: 0 },
      ],
    },
  },
  thresholds: {
    http_req_duration: ['p(95)<1500'],
  },
};

const BASE = __ENV.BASE_URL || 'http://127.0.0.1:8888';

export default function () {
  const res = http.get(`${BASE}/api/v1/showtime/available?page=0&size=20`);
  check(res, { 'status < 500': (r) => r.status < 500 });
}
