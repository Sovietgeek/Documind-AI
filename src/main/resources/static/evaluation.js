'use strict';

const evaluationDesk = (() => {
  const picker = $('evalRun');
  const filter = $('evalFilter');
  const group = $('evalGroup');
  let reports;
  let loading = false;

  async function open() {
    if (reports || loading) return;
    loading = true;
    try {
      reports = await api('/evaluations');
      for (const run of reports) picker.add(new Option(run.version, run.version));
      picker.selectedIndex = reports.length - 1;
      render();
    } catch {
      reports = null;
      picker.replaceChildren();
      $('evalContext').textContent = 'Could not load results. Select AI evaluation to retry.';
    } finally {
      loading = false;
    }
  }

  function score(title, value, note) {
    const card = add($('evalScores'), 'div', '');
    card.className = 'evalCard';
    add(card, 'span', title);
    add(card, 'strong', value);
    add(card, 'p', note);
  }

  const ratio = score => score.count + '/' + score.total;
  const percent = value => Math.round(value * 1000) / 10 + '%';
  const selected = () => reports[picker.selectedIndex];

  function render() {
    const run = selected();
    $('evalContext').textContent = run.cases.length + ' saved questions · ' +
      run.cases.filter(s => s.hybrid).length + ' hybrid requests · Local test data only';
    $('evalScores').replaceChildren();
    score('Reference matches', ratio(run.exactAnswers), 'Answerable questions');
    score('Unsupported responses', ratio(run.unsupportedResponses), 'Absent answers · lower is better');
    score('Conflict warnings', ratio(run.conflicts), 'Paired route conflicts');
    score('Cited excerpts', run.citedSpans, 'Checked against source text');
    const other = run.cases.filter(row => row.group !== 'conflicting');
    $('evalWarningNote').textContent = 'Warnings also appeared on ' + other.filter(row => row.warning).length +
      ' of ' + other.length + ' prompts outside the conflict group. Review their relevance below.';
    const trend = $('evalTrend');
    trend.replaceChildren();
    const table = add(trend, 'table', '');
    const header = table.createTHead().insertRow();
    for (const label of ['Run', 'Exact', 'p50', 'p95']) add(header, 'th', label);
    const body = table.createTBody();
    for (const entry of reports) {
      const row = body.insertRow();
      row.classList.toggle('selectedRun', entry === run);
      add(row, 'th', entry.version).scope = 'row';
      add(row, 'td', ratio(entry.exactAnswers));
      add(row, 'td', entry.p50 + ' ms');
      add(row, 'td', entry.p95 + ' ms');
    }
    drawRecall();
    drawQuestions();
  }

  function drawRecall() {
    const bars = $('evalBars');
    bars.replaceChildren();
    const result = selected().recall.find(row => row.group === group.value);
    for (const [name, value] of [['BM25', result.bm25], ['Vector', result.vector], ['Hybrid RRF', result.hybrid]]) {
      const row = add(bars, 'div', '');
      add(row, 'span', name);
      const meter = add(row, 'progress', '');
      meter.setAttribute('aria-label', name + ' recall at five');
      meter.max = 1;
      meter.value = value;
      add(row, 'b', percent(value));
    }
    $('evalRecallNote').textContent = result.questions + ' prompts · ' +
      (group.value === 'conflicting' ? 'Both guide and handler are required.' : 'One labelled PDF location per prompt.');
  }

  function drawQuestions() {
    const list = $('evalQuestions');
    list.replaceChildren();
    const rows = selected().cases.filter(row => {
      if (filter.value === 'all') return true;
      if (filter.value === 'cited') return row.claims.length > 0;
      if (filter.value === 'warnings') return row.group !== 'conflicting' && row.warning;
      if (filter.value === 'misses') return row.reference && !row.exactAnswer;
      return row.group === filter.value;
    });
    add(list, 'p', rows.length + (rows.length === 1 ? ' question' : ' questions'));
    for (const row of rows) {
      const card = add(list, 'details', '');
      const summary = add(card, 'summary', row.question);
      add(summary, 'span', row.elapsedMs + ' ms');
      add(card, 'p', [row.group, row.outcome.toLowerCase().replaceAll('_', ' '),
        row.warning ? 'conflict warning' : ''].filter(Boolean).join(' · '));
      if (row.reference) add(card, 'p', 'Reference · ' + row.reference);
      if (row.hybridRecall != null) add(card, 'p', 'Recall@5 · BM25 ' + percent(row.bm25) +
        ' · Vector ' + percent(row.vector) + ' · Hybrid ' + percent(row.hybridRecall));
      if (!row.claims.length) add(card, 'p', 'No excerpt returned.');
      for (const claim of row.claims) {
        const quote = add(card, 'blockquote', claim.text);
        add(quote, 'cite', claim.location);
      }
    }
  }

  picker.onchange = render;
  group.onchange = drawRecall;
  filter.onchange = drawQuestions;
  return { open };
})();
