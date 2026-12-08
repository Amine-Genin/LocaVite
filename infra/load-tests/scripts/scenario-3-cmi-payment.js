import http from 'k6/http';
import { check, sleep } from 'k6';
import {
  BASE_URL,
  RESERVATION_ID,
  authenticate,
  buildJsonHeaders,
  buildSummaryOutput,
  randomIdempotencyKey,
} from './common.js';

const RAMP_UP = __ENV.RAMP_UP || '15s';
const PLATEAU = __ENV.PLATEAU || '45s';
const RAMP_DOWN = __ENV.RAMP_DOWN || '15s';
const TARGET_VUS = Number(__ENV.TARGET_VUS || 20);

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
  const idempotencyKey = randomIdempotencyKey('cmi-load', __VU, __ITER);
  const payload = JSON.stringify({
    reservationId: RESERVATION_ID + ((__VU - 1) % 20),
    montant: 250.0,
    returnUrl: `${BASE_URL}/reservations/${RESERVATION_ID}/confirmation`,
  });

  const res = http.post(`${BASE_URL}/api/payments/cmi/initiate`, payload, {
    headers: buildJsonHeaders(data.token, { 'Idempotency-Key': idempotencyKey }),
    tags: { name: 'POST_payments_cmi_initiate', type: 'write' },
  });

  check(res, {
    'status 200': (r) => r.status === 200,
    'redirectUrl présente': (r) => Boolean(r.json('redirectUrl')),
  });

  sleep(0.3);
}

export function handleSummary(data) {
  return buildSummaryOutput(
    'scenario-3-cmi-payment',
    'Scénario 3 — 20 VUs sur POST /api/payments/cmi/initiate',
    data,
  );
}
