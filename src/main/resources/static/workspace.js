'use strict';
const $ = (id) => document.getElementById(id);
const form = document.querySelector('#tools form');
let session;
let docs = [],
  doc,
  capabilities,
  tab,
  busy = false;
const path = () => '/documents/' + doc.id;

async function api(url, options) {
  if (session && options?.method === 'POST') {
    options.headers = { ...options.headers, 'X-CSRF-TOKEN': session.csrf };
  }
  const response = await fetch('/api/v1' + url, options);
  if (response.redirected && response.url.includes('/signin.html')) {
    location.replace('/signin.html');
    throw Error('Please sign in.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok || !data)
    throw Error(
      data?.detail || data?.message || 'Request failed (' + response.status + '). Try again.',
    );
  return data;
}

async function all(url) {
  const rows = [];
  for (let page = 0; ; page++) {
    const batch = await api(url + '?page=' + page);
    rows.push(...batch.content);
    if (page + 1 >= batch.totalPages) return rows;
  }
}

async function run(action, status = 'Loading…') {
  if (busy) return;
  busy = true;
  const previousFocus = document.activeElement;
  $('notice').textContent = status;
  const lock = (value) =>
    document.querySelectorAll('button,select,input').forEach((el) => (el.disabled = value));
  lock(true);
  try {
    await action();
    $('notice').textContent = '';
  } catch (error) {
    $('notice').textContent = error.message;
  } finally {
    busy = false;
    lock(false);
    if (document.activeElement === document.body && previousFocus?.isConnected) {
      previousFocus.focus({ preventScroll: true });
    }
  }
}

function add(parent, tag, text) {
  const el = document.createElement(tag);
  el.textContent = text;
  parent.append(el);
  return el;
}

function card(label, text) {
  const item = add($('results'), 'article', '');
  add(item, 'small', label);
  add(item, 'div', text);
  return item;
}

function library() {
  $('count').textContent = docs.length;
  $('library').replaceChildren();
  for (const row of docs) {
    if (!row.originalFilename.toLowerCase().includes($('filter').value.toLowerCase())) continue;
    const button = add($('library'), 'button', row.originalFilename);
    button.title = row.originalFilename;
    button.classList.toggle('active', row.id === doc?.id);
    button.onclick = () => run(async () => {
      workspaceNav.visit('documents');
      await openDoc(row);
    });
  }
}

async function openDoc(row) {
  doc = row;
  library();
  $('results').replaceChildren();
  $('tools').hidden = !doc;
  $('removeDocument').hidden = !doc || !session;
  if (!doc) {
    $('title').textContent = 'Explore a document';
    $('meta').textContent = 'PDF WORKSPACE';
    $('state').textContent = '';
  }
  if (!doc) {
    const welcome = card(
      'Start here',
      'Upload a text-based PDF to browse its pages and find matching passages. Scanned images need OCR first.',
    );
    add(welcome, 'button', 'Try a sample PDF').onclick = () =>
      run(async () => {
        const sample = await fetch('/documind-sample.pdf');
        if (!sample.ok) throw Error('Sample unavailable. Upload a PDF instead.');
        await upload(
          new File([await sample.blob()], 'DocuMind sample.pdf', { type: 'application/pdf' }),
        );
      }, 'Indexing the sample…');
    return;
  }
  $('title').textContent = doc.originalFilename;
  $('meta').textContent =
    doc.pageCount +
    ' pages  ·  ' +
    doc.chunkCount +
    ' chunks  ·  ' +
    Math.ceil(doc.sizeBytes / 1024) +
    ' KB';
  $('state').textContent = doc.status;
  $('threads').replaceChildren();
  await show('read');
}

async function show(view) {
  tab = view;
  for (const id of ['read', 'search', 'chat']) $(id).classList.toggle('active', id === tab);
  $('results').replaceChildren();
  $('hint').textContent = '';
  $('query').value = '';
  $('threads').hidden = true;
  form.hidden = true;
  if (tab === 'read') return readPage(1);
  if (doc.status !== 'INDEXED') {
    card('Index unavailable', doc.errorMessage || 'This document is not indexed.');
    return;
  }
  if (tab === 'search') {
    $('hint').textContent =
      capabilities.embedding === 'local'
        ? 'Local search uses word overlap. Try a phrase copied from a page. Scores show similarity.'
        : 'Results are ranked by vector similarity. Check the source page for context.';
    $('query').placeholder = 'Find a passage…';
    $('submit').textContent = 'Search';
    form.hidden = false;
  } else {
    $('hint').textContent = capabilities.chat
      ? 'Ask a self-contained question. Each answer uses the selected PDF. Check citations before relying on it.'
      : 'AI answers are off. Configure the Ollama or OpenAI profile on the server to ask questions. Saved chats are still available.';
    $('submit').textContent = 'Ask';
    $('query').placeholder = 'Ask about this PDF…';
    await threads();
    form.hidden = !capabilities.chat;
  }
}

async function readPage(number) {
  const data = await api(path() + '/pages?size=1&page=' + (number - 1));
  $('results').replaceChildren();
  const page = card(
    'Page ' + number + ' of ' + data.totalPages,
    data.content[0]?.content || 'No extracted text on this page.',
  );
  if (number > 1) add(page, 'button', '← Previous').onclick = () => run(() => readPage(number - 1));
  if (number < data.totalPages)
    add(page, 'button', 'Next →').onclick = () => run(() => readPage(number + 1));
}

function source(item, number, prefix = '') {
  add(item, 'button', prefix + 'Page ' + number + ' ↗').onclick = () =>
    run(async () => {
      const data = await api(path() + '/pages?size=1&page=' + (number - 1));
      const dialog = document.createElement('dialog');
      document.body.append(dialog);
      add(dialog, 'button', 'Close').onclick = () => dialog.close();
      add(dialog, 'h2', 'Page ' + number);
      add(dialog, 'article', data.content[0]?.content || 'No text available');
      dialog.onclose = () => dialog.remove();
      dialog.showModal();
    });
}

async function threads(selected = '') {
  const list = await all(path() + '/conversations');
  $('threads').replaceChildren(new Option('New conversation', ''));
  for (const row of list) $('threads').add(new Option(row.title, row.id));
  $('threads').value = String(selected);
  $('threads').hidden = !list.length;
  await messages();
}

async function messages() {
  $('results').replaceChildren();
  const id = $('threads').value;
  if (!id) return;
  for (const msg of await all('/conversations/' + id + '/messages')) {
    const item = card(msg.role === 'USER' ? 'You' : 'DocuMind', msg.content);
    if (msg.role === 'USER') item.className = 'user';
    for (const ref of msg.citations.filter((c) => c.cited))
      source(item, ref.pageNumber, '[' + ref.rank + '] ');
  }
  $('results').lastChild?.scrollIntoView({ block: 'nearest' });
}

async function submit(question) {
  if (tab === 'search') {
    const data = await api(path() + '/search?' + new URLSearchParams({ query: question }));
    $('results').replaceChildren();
    if (!data.results.length) card('No matches', 'Try a longer phrase from the document.');
    for (const hit of data.results) {
      source(
        card('Match ' + hit.rank + '  ·  Similarity ' + hit.score.toFixed(3), hit.content),
        hit.pageNumber,
      );
    }
  } else {
    const answer = await api(path() + '/ask', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ question, conversationId: Number($('threads').value) || null }),
    });
    $('query').value = '';
    await threads(answer.conversationId);
  }
}

async function upload(file) {
  const body = new FormData();
  body.append('file', file);
  const row = await api('/documents', { method: 'POST', body });
  docs.unshift(row);
  knowledge.refreshDocuments();
  if (session) await operations.stats();
  $('filter').value = '';
  await openDoc(row);
}

$('upload').onclick = () => $('file').click();
$('file').onchange = () => {
  const file = $('file').files[0];
  $('file').value = '';
  if (file) {
    if (document.body.dataset.view !== 'knowledge') workspaceNav.visit('documents');
    else workspaceNav.menu(false);
    run(() => upload(file), 'Extracting pages and indexing passages…');
  }
};
const picker = $('projectPicker');
const projectForm = $('projectForm');
let editingProject;

async function selectProject() {
  const option = picker.selectedOptions[0];
  $('activeProject').textContent = option?.textContent || 'Create your first project';
  $('renameProject').hidden = !option;
  $('removeProject').hidden = !option;
  picker.hidden = !option;
  projectForm.hidden = true;
  if (option) sessionStorage.setItem('activeProject', option.value);
  await sourceExplorer.open(option?.value);
}

async function loadProjects(preferred = sessionStorage.getItem('activeProject')) {
  const projects = await api('/projects');
  picker.replaceChildren();
  for (const project of projects) {
    const option = new Option(project.name, String(project.id));
    option.dataset.generation = project.generation;
    picker.add(option);
    if (option.value === String(preferred)) option.selected = true;
  }
  await selectProject();
  await operations.stats();
}

function editProject(option) {
  editingProject = option;
  projectForm.hidden = false;
  $('projectName').value = option?.textContent || '';
  $('projectName').focus();
}

picker.onchange = () => run(selectProject);
$('newProject').onclick = () => editProject(null);
$('renameProject').onclick = () => editProject(picker.selectedOptions[0]);
$('cancelProject').onclick = () => { projectForm.hidden = true; };
projectForm.onsubmit = (event) => {
  event.preventDefault();
  run(async () => {
    const body = { name: $('projectName').value.trim() };
    let url = '/projects';
    if (editingProject) {
      url += '/' + editingProject.value + '/rename';
      body.generation = Number(editingProject.dataset.generation);
    }
    const saved = await api(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    });
    await loadProjects(saved.id);
  }, 'Saving project…');
};

$('filter').oninput = library;
$('threads').onchange = () => run(messages);
for (const view of ['read', 'search', 'chat']) $(view).onclick = () => run(() => show(view));
form.onsubmit = (event) => {
  event.preventDefault();
  const query = $('query').value.trim();
  if (query) run(() => submit(query), tab === 'chat' ? 'Checking sources…' : 'Searching…');
};
window.addEventListener('DOMContentLoaded', () => run(async () => {
  capabilities = await api('/capabilities');
  $('mode').textContent =
    (capabilities.embedding === 'local' ? 'Local word matching' : 'Semantic search') +
    (capabilities.chat ? ' · AI enabled' : ' · AI off');
  if (capabilities.accounts) {
    session = await api('/session');
    const account = add($('mode'), 'div', session.email);
    account.id = 'accountEmail';
    account.title = session.email;
    const logout = add($('mode'), 'button', 'Sign out');
    logout.id = 'logout';
    logout.onclick = async () => {
      await fetch('/logout', { method: 'POST', headers: { 'X-CSRF-TOKEN': session.csrf } });
      location.replace('/signin.html');
    };
  }
  docs = await all('/documents');
  await openDoc(docs[0]);
  if (session) {
    await loadProjects();
    $('projects').hidden = false;
    $('projects').open = !picker.options.length;
    workspaceNav.init();
  }
}));
