import http from 'k6/http';
import { check, sleep } from 'k6';
import { BASE_URL, VEHICLE_ID, buildJsonHeaders, buildSummaryOutput, pickCity } from './common.js';

const BASELINE_VUS = Number(__ENV.BASELINE_VUS || 20);
const SPIKE_VUS = Number(__ENV.SPIKE_VUS || 500);
const WARMUP = __ENV.WARMUP || '10s';
const SPIKE_RAMP = __ENV.SPIKE_RAMP || '10s';
const SPIKE_HOLD = __ENV.SPIKE_HOLD || '45s';
const RECOVERY = __ENV.RECOVERY || '15s';
const COOLDOWN = __ENV.COOLDOWN || '10s';
const MIN_RPS = __ENV.MIN_RPS || '100';

export const options = {
  stages: [
    { duration: WARMUP, target: BASELINE_VUS },
    { duration: SPIKE_RAMP, target: SPIKE_VUS },
    { duration: SPIKE_HOLD, target: SPIKE_VUS },
    { duration: RECOVERY, target: BASELINE_VUS },
    { duration: COOLDOWN, target: 0 },
  ],
  thresholds: {
    'http_req_duration{type:read}': ['p(95)<500'],
    'http_req_duration{type:write}': ['p(95)<1000'],
    http_req_failed: ['rate<0.01'],
    http_reqs: [`rate>${MIN_RPS}`],
  },
};

export default function () {
  const ville = pickCity(__VU, __ITER);
  const searchRes = http.get(
    `${BASE_URL}/api/vehicles/search?ville=${encodeURIComponent(ville)}&page=0&size=20`,
    { tags: { name: 'GET_vehicles_search', type: 'read' } },
  );
  check(searchRes, { 'search 200': (r) => r.status === 200 });

  if (__ITER % 4 === 0) {
    const quoteRes = http.post(
      `${BASE_URL}/api/reservations/quote`,
      JSON.stringify({
        vehicleId: VEHICLE_ID,
        dateDebut: '2027-06-10',
        dateFin: '2027-06-13',
        options: ['GPS'],
      }),
      {
        headers: buildJsonHeaders(null),
        tags: { name: 'POST_reservations_quote', type: 'write' },
      },
    );
    check(quoteRes, { 'quote 200': (r) => r.status === 200 });
  }

  sleep(0.2);
}

export function handleSummary(data) {
  return buildSummaryOutput(
    'scenario-4-spike',
    'Scénario 4 — Spike Test (montée brutale à 500 VUs)',
    data,
  );
}
