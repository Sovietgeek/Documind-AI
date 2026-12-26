'use strict';

const sourceExplorer = (() => {
  const revision = $('revision');
  const files = $('filePicker');
  const cache = new Map();
  let projectUrl;
  let detail;
  let poll;
  let sequence = 0;

  function showJob(job) {
    const status = $('jobStatus');
    status.dataset.state = job.state;
    status.textContent = ({
      IDLE: '',
      QUEUED: job.attempts ? 'Waiting to retry import…' : 'Snapshot queued. You can keep working.',
      RUNNING: 'Reading source files · attempt ' + job.attempts,
      DONE: 'Last import · snapshot #' + job.resultRevision,
      FAILED: 'Import failed · ' + job.errorCode + '. Check the files and submit again.',
    })[job.state];
    $('importSources').hidden = ['RUNNING', 'QUEUED'].includes(job.state);
    $('importGitHub').hidden = $('importSources').hidden;
  }

  function watch(job, current) {
    if (sequence !== current) return;
    showJob(job);
    if (!$('importSources').hidden) return;
    const url = projectUrl;
    poll = setTimeout(async function update() {
      if (sequence !== current) return;
      if (busy) {
        poll = setTimeout(update, 800);
        return;
      }
      try {
        const latest = await api(url + '/imports/jobs');
        if (sequence !== current) return;
        if (busy) {
          poll = setTimeout(update, 800);
        } else if (latest.state === 'DONE' || latest.state === 'FAILED') {
          run(async () => {
            await open(picker.value, latest.resultRevision);
            await operations.stats();
          });
        } else {
          watch(latest, current);
        }
      } catch {
        if (sequence !== current) return;
        $('jobStatus').textContent = 'Reconnecting to the import queue…';
        poll = setTimeout(update, 5000);
      }
    }, 1000);
  }

  function revisionUrl() {
    return projectUrl + '/revisions/' + revision.value;
  }

  async function open(projectId, preferredRevision) {
    clearTimeout(poll);
    sequence++;
    $('sources').hidden = !projectId;
    $('knowledge').hidden = true;
    $('revisionView').hidden = true;
    $('sourceCount').textContent = '';
    detail = null;
    revision.replaceChildren();
    $('importSources').reset();
    $('importGitHub').reset();
    cache.clear();
    if (!projectId) return;
    projectUrl = '/projects/' + projectId;
    watch(await api(projectUrl + '/imports/jobs'), sequence);
    const history = await api(projectUrl + '/revisions');
    workspaceNav.imports(!history.length);
    $('sourceCount').textContent = history.length ? ' · ' + history.length + ' saved' : ' · Import your first snapshot';
    for (const item of history) {
      const label = item.releaseLabel + ' · #' + item.id + ' · ' + item.digest.slice(0, 10) +
        ' · ' + item.fileCount + ' files · ' + item.skippedCount + ' skipped';
      revision.add(new Option(label, item.id));
    }
    if (preferredRevision) revision.value = preferredRevision;
    if (history.length) await loadRevision();
    await knowledge.open(projectUrl, history, revision.value);
  }

  async function loadRevision() {
    cache.clear();
    $('revisionView').hidden = true;
    detail = await api(revisionUrl());
    const report = $('sourceReport');
    report.replaceChildren();
    files.replaceChildren();
    for (const file of detail.files) {
      if (file.issue) add(report, 'p', file.path + ' · ' + file.issue);
      else files.add(new Option(file.path, file.id));
    }
    for (const route of detail.routes.filter(row => row.issue)) {
      add(report, 'p', locationLabel(route) + ' · ' + route.label + ' · ' + route.issue);
    }
    files.hidden = !files.options.length;
    $('fileBody').textContent = '';
    workspaceNav.panel('evidencePanel');
    choices('guide', 'GUIDE', 'No explicit guide routes');
    choices('code', 'CODE', 'No supported handlers');
    await driftDesk.load(projectUrl, revision.value, revision.selectedIndex === 0, detail, locationLabel, preview);
    qualityDesk.bind(revisionUrl(), revision.value, preview);
    $('revisionView').hidden = false;
  }

  function locationLabel(route) {
    const file = detail.files.find(row => row.id === route.fileId);
    const range = route.firstLine === route.lastLine ? route.firstLine : route.firstLine + '–' + route.lastLine;
    return file.path + ' L' + range;
  }

  function choices(side, kind, empty) {
    const select = $(side + 'Choice');
    const routes = detail.routes.filter(row => row.kind === kind && !row.issue);
    select.replaceChildren(new Option(routes.length ? 'Choose from ' + routes.length : empty, ''));
    for (const route of routes) {
      select.add(new Option(route.verb + ' ' + route.path + ' · ' + route.label + ' · ' + locationLabel(route), route.id));
    }
    $(side + 'Body').textContent = '';
  }

  async function lines(id) {
    const key = String(id);
    if (!cache.has(key)) {
      const file = await api(revisionUrl() + '/files/' + key);
      cache.set(key, file.body.split(/\r\n?|\n/).map((line, i) => (i + 1) + '  ' + line));
    }
    return cache.get(key);
  }

  async function showFile() {
    $('fileBody').textContent = '';
    if (files.value) $('fileBody').textContent = (await lines(files.value)).join('\n');
  }

  async function preview(side, id) {
      const select = $(side + 'Choice');
      select.value = id || '';
      const output = $(side + 'Body');
      output.textContent = '';
      const route = detail.routes.find(row => String(row.id) === select.value);
      if (!route) return;
      const source = await lines(route.fileId);
      output.textContent = route.verb + ' ' + route.path + '\n' + locationLabel(route) + '\n\n' +
        source.slice(route.firstLine - 1, route.lastLine).join('\n');
  }

  for (const side of ['guide', 'code']) {
    const select = $(side + 'Choice');
    select.onchange = () => run(() => preview(side, select.value));
  }

  $('importSources').onsubmit = event => {
    event.preventDefault();
    const formData = new FormData();
    formData.append('release', $('release').value.trim());
    for (const file of $('snapshot').files) formData.append('files', file);
    submitImport('/imports/jobs', formData, 'Reading snapshot…');
  };
  $('importGitHub').onsubmit = event => {
    event.preventDefault();
    const body = new URLSearchParams({ repository: $('repository').value.trim() });
    submitImport('/imports/jobs/github', body, 'Downloading public repository…');
  };

  function submitImport(path, body, message) {
    const current = sequence;
    run(async () => {
      const job = await api(projectUrl + path, { method: 'POST', body });
      if (current !== sequence) return;
      $('revisionView').hidden = true;
      watch(job, sequence);
      await operations.stats();
    }, message);
  }
  files.onchange = () => run(showFile);
  document.querySelector('[data-panel="filePanel"]').addEventListener('click', () => run(showFile));
  revision.onchange = () => run(async () => {
    await loadRevision();
    knowledge.choose(revision.value);
  });
  return { open };
})();
