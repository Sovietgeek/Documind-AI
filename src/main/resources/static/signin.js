const form = document.querySelector('form');
const submit = document.getElementById('submit');
const toggle = document.getElementById('switch');
const notice = document.querySelector('[role=alert]');
let registering = false;

async function loadToken() {
  const response = await fetch('/api/v1/session');
  form.elements._csrf.value = (await response.json()).csrf;
  submit.disabled = false;
}

toggle.onclick = () => {
  registering = !registering;
  document.querySelector('h1').textContent = submit.textContent = registering
    ? 'Create account'
    : 'Sign in';
  toggle.textContent = registering ? 'Back to sign in' : 'Create a new account';
  form.elements.password.autocomplete = registering ? 'new-password' : 'current-password';
  notice.textContent = '';
};

form.onsubmit = async (event) => {
  if (!registering) return;
  event.preventDefault();
  submit.disabled = toggle.disabled = true;
  try {
    const response = await fetch('/api/v1/register', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-CSRF-TOKEN': form.elements._csrf.value },
      body: JSON.stringify({
        email: form.elements.username.value,
        password: form.elements.password.value,
      }),
    });
    if (response.status === 201) return HTMLFormElement.prototype.submit.call(form);
    notice.textContent =
      response.status === 409
        ? 'This email is unavailable. Try signing in.'
        : 'Check your email and password. Refresh if your session expired.';
  } catch {
    notice.textContent = 'Could not reach the server.';
  } finally {
    submit.disabled = toggle.disabled = false;
  }
};

if (location.search.includes('error'))
  notice.textContent = 'Unable to sign in. Check your details.';
loadToken().catch(() => (notice.textContent = 'Unable to start session. Reload the page.'));
