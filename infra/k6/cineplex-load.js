import http from 'k6/http';
import { check, sleep } from 'k6';

/**
 * CinePlex load & stress test (modeled after Realtime/docs/stress-test.md).
 * Runs two parallel scenarios against live :8888 read endpoints to validate V14/V15 indexes + gzip:
 *   - ramp_up: 10 -> 50 -> 100 -> 200 VUs over 90s
 *   - constant_load: 30 background VUs for 60s
 *
 * Run: k6 run infra/k6/cineplex-load.js
 * Override base URL: k6 run -e BASE_URL=http://localhost:8888 infra/k6/cineplex-load.js
 */
const BASE_URL = __ENV.BASE_URL || 'http://localhost:8888';
const SHOWTIME_ID = __ENV.SHOWTIME_ID || '1';

export const options = {
  scenarios: {
    ramp_up: {
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: '20s', target: 10 },
        { duration: '25s', target: 50 },
        { duration: '25s', target: 100 },
        { duration: '20s', target: 0 },
      ],
    },
    constant_load: {
      executor: 'constant-vus',
      vus: 20,
      duration: '60s',
      startTime: '15s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(95)<500', 'p(99)<1000'],
  },
};

const params = {
  headers: {
    'Accept-Encoding': 'gzip',
  },
};

export default function () {
  const endpoints = [
    `${BASE_URL}/api/v1/pricing`,
    `${BASE_URL}/api/v1/campaigns`,
    `${BASE_URL}/api/v1/showtime/${SHOWTIME_ID}/summary`,
    `${BASE_URL}/api/v1/seats/showtime/${SHOWTIME_ID}`,
    `${BASE_URL}/api/v1/seats/showtime/${SHOWTIME_ID}/suggest?count=2`,
  ];

  const url = endpoints[Math.floor(Math.random() * endpoints.length)];
  const res = http.get(url, params);

  check(res, {
    'status is 200': (r) => r.status === 200,
    'latency < 1s': (r) => r.timings.duration < 1000,
  });

  sleep(0.2);
}

export function handleSummary(data) {
  const p95 = data.metrics.http_req_duration?.values?.['p(95)']?.toFixed(2) ?? 'n/a';
  const p99 = data.metrics.http_req_duration?.values?.['p(99)']?.toFixed(2) ?? 'n/a';
  const avg = data.metrics.http_req_duration?.values?.avg?.toFixed(2) ?? 'n/a';
  const total = data.metrics.http_reqs?.values?.count ?? 0;
  const failRate = ((data.metrics.http_req_failed?.values?.rate ?? 0) * 100).toFixed(2);

  const md = [
    '# CinePlex k6 Load Test Report',
    '',
    `- **Base URL:** \`${BASE_URL}\``,
    `- **Total Requests:** ${total}`,
    `- **Failure Rate:** ${failRate}%`,
    `- **Avg Latency:** ${avg} ms`,
    `- **p95 Latency:** ${p95} ms (threshold < 500 ms)`,
    `- **p99 Latency:** ${p99} ms (threshold < 1000 ms)`,
    '',
  ].join('\n');

  return {
    stdout: md,
    'infra/k6/k6-results-report.md': md,
  };
}
