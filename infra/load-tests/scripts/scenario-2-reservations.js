import http from 'k6/http';
import { check, sleep } from 'k6';
import {
  BASE_URL,
  VEHICLE_ID,
  authenticate,
  buildJsonHeaders,
  buildSummaryOutput,
  futureDateWindow,
} from './common.js';

const RAMP_UP = __ENV.RAMP_UP || '20s';
const PLATEAU = __ENV.PLATEAU || '1m';
const RAMP_DOWN = __ENV.RAMP_DOWN || '20s';
const TARGET_VUS = Number(__ENV.TARGET_VUS || 50);

export const options = {
  stages: [
    { duration: RAMP_UP, target: TARGET_VUS },
    { duration: PLATEAU, target: TARGET_VUS },
    { duration: RAMP_DOWN, target: 0 },
  ],
  thresholds: {
    http_req_duration: ['p(95)<1000'],
    http_req_failed: ['rate<0.01'],
  },
};

export function setup() {
  return { token: authenticate() };
}

export default function (data) {
  const { dateDebut, dateFin } = futureDateWindow(__VU, __ITER);
  const payload = JSON.stringify({
    vehicleId: VEHICLE_ID + ((__VU + __ITER) % 10),
    dateDebut,
    dateFin,
    lieuPriseEnCharge: 'Aéroport Mohammed V, Casablanca',
    lieuRetour: 'Aéroport Mohammed V, Casablanca',
    options: ['GPS'],
  });

  const res = http.post(`${BASE_URL}/api/reservations`, payload, {
    headers: buildJsonHeaders(data.token),
    tags: { name: 'POST_reservations', type: 'write' },
  });

  check(res, {
    'status 201': (r) => r.status === 201,
    'code réservation présent': (r) => Boolean(r.json('code')),
  });

  sleep(0.3);
}

export function handleSummary(data) {
  return buildSummaryOutput(
    'scenario-2-reservations',
    'Scénario 2 — 50 VUs sur POST /api/reservations',
    data,
  );
}
