/* PNW Trail Finder UI. Talks to POST /api/search and GET /api/trails. */

const $ = (id) => document.getElementById(id);

/* Every example exercises a different part of the extractor, so the chain visual
   changes shape between them rather than always pruning at the same stage. */
const EXAMPLES = [
  'day hike under 6 miles near Snoqualmie Pass this weekend, no snow, dog friendly, my Civic has to make it',
  'snow free lake hike under 8 miles on Saturday',
  'waterfall walk within 1 hour of Seattle, easy, bringing the dog',
  'summit view under 3000 ft of gain, dry, no closures, I have a 4x4',
  'old growth and river, no permit, mellow, leaving the dog at home',
  'wildflower meadows near Mount Rainier tomorrow, under 10 miles',
  'fire lookout under 5 miles, snow free, no closures, driving my Subaru',
  'waterfalls in the Columbia River Gorge on Sunday, under 5 miles, no permit',
  'lake hike in the North Cascades, snow melted out, my sedan has to get there',
];

const STAGE_LABEL = {
  CATALOG: 'catalog', ALERTS: 'alerts', ROAD: 'road', SNOW: 'snow', WEATHER: 'weather',
};

/* ── helpers ─────────────────────────────────────────────── */

const esc = (v) => String(v ?? '').replace(/[&<>"']/g, (c) =>
  ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));

const iso = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

const prettyDate = (s) => {
  if (!s) return '—';
  const [y, m, d] = s.split('-').map(Number);
  return new Date(y, m - 1, d).toLocaleDateString(undefined,
    { weekday: 'short', month: 'short', day: 'numeric', year: 'numeric' });
};

const titleCase = (s) => String(s ?? '').replace(/_/g, ' ').toLowerCase()
  .replace(/\b\w/g, (c) => c.toUpperCase());

/* ── tabs ────────────────────────────────────────────────── */

document.querySelectorAll('.tab').forEach((tab) => {
  tab.addEventListener('click', () => {
    document.querySelectorAll('.tab').forEach((t) => t.classList.toggle('is-active', t === tab));
    $('view-search').hidden = tab.dataset.view !== 'search';
    $('view-catalog').hidden = tab.dataset.view !== 'catalog';
    if (tab.dataset.view === 'catalog') loadCatalog();
  });
});

/* ── query form ──────────────────────────────────────────── */

$('asOf').value = iso(new Date());

$('example-chips').innerHTML = EXAMPLES
  .map((q, i) => `<button type="button" class="chip" data-i="${i}">${esc(q.length > 46 ? q.slice(0, 44) + '…' : q)}</button>`)
  .join('');

$('example-chips').addEventListener('click', (e) => {
  const chip = e.target.closest('.chip');
  if (!chip) return;
  $('query').value = EXAMPLES[chip.dataset.i];
  countChars();
  $('search-form').requestSubmit();
});

const countChars = () => { $('char-n').textContent = $('query').value.length; };
$('query').addEventListener('input', countChars);

// Ctrl/Cmd+Enter submits from inside the textarea.
$('query').addEventListener('keydown', (e) => {
  if (e.key === 'Enter' && (e.ctrlKey || e.metaKey)) {
    e.preventDefault();
    $('search-form').requestSubmit();
  }
});

$('show-checks').addEventListener('change', () => {
  document.querySelectorAll('.checks').forEach((el) => { el.hidden = !$('show-checks').checked; });
});

$('search-form').addEventListener('submit', async (e) => {
  e.preventDefault();
  const query = $('query').value.trim();
  if (!query) { $('query').focus(); return; }

  const body = { query, limit: Number($('limit').value) || 5 };
  if ($('asOf').value) body.asOf = $('asOf').value;

  setLoading(true);
  $('error').hidden = true;
  try {
    const res = await fetch('/api/search', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    const text = await res.text();
    if (!res.ok) throw new Error(`${res.status} ${res.statusText}\n${text}`);
    render(JSON.parse(text));
  } catch (err) {
    showError(err);
  } finally {
    setLoading(false);
  }
});

function setLoading(on) {
  $('run').disabled = on;
  $('run').classList.toggle('is-loading', on);
  $('run').querySelector('.btn-text').textContent = on ? 'Running' : 'Search';
}

function showError(err) {
  const el = $('error');
  el.textContent = `Request failed — ${err.message}\n\nIs the service running? mvn spring-boot:run`;
  el.hidden = false;
  $('results').hidden = true;
  $('empty-state').hidden = false;
}

/* ── render a search result ──────────────────────────────── */

function render(r) {
  $('empty-state').hidden = true;
  $('results').hidden = false;

  $('extractor-name').textContent = r.extractor ?? '—';
  $('target-date').textContent = prettyDate(r.targetDate);

  fillConstraints($('hard-list'), r.hardConstraints, 'hard', 'no hard constraints — nothing can be rejected');
  fillConstraints($('soft-list'), r.softConstraints, 'soft', 'no preferences — order falls back to drive time');

  renderChain(r.diagnostics ?? {});
  renderTrails(r.results ?? []);
  renderRejected(r.rejected ?? []);

  $('raw-json').textContent = JSON.stringify(r, null, 2);
  $('results').scrollIntoView({ behavior: 'smooth', block: 'start' });
}

function fillConstraints(ul, items, cls, emptyMsg) {
  ul.className = `constraint-list ${cls}`;
  ul.innerHTML = (items?.length)
    ? items.map((c) => `<li>${esc(c)}</li>`).join('')
    : `<li class="none">${esc(emptyMsg)}</li>`;
}

function renderChain(d) {
  const size = d.catalogSize ?? 0;
  $('d-catalog').textContent = size;
  $('d-performed').textContent = d.lookupsPerformed ?? 0;
  $('d-avoided').textContent = d.lookupsAvoided ?? 0;

  const stages = d.stages ?? [];
  const ran = new Set(stages.map((s) => s.stage));
  const scale = Math.max(size, ...stages.map((s) => s.candidatesIn ?? 0), 1);

  // Show every domain in cost order, so a source nobody asked about is visibly skipped.
  const rows = Object.keys(STAGE_LABEL).map((name) => {
    const s = stages.find((x) => x.stage === name);
    if (!s) {
      return `<div class="stage">
        <div class="stage-name"><b>${STAGE_LABEL[name]}</b></div>
        <div class="bar"></div>
        <div class="stage-skip">not asked about — never queried</div>
      </div>`;
    }
    const cut = (s.candidatesIn ?? 0) - (s.candidatesOut ?? 0);
    return `<div class="stage">
      <div class="stage-name"><b>${STAGE_LABEL[name]}</b><span class="stage-cost">cost ${s.cost}</span></div>
      <div class="bar">
        <div class="bar-in" style="width:${(s.candidatesIn / scale) * 100}%"></div>
        <div class="bar-out" style="width:${(s.candidatesOut / scale) * 100}%"></div>
      </div>
      <div class="stage-nums">
        ${s.candidatesIn} → <span class="kept">${s.candidatesOut}</span>
        ${cut > 0 ? `<span class="cut">(−${cut})</span>` : ''}
        · ${s.lookups} lookup${s.lookups === 1 ? '' : 's'}
      </div>
    </div>`;
  });

  $('chain').innerHTML = rows.join('');

  const skipped = Object.keys(STAGE_LABEL).filter((n) => !ran.has(n)).map((n) => STAGE_LABEL[n]);
  const avoided = d.lookupsAvoided ?? 0;
  $('chain-note').textContent = skipped.length
    ? `${skipped.join(', ')} never ran — the query asked nothing they could answer. ${avoided} per-trail lookups avoided versus querying every source for every trail.`
    : `Every source was consulted. ${avoided} per-trail lookups still avoided by pruning cheap-first.`;
}

function renderTrails(results) {
  $('result-count').textContent = results.length;
  $('no-results').hidden = results.length > 0;

  const top = Math.max(...results.map((r) => r.score ?? 0), 0);

  $('trail-list').innerHTML = results.map((r, i) => {
    const t = r.trail ?? {};
    const pct = top > 0 ? ((r.score ?? 0) / top) * 100 : 0;

    const stats = [
      `<span class="stat"><b>${fmt(t.roundTripMiles)}</b> mi</span>`,
      `<span class="stat"><b>${num(t.elevationGainFt)}</b> ft gain</span>`,
      `<span class="stat">high pt <b>${num(t.highPointElevationFt)}</b> ft</span>`,
      `<span class="stat"><b>${t.driveMinutesFromSeattle ?? '—'}</b> min drive</span>`,
      t.dogsAllowed ? '<span class="stat yes">dogs ok</span>' : '<span class="stat no">no dogs</span>',
      t.permitRequired ? '<span class="stat no">permit required</span>' : '<span class="stat yes">no permit</span>',
      t.roadId ? `<span class="stat">road <b>${esc(t.roadId)}</b></span>` : '',
    ].join('');

    const prefs = (r.matchedPreferences ?? []).length
      ? `<div class="prefs">${r.matchedPreferences.map((p) => `<span class="pref">${esc(p)}</span>`).join('')}</div>`
      : '';

    const checks = (r.checks ?? []).length ? `
      <div class="checks"${$('show-checks').checked ? '' : ' hidden'}>
        <table>
          <thead><tr><th></th><th>Constraint checked</th><th>Observed</th><th>Source</th></tr></thead>
          <tbody>${r.checks.map((c) => `
            <tr>
              <td class="c-mark ${c.satisfied ? 'ok' : 'bad'}">${c.satisfied ? '✓' : '✗'}</td>
              <td>${esc(c.constraint)}</td>
              <td class="c-obs">${esc(c.observed)}</td>
              <td class="c-src">${esc(c.source)}</td>
            </tr>`).join('')}
          </tbody>
        </table>
      </div>` : '';

    return `<article class="trail">
      <div class="trail-top">
        <div class="rank">${i + 1}</div>
        <div class="trail-main">
          <div class="trail-name">${esc(t.name)}</div>
          <div class="trail-sub">${esc(t.region)} · ${esc(titleCase(t.agency))}${
            (t.features ?? []).length ? ' · ' + t.features.map((f) => esc(titleCase(f))).join(', ') : ''}</div>
          <div class="stats">${stats}</div>
          ${prefs}
        </div>
        <div class="score">
          <div class="score-val">${fmt(r.score)}</div>
          <div class="score-lbl">score</div>
          <div class="score-bar"><i style="width:${pct}%"></i></div>
        </div>
      </div>
      ${checks}
    </article>`;
  }).join('');
}

function renderRejected(rejected) {
  $('rejected-count').textContent = rejected.length;
  $('rejected-block').hidden = rejected.length === 0;
  $('rejected-body').innerHTML = rejected.map((r) => {
    const c = r.failedCheck ?? {};
    return `<tr>
      <td>${esc(r.trailName ?? r.trailId)}</td>
      <td><span class="stage-tag">${esc(STAGE_LABEL[r.stage] ?? r.stage)}</span></td>
      <td>${esc(c.constraint ?? '—')}</td>
      <td class="obs-fail">${esc(c.observed ?? '—')}</td>
      <td class="src">${esc(c.source ?? '—')}</td>
    </tr>`;
  }).join('');
}

const num = (v) => (v == null ? '—' : Number(v).toLocaleString());
const fmt = (v) => (v == null ? '—' : Number(v).toFixed(1).replace(/\.0$/, ''));

/* ── catalog tab ─────────────────────────────────────────── */

let catalog = null;
let sortKey = 'name';
let sortAsc = true;

async function loadCatalog() {
  if (catalog) return;
  try {
    const res = await fetch('/api/trails');
    if (!res.ok) throw new Error(`${res.status} ${res.statusText}`);
    catalog = await res.json();
    $('catalog-count').textContent = `— ${catalog.length} trails`;
    drawCatalog();
  } catch (err) {
    $('catalog-body').innerHTML =
      `<tr><td colspan="10" class="obs-fail">Could not load /api/trails — ${esc(err.message)}</td></tr>`;
  }
}

function drawCatalog() {
  const q = $('catalog-filter').value.trim().toLowerCase();
  const rows = catalog
    .filter((t) => !q || `${t.name} ${t.region} ${t.agency}`.toLowerCase().includes(q))
    .sort((a, b) => {
      const x = a[sortKey], y = b[sortKey];
      const cmp = typeof x === 'string' ? x.localeCompare(y) : (x === y ? 0 : (x > y ? 1 : -1));
      return sortAsc ? cmp : -cmp;
    });

  $('catalog-body').innerHTML = rows.map((t) => `<tr>
    <td>${esc(t.name)}</td>
    <td>${esc(t.region)}</td>
    <td>${esc(titleCase(t.agency))}</td>
    <td class="num">${fmt(t.roundTripMiles)}</td>
    <td class="num">${num(t.elevationGainFt)}</td>
    <td class="num">${num(t.highPointElevationFt)}</td>
    <td class="num">${t.driveMinutesFromSeattle ?? '—'}</td>
    <td>${t.dogsAllowed ? '✓' : '—'}</td>
    <td>${t.permitRequired ? 'required' : '—'}</td>
    <td class="feat">${(t.features ?? []).map((f) => esc(f.toLowerCase())).join(', ')}</td>
  </tr>`).join('') || '<tr><td colspan="10" class="muted">No trails match that filter.</td></tr>';

  document.querySelectorAll('.sortable th[data-sort]').forEach((th) => {
    th.classList.toggle('sorted', th.dataset.sort === sortKey);
    th.classList.toggle('asc', th.dataset.sort === sortKey && sortAsc);
  });
}

document.querySelectorAll('.sortable th[data-sort]').forEach((th) => {
  th.addEventListener('click', () => {
    const key = th.dataset.sort;
    sortAsc = key === sortKey ? !sortAsc : true;
    sortKey = key;
    drawCatalog();
  });
});

$('catalog-filter').addEventListener('input', drawCatalog);
