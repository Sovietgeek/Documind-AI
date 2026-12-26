'use strict';

// The comparison belongs to one import. Snapshot-wide review counts remain independent.
function renderPullChanges(parent, origin, snapshot) {
  const report = origin.comparison;
  if (report?.status !== 'READY') {
    const explanation = {
      MISSING_COMMIT: 'GitHub did not identify this archive’s commit.',
      HEAD_CHANGED: 'The pull request changed during import.',
      INCOMPLETE: 'The changed file list was incomplete.',
      TOO_LARGE: 'Comparison supports up to 300 changed files.',
      UNAVAILABLE: 'GitHub comparison is temporarily unavailable.',
    }[report?.status] || 'This import predates change tracking.';
    add(parent, 'p', explanation + ' Full snapshot review is available. Reimport to retry.');
    return;
  }

  const box = add(parent, 'div', '');
  box.className = 'pullChanges';
  const heading = add(box, 'div', '');
  heading.className = 'pullHeading';
  add(heading, 'h4', 'Changed sources');
  const compare = add(heading, 'a', 'Compare on GitHub ↗');
  compare.href = 'https://github.com/' + origin.repository + '/compare/' + report.base + '...' + origin.commitSha;
  compare.target = '_blank';
  compare.rel = 'noopener noreferrer';
  add(box, 'p', report.files.length + ' Java or Markdown files out of ' + report.total +
    ' changed files · merge base ' + report.mergeBase.slice(0, 8) + ' → ' + origin.commitSha.slice(0, 8));
  if (!report.files.length) return;

  const filter = add(box, 'input', '');
  filter.type = 'search';
  filter.placeholder = 'Filter by file path';
  filter.setAttribute('aria-label', filter.placeholder);
  const list = add(box, 'div', '');
  list.className = 'pullList';
  const files = new Map(snapshot.files.filter(f => !f.issue).map(f => [f.path, f.id]));

  function draw() {
    const query = filter.value.trim().toLowerCase();
    list.replaceChildren();
    for (const change of report.files) {
      const path = change.filename;
      const previous = change.previous_filename;
      const label = previous ? previous + ' → ' + path : path;
      if (!label.toLowerCase().includes(query)) continue;
      const row = add(list, 'div', '');
      row.className = 'pullFile';
      add(row, 'small', change.status);
      const id = files.get(path);
      if (id && change.status !== 'removed') {
        const open = add(row, 'button', label);
        open.type = 'button';
        open.onclick = () => {
          workspaceNav.panel('filePanel');
          const picker = $('filePicker');
          picker.value = String(id);
          picker.dispatchEvent(new Event('change'));
          picker.focus();
          picker.scrollIntoView({ block: 'center' });
        };
      } else {
        add(row, 'span', label);
      }
      const counts = add(row, 'span', '');
      add(counts, 'b', '+' + change.additions);
      add(counts, 'b', '−' + change.deletions);
    }
    if (!list.children.length) add(list, 'p', 'No changed sources match this filter.');
  }
  filter.oninput = draw;
  draw();
}
