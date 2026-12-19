'use strict';

const operations = (() => {
  let refreshTimer;

  async function stats() {
    if (!session) return;
    clearTimeout(refreshTimer);
    const summary = await api('/operations');
    $('overview').hidden = false;
    $('refreshStats').hidden = false;
    $('projectTotal').textContent = summary.projects;
    $('pdfTotal').textContent = summary.documents;
    $('questionTotal').textContent = summary.questions;
    $('jobTotal').textContent = summary.pending + summary.cleanup;
    $('jobHealth').hidden = !summary.cleanup;
    $('jobHealth').textContent = summary.retrying
      ? 'Cleanup will retry automatically. Pending tasks · ' + summary.cleanup
      : 'Removing stored files and search data…';
    if (summary.cleanup) refreshTimer = setTimeout(() => stats().catch(() => {}), 5000);
  }

  function confirmRemoval(title, description, action) {
    const dialog = $('deleteDialog');
    $('deleteHeading').textContent = title;
    $('deleteText').textContent = description;
    dialog.returnValue = 'cancel';
    dialog.onclose = () => {
      if (dialog.returnValue === 'delete') run(action, 'Removing…');
    };
    dialog.showModal();
  }

  $('refreshStats').onclick = () => run(stats);
  $('removeProject').onclick = () => {
    const option = picker.selectedOptions[0];
    const url = '/projects/' + option.value + '/remove?generation=' + option.dataset.generation;
    confirmRemoval('Delete ' + option.textContent + '?',
      'All snapshots, review decisions, import jobs and saved answers for this project will be removed. Your personal PDFs stay in the library.',
      async () => {
        await api(url, {method: 'POST'});
        sessionStorage.removeItem('activeProject');
        location.reload();
      });
  };
  $('removeDocument').onclick = () => {
    const url = '/documents/' + doc.id + '/remove';
    confirmRemoval('Delete ' + doc.originalFilename + '?',
      'This removes the PDF, its chats and any saved project answers that used this PDF. Stored files and search vectors are cleaned up in the background.',
      async () => {
        await api(url, {method: 'POST'});
        location.reload();
      });
  };
  return { stats };
})();
