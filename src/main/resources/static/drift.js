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
      workspaceNav.panel('driftDesk');
      $('reviewNav').scrollIntoView({ block: 'nearest' });
    } catch (error) {
      workspaceNav.panel('driftDesk');
      $('reviewNotice').textContent = error.message;
    }
  }

  function render() {
    const rows = checks.filter(row => row.revisionId === revision && !row.retired);
    const count = rows.filter(row => row.state === 'NEEDS_REVIEW').length;
    $('bindRoutes').hidden = !latest;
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
    const gaps = coverage(rows);
    dashboard(rows, gaps);
  }

  function originLinks(parent, origin) {
    const base = 'https://github.com/' + origin.repository;
    const line = add(parent, 'div', '');
    line.className = 'originLinks';
    const pull = origin.pullNumber;
    const link = add(line, 'a', origin.repository + (pull ? ' #' + pull : ''));
    link.href = base + (pull ? '/pull/' + pull : '');
    if (origin.commitSha) {
      const commit = add(line, 'a', origin.commitSha.slice(0, 12));
      commit.href = base + '/commit/' + origin.commitSha;
    }
    for (const anchor of line.querySelectorAll('a')) {
      anchor.target = '_blank';
      anchor.rel = 'noopener noreferrer';
    }
    if (pull) renderPullChanges(parent, origin, detail);
  }

  function dashboard(rows, gaps) {
    const panel = $('reviewDashboard');
    panel.replaceChildren();
    const origins = detail.origins || [];
    const hasPull = origins.some(origin => origin.pullNumber);
    add(panel, 'small', (latest ? 'CURRENT' : 'HISTORICAL') + ' · SNAPSHOT #' + revision);
    add(panel, 'h3', hasPull ? 'Pull request review' : 'Snapshot review');
    if (origins.length) {
      originLinks(panel, origins[0]);
      if (origins.length > 1) {
        const more = add(panel, 'details', '');
        add(more, 'summary', 'Other recent imports with identical sources');
        for (const origin of origins.slice(1)) originLinks(more, origin);
      }
    }
    const handlers = detail.routes.filter(route => route.kind === 'CODE' && !route.issue).length;
    const skipped = detail.files.filter(file => file.issue).length;
    const quantity = (count, name) => count + ' ' + name + (count === 1 ? '' : 's');
    add(panel, 'p', [quantity(detail.files.length, 'file'), quantity(handlers, 'handler'),
      quantity(rows.length, 'pair'), quantity(skipped, 'skipped file')].join(' · '));
    const grid = add(panel, 'div', '');
    grid.className = 'reviewMetrics';
    for (const [state, title] of [['NEEDS_REVIEW', 'Needs review'], ['CONFIRMED', 'To correct'],
        ['FIXED', 'Fixed'], ['UNKNOWN', 'Unresolved']]) {
      const button = add(grid, 'button', '');
      button.type = 'button';
      button.dataset.filter = state;
      button.setAttribute('aria-pressed', String($('reviewFilter').value === state));
      add(button, 'strong', rows.filter(row => row.state === state).length);
      add(button, 'span', title);
      button.onclick = () => {
        workspaceNav.panel('driftDesk');
        const filter = $('reviewFilter');
        filter.value = filter.value === state ? '' : state;
        render();
        filter.focus();
        filter.scrollIntoView({ block: 'center' });
      };
    }
    const inspect = add(panel, 'button', 'Inspect possible gaps · ' + gaps);
    inspect.type = 'button';
    inspect.onclick = () => {
      workspaceNav.panel('driftDesk');
      $('coverage').open = true;
      $('coverageCount').focus();
      $('coverage').scrollIntoView({ block: 'center' });
    };
    const note = hasPull ? 'Review totals cover the full imported snapshot. ' : '';
    add(panel, 'p', note + (rows.length ? 'Counts reflect saved pairs only. Check unpaired routes separately.'
      : 'No checks yet. Pair a guide entry with a handler below to begin.'));
  }

  function downloadCorrection(result) {
    const file = new Blob([result.edit.markdown], { type: 'text/markdown;charset=utf-8' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(file);
    const name = result.guide.path.split('/').pop().replace(/\.md$/, '');
    link.download = name + '.revision-' + result.revision + '.corrected.md';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  }

  function showCorrection(box, result, row) {
    const { guide, spring, edit } = result;
    add(box, 'small', result.generated ? 'AI explanation · verify wording' : 'Rule-based explanation');
    add(box, 'p', result.explanation);
    add(box, 'h4', 'Suggested edit · snapshot #' + result.revision);
    add(box, 'p', guide.path + ' · line ' + guide.firstLine);
    if (edit) {
      add(box, 'pre', '− ' + edit.original).className = 'removedLine';
      add(box, 'pre', '+ ' + edit.proposed).className = 'addedLine';
    } else {
      add(box, 'p', 'This line needs a manual edit. Compare the original sources before changing it.');
    }
    add(box, 'p', 'Spring evidence · ' + spring.path + ' · lines ' + spring.firstLine + '–' + spring.lastLine);
    add(box, 'code', result.replacement);
    if (!edit || !latest || row.state === 'DISMISSED') return;
    if (row.state !== 'CONFIRMED') {
      add(box, 'p', 'Check gateway aliases first. Confirm the mismatch and reopen this draft to download a copy.');
      return;
    }
    if (!edit.markdown) {
      add(box, 'p', 'This draft is read-only. Refresh the project to review the latest snapshot.');
      return;
    }
    add(box, 'p', 'The copy changes only the highlighted route. Your snapshot and GitHub repository stay unchanged.');
    const download = add(box, 'button', 'Download corrected Markdown');
    download.onclick = () => downloadCorrection(result);
  }

  function renderFinding(parent, row) {
    const card = add(parent, 'article', '');
    card.dataset.state = row.state;
    add(card, 'small', stateName(row.state) + ' · ' + outcomes[row.outcome]);
    add(card, 'h4', row.guideLabel + ' · ' + row.handler);
    const comparison = add(card, 'div', '');
    comparison.className = 'routeComparison';
    for (const [label, id] of [['Guide', row.guideId], ['Spring MVC', row.codeId]]) {
      const route = detail.routes.find(entry => entry.id === id);
      const side = add(comparison, 'div', '');
      add(side, 'small', label);
      add(side, 'code', route ? route.issue || routeName(route) : 'Unresolved');
      if (route) add(side, 'span', locationLabel(route));
    }
    const inspect = add(card, 'button', 'Inspect lines');
    inspect.onclick = () => run(async () => {
      workspaceNav.panel('evidencePanel');
      await preview('guide', row.guideId);
      await preview('code', row.codeId);
      $('evidencePanel').scrollIntoView({ block: 'center' });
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
          showCorrection(box, result, row);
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
    return gaps.length;
  }

  $('bindRoutes').onclick = () => {
    const guideId = Number($('guideChoice').value);
    const codeId = Number($('codeChoice').value);
    if (!guideId || !codeId) {
      $('notice').textContent = 'Select both a guide and a handler before saving.';
      $(guideId ? 'codeChoice' : 'guideChoice').focus();
      return;
    }
    run(() => save('/bindings', { guideId, codeId }));
  };
  $('reviewFilter').onchange = render;
  return { load };
})();
