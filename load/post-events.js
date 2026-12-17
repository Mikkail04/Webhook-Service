import http from 'k6/http';
import { check } from 'k6';

export const options = {
  scenarios: {
    ingest: {
      executor: 'ramping-arrival-rate',
      startRate: 50,
      timeUnit: '1s',
      preAllocatedVUs: 50,
      maxVUs: 200,
      stages: [
        { target: 200, duration: '20s' },
        { target: 200, duration: '40s' },
      ],
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.01'],
    http_req_duration: ['p(99)<500'],
  },
};

export default function () {
  const key = `load-${__VU}-${__ITER}-${Date.now()}`;
  const res = http.post(
    'http://localhost:8080/events',
    JSON.stringify({ type: 'load.test', payload: { n: __ITER } }),
    { headers: { 'Content-Type': 'application/json', 'Idempotency-Key': key } }
  );
  check(res, { 'status is 202': (r) => r.status === 202 });
}
