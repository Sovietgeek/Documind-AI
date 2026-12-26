'use strict';

const workspaceNav = (() => {
  const areas = document.querySelectorAll('#workspaceNav button');
  const panels = document.querySelectorAll('#reviewNav button');
  const mobile = matchMedia('(max-width: 760px)');

  function menu(open) {
    document.body.classList.toggle('menuOpen', open);
    $('menuToggle').setAttribute('aria-expanded', String(open));
  }

  function visit(area, focus = true) {
    if (!session) return;
    if (area !== 'home' && $(area).hidden) {
      const needsProject = $('sources').hidden;
      area = needsProject ? 'home' : 'sources';
      if (needsProject) $('projects').open = true;
    }
    menu(false);
    document.body.dataset.view = area;
    if (area === 'evaluation') evaluationDesk.open();
    for (const button of areas) {
      const active = button.dataset.area === area;
      if (active) button.setAttribute('aria-current', 'page');
      else button.removeAttribute('aria-current');
      const projectView = area === 'sources' || area === 'knowledge';
      if (active) $('breadcrumb').textContent =
        (projectView ? $('activeProject').textContent : 'DocuMind') + ' / ' + button.textContent;
    }
    for (const id of ['sources', 'knowledge']) $(id).open = area === id;
    const heading = area === 'home' ? $('overview').querySelector('h1')
      : $(area).querySelector('summary, h1');
    if (focus) {
      if (heading.tagName === 'H1') heading.tabIndex = -1;
      heading.focus({ preventScroll: true });
      window.scrollTo(0, 0);
    }
  }

  function panel(id) {
    for (const button of panels) {
      const active = button.dataset.panel === id;
      $(button.dataset.panel).hidden = !active;
      button.setAttribute('aria-pressed', String(active));
    }
  }

  function imports(open) {
    $('importPanel').hidden = !open;
    $('toggleImport').setAttribute('aria-expanded', String(open));
    $('toggleImport').textContent = open ? 'Close import' : '＋ Import';
  }

  function init() {
    $('workspaceNav').hidden = false;
    $('menuToggle').hidden = false;
    visit('home', false);
  }

  for (const button of areas) button.onclick = () => visit(button.dataset.area);
  for (const button of panels) {
    button.setAttribute('aria-controls', button.dataset.panel);
    button.onclick = () => panel(button.dataset.panel);
  }
  $('reviewNav').onkeydown = event => {
    const index = Array.from(panels).indexOf(event.target);
    const next = {
      ArrowLeft: (index + panels.length - 1) % panels.length,
      ArrowRight: (index + 1) % panels.length,
      Home: 0, End: panels.length - 1,
    }[event.key];
    if (!Number.isInteger(next)) return;
    event.preventDefault();
    panels[next].focus();
    panels[next].click();
  };
  for (const id of ['sources', 'knowledge']) {
    $(id).querySelector('summary').onclick = event => {
      event.preventDefault();
      visit(document.body.dataset.view === id ? 'home' : id);
    };
  }
  $('toggleImport').onclick = () => {
    imports($('importPanel').hidden);
    if (!$('importPanel').hidden) $('release').focus();
  };
  $('menuToggle').onclick = () => {
    const open = !document.body.classList.contains('menuOpen');
    menu(open);
    if (open) document.querySelector('#workspaceNav [aria-current]').focus();
  };
  document.addEventListener('keydown', event => {
    if (event.key === 'Escape' && document.body.classList.contains('menuOpen')) {
      menu(false);
      $('menuToggle').focus();
    }
  });
  mobile.addEventListener('change', () => menu(false));
  return { init, visit, panel, imports, menu };
})();
