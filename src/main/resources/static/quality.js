'use strict';

const qualityDesk = (() => {
  const filter = $('qualityFilter');
  let snapshot, report;

  function bind(url, revision, preview) {
    snapshot = { url, revision, preview };
    filter.value = '';
    report = null;
    hideResults();
  }

  function hideResults() {
    $('qualityResults').hidden = true;
    $('exportQuality').hidden = true;
  }

  function meter(label, { percent, matched, total }) {
    const card = add($('qualityMeters'), 'div', '');
    add(card, 'span', label);
    add(card, 'strong', percent == null ? 'N/A' : Number(percent.toFixed(1)) + '%');
    if (percent != null) {
      const bar = add(card, 'progress', '');
      bar.setAttribute('aria-label', label);
      bar.max = total;
      bar.value = matched;
    }
    add(card, 'p', total ? matched + ' of ' + total + ' matched' : 'No eligible routes');
  }

  function showGaps() {
    const list = $('qualityGaps');
    list.replaceChildren();
    const gaps = report.gaps.filter(gap => !filter.value || filter.value === gap.kind);
    $('gapTotal').textContent = 'Unmatched routes · ' + gaps.length;
    if (!gaps.length) add(list, 'p', report.issues.length
      ? 'No further gaps in the scanned evidence. Resolve scan issues first.'
      : 'No unmatched routes in this selection.');
    for (const gap of gaps) {
      const row = add(list, 'div', '');
      const code = gap.kind === 'CODE';
      add(row, 'small', code ? 'Missing from guide' : 'Possibly outdated');
      add(row, 'code', gap.route);
      const links = add(row, 'div', '');
      for (const location of gap.locations) {
        const open = add(links, 'button', location.file + ' · L' + location.line);
        open.onclick = () => run(async () => {
          await snapshot.preview(code ? 'code' : 'guide', location.evidenceId);
          workspaceNav.panel('evidencePanel');
          $('evidencePanel').scrollIntoView({ block: 'center' });
        });
      }
    }
  }

  function render() {
    const partial = report.issues.length > 0;
    const note = $('qualityScope');
    note.classList.toggle('incomplete', partial);
    note.textContent = partial
      ? 'Incomplete scan. Resolve the issues below before calculating percentages.'
      : 'Coverage uses distinct routes in this snapshot. Review decisions are counted separately.';
    $('qualityMeters').replaceChildren();
    meter('Endpoints documented', report.endpoints);
    meter('Guide routes found in code', report.guideRoutes);
    const r = report.reviews;
    $('qualityReviews').textContent = r.pairs + ' active pairs · ' + r.confirmed +
      ' confirmed mismatches · ' + r.pending + ' pending · ' + r.unresolved +
      ' unresolved · ' + r.dismissed + ' dismissed · ' + r.fixed + ' fixed · ' + r.matched + ' matched';
    const issues = $('qualityIssues');
    issues.hidden = !partial;
    const list = issues.querySelector('ul');
    list.replaceChildren();
    for (const item of report.issues) {
      add(list, 'li', item.file + (item.line ? ' L' + item.line : '') + ' · ' + item.reason);
    }
    showGaps();
    $('qualityResults').hidden = false;
    $('exportQuality').hidden = false;
  }

  document.querySelector('[data-panel="qualityPanel"]').addEventListener('click', () => run(async () => {
    const current = snapshot;
    $('qualityRevision').textContent = 'Snapshot #' + current.revision;
    $('qualityScope').textContent = 'Checking coverage…';
    hideResults();
    try {
      const result = await api(current.url + '/quality');
      if (current !== snapshot) return;
      report = result;
      render();
    } catch (error) {
      $('qualityScope').textContent = error.message + ' Select Quality to retry.';
    }
  }));
  filter.onchange = showGaps;
  $('exportQuality').onclick = () => {
    const file = new Blob([JSON.stringify(report, null, 2)], { type: 'application/json' });
    const link = document.createElement('a');
    link.href = URL.createObjectURL(file);
    link.download = 'documind-quality-' + report.revision + '.json';
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  };
  return { bind };
})();
