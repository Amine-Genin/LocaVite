import http from 'k6/http';

export const BASE_URL = __ENV.BASE_URL || 'https://staging.locavite.ma';
export const AUTH_EMAIL = __ENV.AUTH_EMAIL || '';
export const AUTH_PASSWORD = __ENV.AUTH_PASSWORD || '';
export const VEHICLE_ID = Number(__ENV.VEHICLE_ID || 1);
export const RESERVATION_ID = Number(__ENV.RESERVATION_ID || 1);
export const RESULTS_DIR = __ENV.RESULTS_DIR || 'infra/load-tests/results';

const DEFAULT_CITIES = ['Casablanca', 'Rabat', 'Marrakech', 'Tanger', 'Agadir'];

export function pickCity(vu, iter) {
  return DEFAULT_CITIES[(vu + iter) % DEFAULT_CITIES.length];
}

export function buildJsonHeaders(token, extra = {}) {
  const headers = {
    'Content-Type': 'application/json',
    Accept: 'application/json',
    ...extra,
  };
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }
  return headers;
}

export function randomIdempotencyKey(prefix, vu, iter) {
  const rand = Math.floor(Math.random() * 1e9).toString(36);
  return `${prefix}-${vu}-${iter}-${Date.now()}-${rand}`;
}

export function futureDateWindow(vu, iter) {
  const base = new Date('2027-02-01T00:00:00Z');
  const offsetDays = ((vu - 1) * 30 + (iter % 10) * 3) % 360;
  const start = new Date(base.getTime() + offsetDays * 86400000);
  const end = new Date(start.getTime() + 2 * 86400000);
  return {
    dateDebut: start.toISOString().slice(0, 10),
    dateFin: end.toISOString().slice(0, 10),
  };
}

export function authenticate() {
  if (__ENV.PRE_AUTH_TOKEN) {
    return __ENV.PRE_AUTH_TOKEN;
  }
  if (!AUTH_EMAIL || !AUTH_PASSWORD) {
    throw new Error(
      'Variables AUTH_EMAIL et AUTH_PASSWORD (ou PRE_AUTH_TOKEN) requises pour les scénarios authentifiés.',
    );
  }

  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ email: AUTH_EMAIL, password: AUTH_PASSWORD }),
    { headers: buildJsonHeaders(null), tags: { name: 'auth_login' } },
  );

  if (res.status !== 200) {
    throw new Error(`Échec d'authentification sur ${BASE_URL}/api/auth/login (HTTP ${res.status})`);
  }

  const body = res.json();
  if (!body || !body.accessToken) {
    throw new Error('Réponse /api/auth/login dépourvue de accessToken');
  }
  return body.accessToken;
}

function escapeAttr(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

/**
 * Génère un rapport HTML léger (déléguant le rendu CSS/SVG à report.css et report.js
 * pour éviter toute duplication inter-rapports) ainsi qu'un export JSON pour la CI.
 */
export function buildSummaryOutput(scenarioId, title, data) {
  const m = data.metrics || {};
  const compactMetrics = {
    http_req_duration: m.http_req_duration,
    http_reqs: m.http_reqs,
    http_req_failed: m.http_req_failed,
    checks: m.checks,
    vus_max: m.vus_max,
  };
  const safeJson = JSON.stringify({
    scenarioId,
    title,
    baseUrl: BASE_URL,
    summary: { metrics: compactMetrics },
  }).replace(/<\//g, '<\\/');
  const safeTitle = escapeAttr(title);

  const html =
    `<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8" />` +
    `<title>LocaVite k6 — ${safeTitle}</title>` +
    `<link rel="stylesheet" href="report.css" /></head>` +
    `<body><main id="app" class="container"></main>` +
    `<script id="k6-summary" type="application/json">${safeJson}</script>` +
    `<script src="report.js"></script></body></html>\n`;

  return {
    [`${RESULTS_DIR}/${scenarioId}-report.html`]: html,
    [`${RESULTS_DIR}/${scenarioId}-summary.json`]: JSON.stringify(data, null, 2),
  };
}
