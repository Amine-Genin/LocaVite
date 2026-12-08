import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, buildSummaryOutput, pickCity } from './common.js';

const RAMP_UP = __ENV.RAMP_UP || '30s';
const PLATEAU = __ENV.PLATEAU || '1m';
const RAMP_DOWN = __ENV.RAMP_DOWN || '30s';
const TARGET_VUS = Number(__ENV.TARGET_VUS || 100);
const MIN_RPS = __ENV.MIN_RPS || '100';

export const options = {
  stages: [
    { duration: RAMP_UP, target: TARGET_VUS },
    { duration: PLATEAU, target: TARGET_VUS },
    { duration: RAMP_DOWN, target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
    http_reqs: [`rate>${MIN_RPS}`],
  },
};

export default function () {
  const ville = pickCity(__VU, __ITER);
  const res = http.get(
    `${BASE_URL}/api/vehicles/search?ville=${encodeURIComponent(ville)}&page=0&size=20`,
    { tags: { name: 'GET_vehicles_search', type: 'read' } },
  );

  check(res, {
    'status 200': (r) => r.status === 200,
    'payload paginated': (r) => {
      const json = r.json();
      return Boolean(json && Array.isArray(json.content));
    },
  });

  sleep(0.25);
}

export function handleSummary(data) {
  return buildSummaryOutput(
    'scenario-1-vehicle-search',
    'Scénario 1 — 100 VUs sur GET /api/vehicles/search',
    data,
  );
}
