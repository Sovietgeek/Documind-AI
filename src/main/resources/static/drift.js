'use strict';

const driftDesk = (() => {
  const outcomes = {
    PATH: 'Different paths', METHOD: 'Different HTTP methods',
    METHOD_AND_PATH: 'Different methods and paths', MATCH: 'Routes agree',
    PARTIAL_IMPORT: 'Incomplete snapshot', UNRESOLVED_PAIR: 'Missing or ambiguous evidence',
    PATH_PATTERN: 'Path pattern needs interpretation',
  };
  let endpoint, revision, latest, detail, locationLabel, preview, checks;
  const stateName = state => state.replaceAll('_', ' ').toLowerCase();
  const routeName = route => route.verb + ' ' + route.path;

  async function load(base, selected, editable, snapshot, describe, show) {
    endpoint = base + '/drift';
    revision = Number(selected);
    latest = editable;
    detail = snapshot;
    locationLabel = describe;
    preview = show;
    $('bindRoutes').hidden = !latest;
    await refresh();
  }

  async function refresh() {
    checks = await api(endpoint);
    $('reviewFilter').value = '';
    render();
    const history = $('reviewHistory');
    history.replaceChildren();
    for (const row of checks) {
      const event = '#' + row.revisionId + ' · ' + row.guideLabel + ' · ' + stateName(row.state);
      const note = row.reason ? ' · ' + row.reason : '';
      const time = (row.reviewedAt || row.checkedAt).replace('T', ' ').slice(0, 19);
      add(history, 'li', event + note + ' · ' + time + (row.retired ? ' · retired pair' : ''));
    }
    if (!checks.length) add(history, 'li', 'No checks yet.');
  }

  async function save(path, body) {
    try {
      await api(endpoint + path, {
        method: 'POST', headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ revision, ...body }),
      });
      await refresh();
    } catch (error) {
      $('reviewNotice').textContent = error.message;
    }
  }

  function render() {
    const rows = checks.filter(row => row.revisionId === revision && !row.retired);
    const count = rows.filter(row => row.state === 'NEEDS_REVIEW').length;
    $('reviewNotice').textContent = (latest ? 'Current snapshot' : 'Historical snapshot · read only') +
      ' · ' + count + ' awaiting review · ' + rows.length + ' paired';
    const findings = $('findings');
    findings.replaceChildren();
    const filter = $('reviewFilter').value;
    for (const row of rows) {
      if (filter && filter !== row.state) continue;
      renderFinding(findings, row);
    }
    if (!findings.children.length) {
      add(findings, 'p', rows.length ? 'No checks in this filter.' : 'No active pairs for this snapshot.');
    }
    coverage(rows);
  }

  function renderFinding(parent, row) {
    const card = add(parent, 'article', '');
    card.dataset.state = row.state;
    add(card, 'small', stateName(row.state) + ' · ' + outcomes[row.outcome]);
    add(card, 'h4', row.guideLabel + ' · ' + row.handler);
    for (const [label, id] of [['Guide', row.guideId], ['Code', row.codeId]]) {
      const route = detail.routes.find(entry => entry.id === id);
      const text = route ? (route.issue || routeName(route)) + ' · ' + locationLabel(route) : 'Unresolved';
      add(card, 'p', label + ' · ' + text);
    }
    const inspect = add(card, 'button', 'Inspect lines');
    inspect.onclick = () => run(async () => {
      await preview('guide', row.guideId);
      await preview('code', row.codeId);
      $('guideChoice').focus();
    });
    const decision = checks.find(check => check.bindingId === row.bindingId &&
      check.revisionId <= revision && check.reason && check.state === row.state);
    if (decision) add(card, 'p', 'Decision from #' + decision.revisionId + ' · ' + decision.reason);
    if (['PATH', 'METHOD', 'METHOD_AND_PATH'].includes(row.outcome)) {
      const draft = add(card, 'button', 'Explain & draft');
      draft.className = 'draftButton';
      const box = add(card, 'div', '');
      box.className = 'draftOutput';
      draft.onclick = () => run(async () => {
        box.replaceChildren();
        add(box, 'p', 'Preparing a read-only draft…');
        try {
          const result = await api(endpoint + '/checks/' + row.id + '/draft', { method: 'POST' });
          box.replaceChildren();
          add(box, 'small', result.generated ? 'AI draft · verify before use' : 'Rule-based fallback');
          add(box, 'p', result.explanation);
          add(box, 'pre', 'Guide     ' + result.before + '\nSpring    ' + result.replacement);
          add(box, 'p', 'Use the Spring route only for direct calls. Check gateway aliases first.');
        } catch (error) {
          box.textContent = error.message;
        }
      });
    }
    if (!latest) return;
    const retire = add(card, 'button', 'Retire pair');
    retire.onclick = () => {
      if (confirm('Stop future checks for this pair? Previous decisions stay in history.')) {
        run(() => save('/bindings/' + row.bindingId + '/retire', {}));
      }
    };
    if (row.state !== 'NEEDS_REVIEW') return;
    add(card, 'p', 'Verify release alignment and gateway rewrites before confirming.');
    const form = add(card, 'form', '');
    const reason = add(form, 'input', '');
    reason.placeholder = 'Reason for this decision';
    reason.setAttribute('aria-label', reason.placeholder);
    reason.required = true;
    reason.maxLength = 500;
    add(form, 'button', 'Confirm').value = 'CONFIRMED';
    add(form, 'button', 'Dismiss').value = 'DISMISSED';
    form.onsubmit = event => {
      event.preventDefault();
      const body = { decision: event.submitter.value, reason: reason.value.trim() };
      run(() => save('/checks/' + row.id + '/reviews', body));
    };
  }

  function coverage(rows) {
    const paired = new Set(rows.flatMap(row => [row.guideId, row.codeId]));
    const routes = detail.routes.filter(route => !route.issue);
    const keys = new Set(routes.map(route => route.kind + ' ' + routeName(route)));
    const gaps = routes.filter(route => !paired.has(route.id) &&
      !keys.has((route.kind === 'CODE' ? 'GUIDE ' : 'CODE ') + routeName(route)));
    const partial = detail.files.some(file => file.issue) || detail.routes.some(route => route.issue);
    $('coverageCount').textContent = 'Possible coverage gaps · ' + gaps.length + (partial ? ' · incomplete scan' : '');
    const list = $('gaps');
    list.replaceChildren();
    add(list, 'p', 'Unpaired routes without an exact counterpart. Check aliases and omitted files before drawing conclusions.');
    for (const route of gaps) {
      const label = route.kind === 'CODE' ? 'Possibly undocumented' : 'Possibly outdated';
      add(list, 'p', label + ' · ' + routeName(route) + ' · ' + locationLabel(route));
    }
  }

  $('bindRoutes').onclick = () => {
    const guideId = Number($('guideChoice').value);
    const codeId = Number($('codeChoice').value);
    if (!guideId || !codeId) {
      $('reviewNotice').textContent = 'Select both a guide and a handler above.';
      return;
    }
    run(() => save('/bindings', { guideId, codeId }));
  };
  $('reviewFilter').onchange = render;
  return { load };
})();
