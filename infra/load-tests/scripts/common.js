import http from 'k6/http';

export const BASE_URL = __ENV.BASE_URL || 'https://staging.locavite.ma';
export const AUTH_EMAIL = __ENV.AUTH_EMAIL || 'client@locavite.ma';
export const AUTH_PASSWORD = __ENV.AUTH_PASSWORD || 'Client123!';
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

function fmtNum(val, digits = 2) {
  return typeof val === 'number' && Number.isFinite(val) ? val.toFixed(digits) : '0.00';
}

function escapeHtml(str) {
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

/**
 * Génère un rapport HTML autonome avec graphiques SVG (latences + seuils)
 * ainsi qu'un export JSON exploitable en CI.
 */
export function buildSummaryOutput(scenarioId, title, data) {
  const metrics = data.metrics || {};
  const duration = (metrics.http_req_duration && metrics.http_req_duration.values) || {};
  const reqs = (metrics.http_reqs && metrics.http_reqs.values) || {};
  const failed = (metrics.http_req_failed && metrics.http_req_failed.values) || {};
  const checks = (metrics.checks && metrics.checks.values) || {};
  const vusMax = (metrics.vus_max && metrics.vus_max.values) || {};

  const avgMs = duration.avg || 0;
  const medMs = duration.med || 0;
  const p90Ms = duration['p(90)'] || 0;
  const p95Ms = duration['p(95)'] || 0;
  const maxMs = duration.max || 0;
  const totalReqs = reqs.count || 0;
  const rps = reqs.rate || 0;
  const errRatePct = (failed.rate || 0) * 100;
  const checkPassPct = totalReqs > 0 && checks.passes !== undefined
    ? ((checks.passes / Math.max(1, checks.passes + (checks.fails || 0))) * 100)
    : 100;

  const thresholdEntries = Object.entries(metrics)
    .filter(([, m]) => m.thresholds && Object.keys(m.thresholds).length > 0)
    .flatMap(([metricName, m]) =>
      Object.entries(m.thresholds).map(([expr, th]) => ({
        metricName,
        expr,
        ok: Boolean(th.ok),
      })),
    );

  const allOk = thresholdEntries.every((t) => t.ok);
  const bars = [
    { label: 'Moyenne', value: avgMs, color: '#3b82f6' },
    { label: 'Médiane (P50)', value: medMs, color: '#0ea5e9' },
    { label: 'P90', value: p90Ms, color: '#f59e0b' },
    { label: 'P95', value: p95Ms, color: allOk ? '#10b981' : '#ef4444' },
    { label: 'Max', value: maxMs, color: '#6366f1' },
  ];
  const maxBar = Math.max(...bars.map((b) => b.value), 1);

  const svgBars = bars
    .map((b, idx) => {
      const x = 40 + idx * 115;
      const barHeight = Math.max(4, Math.round((b.value / maxBar) * 150));
      const y = 180 - barHeight;
      return `
        <rect x="${x}" y="${y}" width="64" height="${barHeight}" rx="6" fill="${b.color}" />
        <text x="${x + 32}" y="${y - 6}" text-anchor="middle" font-size="11" fill="#0f172a" font-weight="600">${fmtNum(b.value, 1)} ms</text>
        <text x="${x + 32}" y="202" text-anchor="middle" font-size="11" fill="#475569">${escapeHtml(b.label)}</text>`;
    })
    .join('\n');

  const thresholdsRows = thresholdEntries
    .map(
      (t) => `
      <tr>
        <td><code>${escapeHtml(t.metricName)}</code></td>
        <td><code>${escapeHtml(t.expr)}</code></td>
        <td><span class="badge ${t.ok ? 'ok' : 'fail'}">${t.ok ? 'PASS' : 'FAIL'}</span></td>
      </tr>`,
    )
    .join('\n');

  const html = `<!DOCTYPE html>
<html lang="fr">
<head>
  <meta charset="utf-8" />
  <title>LocaVite k6 — ${escapeHtml(title)}</title>
  <style>
    body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; background: #f8fafc; color: #0f172a; margin: 0; padding: 24px; }
    .container { max-width: 980px; margin: 0 auto; background: #fff; border: 1px solid #e2e8f0; border-radius: 14px; padding: 24px; box-shadow: 0 4px 16px rgba(15, 23, 42, 0.05); }
    h1 { margin: 0 0 6px; font-size: 22px; }
    .subtitle { color: #475569; margin: 0 0 20px; font-size: 14px; }
    .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(170px, 1fr)); gap: 12px; margin-bottom: 24px; }
    .kpi { border: 1px solid #e2e8f0; border-radius: 10px; padding: 12px 14px; background: #f8fafc; }
    .kpi-label { font-size: 12px; color: #64748b; text-transform: uppercase; letter-spacing: .04em; }
    .kpi-value { font-size: 22px; font-weight: 700; margin-top: 4px; }
    .chart-box { border: 1px solid #e2e8f0; border-radius: 10px; padding: 16px; margin-bottom: 24px; background: #ffffff; }
    table { width: 100%; border-collapse: collapse; font-size: 14px; }
    th, td { text-align: left; padding: 10px 12px; border-bottom: 1px solid #e2e8f0; }
    th { background: #f1f5f9; color: #334155; }
    .badge { display: inline-block; padding: 3px 10px; border-radius: 999px; font-size: 12px; font-weight: 700; }
    .badge.ok { background: #dcfce7; color: #166534; }
    .badge.fail { background: #fee2e2; color: #991b1b; }
  </style>
</head>
<body>
  <div class="container">
    <h1>Rapport de Test de Charge — ${escapeHtml(title)}</h1>
    <p class="subtitle">Cible : <code>${escapeHtml(BASE_URL)}</code> · VUs max : ${fmtNum(vusMax.max || 0, 0)} · Statut global : <span class="badge ${allOk ? 'ok' : 'fail'}">${allOk ? 'SEUILS RESPECTÉS' : 'SEUIL DÉPASSÉ'}</span></p>
    <div class="kpi-grid">
      <div class="kpi"><div class="kpi-label">Latence P95</div><div class="kpi-value">${fmtNum(p95Ms, 2)} ms</div></div>
      <div class="kpi"><div class="kpi-label">Débit moyen</div><div class="kpi-value">${fmtNum(rps, 1)} req/s</div></div>
      <div class="kpi"><div class="kpi-label">Taux d'erreur</div><div class="kpi-value">${fmtNum(errRatePct, 3)} %</div></div>
      <div class="kpi"><div class="kpi-label">Requêtes totales</div><div class="kpi-value">${fmtNum(totalReqs, 0)}</div></div>
      <div class="kpi"><div class="kpi-label">Checks OK</div><div class="kpi-value">${fmtNum(checkPassPct, 2)} %</div></div>
    </div>
    <div class="chart-box">
      <h2 style="margin: 0 0 12px; font-size: 16px;">Distribution des latences HTTP (ms)</h2>
      <svg viewBox="0 0 640 220" width="100%" height="220" role="img" aria-label="Latences HTTP">
        <line x1="25" y1="180" x2="615" y2="180" stroke="#cbd5e1" stroke-width="1.5" />
        ${svgBars}
      </svg>
    </div>
    <h2 style="margin: 0 0 10px; font-size: 16px;">Validation des seuils (Thresholds)</h2>
    <table>
      <thead><tr><th>Métrique</th><th>Seuil</th><th>Résultat</th></tr></thead>
      <tbody>${thresholdsRows || '<tr><td colspan="3">Aucun seuil défini</td></tr>'}</tbody>
    </table>
  </div>
</body>
</html>`;

  return {
    [`${RESULTS_DIR}/${scenarioId}-report.html`]: html,
    [`${RESULTS_DIR}/${scenarioId}-summary.json`]: JSON.stringify(data, null, 2),
  };
}
