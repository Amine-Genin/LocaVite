import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, VEHICLE_ID, buildJsonHeaders, buildSummaryOutput, pickCity } from './common.js';

const SOAK_VUS = Number(__ENV.SOAK_VUS || 200);
const SOAK_RAMP_UP = __ENV.SOAK_RAMP_UP || '2m';
const SOAK_DURATION = __ENV.SOAK_DURATION || '1h';
const SOAK_RAMP_DOWN = __ENV.SOAK_RAMP_DOWN || '2m';
const MIN_RPS = __ENV.MIN_RPS || '100';

export const options = {
  stages: [
    { duration: SOAK_RAMP_UP, target: SOAK_VUS },
    { duration: SOAK_DURATION, target: SOAK_VUS },
    { duration: SOAK_RAMP_DOWN, target: 0 },
  ],
  thresholds: {
    'http_req_duration{type:read}': ['p(95)<500'],
    'http_req_duration{type:write}': ['p(95)<1000'],
    http_req_failed: ['rate<0.01'],
    http_reqs: [`rate>${MIN_RPS}`],
  },
};

export default function () {
  const selector = __ITER % 10;

  if (selector < 7) {
    const ville = pickCity(__VU, __ITER);
    const res = http.get(
      `${BASE_URL}/api/vehicles/search?ville=${encodeURIComponent(ville)}&page=0&size=20`,
      { tags: { name: 'GET_vehicles_search', type: 'read' } },
    );
    check(res, { 'search 200': (r) => r.status === 200 });
  } else if (selector < 9) {
    const res = http.get(`${BASE_URL}/api/vehicles/${VEHICLE_ID}`, {
      tags: { name: 'GET_vehicle_detail', type: 'read' },
    });
    check(res, { 'detail 200': (r) => r.status === 200 });
  } else {
    const res = http.post(
      `${BASE_URL}/api/reservations/quote`,
      JSON.stringify({
        vehicleId: VEHICLE_ID,
        dateDebut: '2027-07-01',
        dateFin: '2027-07-05',
        options: ['GPS'],
      }),
      {
        headers: buildJsonHeaders(null),
        tags: { name: 'POST_reservations_quote', type: 'write' },
      },
    );
    check(res, { 'quote 200': (r) => r.status === 200 });
  }

  sleep(0.5);
}

export function handleSummary(data) {
  return buildSummaryOutput(
    'scenario-5-endurance',
    'Scénario 5 — Endurance / Soak Test (200 VUs sur 1h)',
    data,
  );
}
