(function () {
  const dataEl = document.getElementById('k6-summary');
  const root = document.getElementById('app');
  if (!dataEl || !root) return;

  const payload = JSON.parse(dataEl.textContent || '{}');
  const metrics = (payload.summary && payload.summary.metrics) || {};
  const duration = (metrics.http_req_duration && metrics.http_req_duration.values) || {};
  const reqs = (metrics.http_reqs && metrics.http_reqs.values) || {};
  const failed = (metrics.http_req_failed && metrics.http_req_failed.values) || {};
  const checks = (metrics.checks && metrics.checks.values) || {};
  const vusMax = (metrics.vus_max && metrics.vus_max.values) || {};

  const fmt = (v, d = 2) => (typeof v === 'number' && Number.isFinite(v) ? v.toFixed(d) : '0.00');
  const el = (tag, className, text) => {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text !== undefined) node.textContent = text;
    return node;
  };

  const thresholdEntries = Object.entries(metrics)
    .filter(([, m]) => m.thresholds && Object.keys(m.thresholds).length > 0)
    .flatMap(([metricName, m]) =>
      Object.entries(m.thresholds).map(([expr, th]) => ({ metricName, expr, ok: Boolean(th.ok) })),
    );
  const allOk = thresholdEntries.every((t) => t.ok);

  root.appendChild(el('h1', '', `Rapport de Test de Charge — ${payload.title || ''}`));
  const sub = el('p', 'subtitle');
  sub.append('Cible : ');
  sub.appendChild(el('code', '', payload.baseUrl || ''));
  sub.append(` · VUs max : ${fmt(vusMax.max || 0, 0)} · Statut global : `);
  sub.appendChild(el('span', `badge ${allOk ? 'ok' : 'fail'}`, allOk ? 'SEUILS RESPECTÉS' : 'SEUIL DÉPASSÉ'));
  root.appendChild(sub);

  const totalReqs = reqs.count || 0;
  const checkPassPct =
    totalReqs > 0 && checks.passes !== undefined
      ? (checks.passes / Math.max(1, checks.passes + (checks.fails || 0))) * 100
      : 100;

  const kpis = [
    ['Latence P95', `${fmt(duration['p(95)'] || 0)} ms`],
    ['Débit moyen', `${fmt(reqs.rate || 0, 1)} req/s`],
    ["Taux d'erreur", `${fmt((failed.rate || 0) * 100, 3)} %`],
    ['Requêtes totales', fmt(totalReqs, 0)],
    ['Checks OK', `${fmt(checkPassPct, 2)} %`],
  ];
  const grid = el('div', 'kpi-grid');
  kpis.forEach(([label, val]) => {
    const card = el('div', 'kpi');
    card.appendChild(el('div', 'kpi-label', label));
    card.appendChild(el('div', 'kpi-value', val));
    grid.appendChild(card);
  });
  root.appendChild(grid);

  const chartBox = el('div', 'chart-box');
  chartBox.appendChild(el('h2', 'chart-title', 'Distribution des latences HTTP (ms)'));
  const ns = 'http://www.w3.org/2000/svg';
  const svg = document.createElementNS(ns, 'svg');
  svg.setAttribute('viewBox', '0 0 640 220');
  svg.setAttribute('width', '100%');
  svg.setAttribute('height', '220');

  const axis = document.createElementNS(ns, 'line');
  axis.setAttribute('x1', '25');
  axis.setAttribute('y1', '180');
  axis.setAttribute('x2', '615');
  axis.setAttribute('y2', '180');
  axis.setAttribute('stroke', '#cbd5e1');
  axis.setAttribute('stroke-width', '1.5');
  svg.appendChild(axis);

  const bars = [
    { label: 'Moyenne', value: duration.avg || 0, color: '#3b82f6' },
    { label: 'Médiane (P50)', value: duration.med || 0, color: '#0ea5e9' },
    { label: 'P90', value: duration['p(90)'] || 0, color: '#f59e0b' },
    { label: 'P95', value: duration['p(95)'] || 0, color: allOk ? '#10b981' : '#ef4444' },
    { label: 'Max', value: duration.max || 0, color: '#6366f1' },
  ];
  const maxBar = Math.max(...bars.map((b) => b.value), 1);

  bars.forEach((b, idx) => {
    const x = 40 + idx * 115;
    const barHeight = Math.max(4, Math.round((b.value / maxBar) * 150));
    const y = 180 - barHeight;

    const rect = document.createElementNS(ns, 'rect');
    rect.setAttribute('x', String(x));
    rect.setAttribute('y', String(y));
    rect.setAttribute('width', '64');
    rect.setAttribute('height', String(barHeight));
    rect.setAttribute('rx', '6');
    rect.setAttribute('fill', b.color);
    svg.appendChild(rect);

    const valTxt = document.createElementNS(ns, 'text');
    valTxt.setAttribute('x', String(x + 32));
    valTxt.setAttribute('y', String(y - 6));
    valTxt.setAttribute('text-anchor', 'middle');
    valTxt.setAttribute('font-size', '11');
    valTxt.setAttribute('fill', '#0f172a');
    valTxt.setAttribute('font-weight', '600');
    valTxt.textContent = `${fmt(b.value, 1)} ms`;
    svg.appendChild(valTxt);

    const lblTxt = document.createElementNS(ns, 'text');
    lblTxt.setAttribute('x', String(x + 32));
    lblTxt.setAttribute('y', '202');
    lblTxt.setAttribute('text-anchor', 'middle');
    lblTxt.setAttribute('font-size', '11');
    lblTxt.setAttribute('fill', '#475569');
    lblTxt.textContent = b.label;
    svg.appendChild(lblTxt);
  });

  chartBox.appendChild(svg);
  root.appendChild(chartBox);

  root.appendChild(el('h2', 'table-title', 'Validation des seuils (Thresholds)'));
  const table = el('table');
  const thead = el('thead');
  const headRow = el('tr');
  ['Métrique', 'Seuil', 'Résultat'].forEach((h) => headRow.appendChild(el('th', '', h)));
  thead.appendChild(headRow);
  table.appendChild(thead);

  const tbody = el('tbody');
  thresholdEntries.forEach((t) => {
    const row = el('tr');
    const c1 = el('td');
    c1.appendChild(el('code', '', t.metricName));
    const c2 = el('td');
    c2.appendChild(el('code', '', t.expr));
    const c3 = el('td');
    c3.appendChild(el('span', `badge ${t.ok ? 'ok' : 'fail'}`, t.ok ? 'PASS' : 'FAIL'));
    row.append(c1, c2, c3);
    tbody.appendChild(row);
  });
  table.appendChild(tbody);
  root.appendChild(table);
})();
