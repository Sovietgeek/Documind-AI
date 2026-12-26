'use strict';

const form = document.querySelector('form');
const statusLine = document.querySelector('#status');
const results = document.querySelector('#results');

function showRow(label, detail, matched = false) {
  const row = document.createElement('div');
  const badge = document.createElement('b');
  badge.textContent = label;
  if (matched) badge.className = 'match';
  row.append(badge, document.createTextNode(detail));
  results.append(row);
}

function indexRoutes(routes, source) {
  const index = new Map();
  for (const route of routes) {
    if (route.issue) {
      showRow('Needs review', source + ' L' + route.firstLine + ' · ' + route.issue);
      continue;
    }
    const key = route.verb + ' ' + route.path;
    if (!index.has(key)) index.set(key, []);
    index.get(key).push(route.firstLine);
  }
  return index;
}

function render({ handlers, claims }) {
  const code = indexRoutes(handlers, 'Java');
  const guide = indexRoutes(claims, 'Guide');
  let matches = 0;
  for (const [route, lines] of code) {
    const location = route + ' · Java L' + lines.join(', ');
    if (guide.has(route)) {
      matches++;
      showRow('Matched', location + ' · Guide L' + guide.get(route).join(', '), true);
    } else {
      showRow('Missing from guide', location);
    }
  }
  for (const [route, lines] of guide) {
    if (!code.has(route)) showRow('Only in guide', route + ' · Guide L' + lines.join(', '));
  }
  statusLine.textContent = matches + ' matched · ' + code.size + ' Spring routes · ' + guide.size + ' guide routes';
  if (!code.size || !guide.size || handlers.some(route => route.issue)) {
    statusLine.textContent = 'Incomplete scan · Check mappings and guide syntax';
  }
}

async function compare() {
  results.replaceChildren();
  statusLine.textContent = 'Comparing…';
  const body = new URLSearchParams(new FormData(form));
  for (const control of form.elements) control.disabled = true;
  try {
    const response = await fetch('/review', { method: 'POST', body });
    if (response.ok) render(await response.json());
    else statusLine.textContent = response.status === 429
      ? 'Server busy. Retry shortly.' : 'Check Java syntax and input size, then retry.';
  } catch {
    statusLine.textContent = 'Service unavailable. Try again shortly.';
  } finally {
    for (const control of form.elements) control.disabled = false;
  }
}

form.onsubmit = event => {
  event.preventDefault();
  compare();
};
form.onreset = () => setTimeout(compare, 0);
compare();
