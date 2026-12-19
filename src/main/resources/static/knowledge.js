'use strict';

const knowledge = (() => {
  const panel = $('knowledge');
  const snapshot = $('askRevision');
  const output = $('projectAnswer');
  const history = $('answerHistory');
  const notice = $('askNotice');
  let endpoint;
  let recent = [];

  function choose(id) {
    snapshot.value = id;
    output.replaceChildren();
    notice.textContent = '';
    history.value = '';
  }

  function refreshDocuments() {
    const list = $('pdfOptions');
    const selected = new Set(checked());
    list.replaceChildren();
    for (const doc of docs.filter(doc => doc.status === 'INDEXED')) {
      const label = add(list, 'label', '');
      const input = add(label, 'input', '');
      input.type = 'checkbox';
      input.value = doc.id;
      input.checked = selected.has(doc.id);
      label.append(document.createTextNode(doc.originalFilename + ' · #' + doc.id));
    }
    if (!list.children.length) add(list, 'p', 'Upload a PDF in your library to include it here.');
  }

  function checked() {
    return Array.from($('pdfOptions').querySelectorAll('input:checked'), box => Number(box.value));
  }

  function historyMenu() {
    history.replaceChildren(new Option('Choose a saved answer', ''));
    recent.forEach((item, i) => history.add(new Option(item.question, i)));
  }

  async function open(base, revisions, selected) {
    endpoint = base + '/questions';
    snapshot.replaceChildren(new Option('PDFs only', ''));
    for (const row of revisions) snapshot.add(new Option(row.releaseLabel + ' · #' + row.id, row.id));
    $('pdfOptions').replaceChildren();
    $('projectQuery').value = '';
    refreshDocuments();
    choose(selected);
    recent = await api(endpoint);
    historyMenu();
    panel.hidden = false;
  }

  function render(answer) {
    output.replaceChildren();
    add(output, 'h3', answer.question);
    const scope = [answer.revision && 'Snapshot #' + answer.revision, ...answer.documents.map(id => 'PDF #' + id)];
    add(output, 'small', answer.mode + ' · ' + scope.filter(Boolean).join(' · '));
    if (answer.partial) add(output, 'p', 'Partial snapshot. Some files or route annotations could not be parsed.');
    if (answer.outcome === 'RELATED_EXCERPT') {
      add(output, 'p', 'No verified answer. This passage contains all query terms.');
    } else if (answer.outcome !== 'ANSWERED') {
      add(output, 'p', answer.outcome === 'SEARCH_ONLY'
        ? 'Model unavailable. Showing search results only.' : 'Insufficient evidence for a supported answer.');
    }
    for (const difference of answer.differences || []) {
      const note = add(output, 'article', '');
      add(note, 'strong', 'Guide and code differ · ' + difference.reviewState);
      for (const side of [difference.guide, difference.code]) {
        add(note, 'p', side.text + ' · ' + side.location);
      }
    }
    answer.claims.forEach(claim => {
      const quote = add(output, 'blockquote', claim.text);
      const button = add(quote, 'button', 'Source ' + claim.citation);
      button.onclick = () => {
        const source = $('hit-' + claim.citation);
        source.open = true;
        source.querySelector('summary').focus();
      };
    });
    if (answer.hits.length) add(output, 'h4', 'Retrieved evidence · verify relevance');
    answer.hits.forEach((hit, index) => {
      const item = add(output, 'details', '');
      item.id = 'hit-' + (index + 1);
      add(item, 'summary', '[' + (index + 1) + '] ' + hit.source.location);
      add(item, 'p', 'Keyword rank ' + (hit.lexicalRank ?? '—') + ' · Vector rank ' +
          (hit.vectorRank ?? '—') + ' · RRF ' + hit.score.toFixed(5));
      add(item, 'pre', hit.source.text);
    });
  }

  snapshot.onchange = () => choose(snapshot.value);
  $('pdfOptions').onchange = () => choose(snapshot.value);
  history.onchange = () => {
    if (history.value === '') return choose(snapshot.value);
    render(recent[Number(history.value)]);
    notice.textContent = 'Saved answer · source selection shown below';
  };
  $('askProject').onsubmit = event => {
    event.preventDefault();
    const question = $('projectQuery').value.trim();
    const documents = checked();
    const revision = Number(snapshot.value) || null;
    if (!revision && !documents.length) {
      notice.textContent = 'Select a snapshot or a PDF.';
      return;
    }
    run(async () => {
      output.replaceChildren();
      notice.textContent = 'Ranking evidence and checking the answer…';
      try {
        const answer = await api(endpoint, {
          method: 'POST', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ question, revision, documents }),
        });
        recent = [answer, ...recent].slice(0, 10);
        historyMenu();
        render(answer);
        await operations.stats();
        notice.textContent = '';
      } catch (error) {
        notice.textContent = error.message;
      }
    });
  };
  return { open, choose, refreshDocuments };
})();
