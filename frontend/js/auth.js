/* ==========================================================
   auth.js - who is logged in, page protection, navbar, login page.
   The browser only REMEMBERS who logged in (sessionStorage).
   The Java backend decides what each role is allowed to do.
   ========================================================== */

const SESSION_KEY = 'studyquiz_user';

/** Return the saved user {userId, role, fullName} or null. */
function getCurrentUser() {
  try {
    return JSON.parse(sessionStorage.getItem(SESSION_KEY));
  } catch (error) {
    return null;
  }
}

/** Remember the user returned by the backend after login. */
function saveCurrentUser(user) {
  sessionStorage.setItem(SESSION_KEY, JSON.stringify(user));
}

/** Forget the user and go back to the login page. */
function logout() {
  sessionStorage.removeItem(SESSION_KEY);
  window.location.href = 'login.html';
}

/** Home page for each role. */
function homePageFor(user) {
  return user.role === 'TEACHER' ? 'teacher.html' : 'student.html';
}

/**
 * Call at the top of every protected page.
 * Sends visitors to the login page if nobody is logged in,
 * or to their own dashboard if the page belongs to another role.
 * Returns the user when access is fine, otherwise null.
 */
function requireLogin(requiredRole) {
  const user = getCurrentUser();
  if (!user) {
    window.location.href = 'login.html';
    return null;
  }
  if (requiredRole && user.role !== requiredRole) {
    window.location.href = homePageFor(user);
    return null;
  }
  return user;
}

/** Fill the navbar with the user's name, wire the logout button and the mobile menu. */
function initNavbar(user) {
  const nameElement = $('#nav-user-name');
  const roleElement = $('#nav-user-role');
  if (nameElement) { nameElement.textContent = user.fullName; }
  if (roleElement) { roleElement.textContent = user.role === 'TEACHER' ? 'Teacher' : 'Student'; }

  const logoutButton = $('#logout-button');
  if (logoutButton) { logoutButton.addEventListener('click', logout); }

  const toggle = $('#nav-toggle');
  const nav = $('#main-nav');
  if (toggle && nav) {
    toggle.addEventListener('click', function () {
      const open = nav.classList.toggle('open');
      toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
    });
  }
}

/* ---------- Login / register page ---------- */
function initLoginPage() {
  const existing = getCurrentUser();
  if (existing) {
    window.location.href = homePageFor(existing);
    return;
  }

  const loginForm = $('#login-form');
  const registerForm = $('#register-form');
  const tabLogin = $('#tab-login');
  const tabRegister = $('#tab-register');
  const message = $('#auth-message');

  if (window.MOCK_MODE) { $('#mock-hint').classList.remove('hidden'); }

  function showTab(which) {
    const isLogin = which === 'login';
    loginForm.classList.toggle('hidden', !isLogin);
    registerForm.classList.toggle('hidden', isLogin);
    tabLogin.classList.toggle('active', isLogin);
    tabRegister.classList.toggle('active', !isLogin);
    tabLogin.setAttribute('aria-selected', isLogin ? 'true' : 'false');
    tabRegister.setAttribute('aria-selected', isLogin ? 'false' : 'true');
    hideBanner(message);
  }

  tabLogin.addEventListener('click', function () { showTab('login'); });
  tabRegister.addEventListener('click', function () { showTab('register'); });

  loginForm.addEventListener('submit', async function (event) {
    event.preventDefault();
    hideBanner(message);
    const button = $('#login-button');
    setBusy(button, true, 'Logging in...');
    try {
      const user = await api.login($('#login-username').value.trim(), $('#login-password').value);
      saveCurrentUser(user);
      window.location.href = homePageFor(user);
    } catch (error) {
      showBanner(message, error.message, 'error');
      setBusy(button, false);
    }
  });

  registerForm.addEventListener('submit', async function (event) {
    event.preventDefault();
    hideBanner(message);
    // Small convenience check only; the backend validates everything again.
    if ($('#register-password').value !== $('#register-confirm').value) {
      showBanner(message, 'The two passwords do not match.', 'error');
      return;
    }
    const button = $('#register-button');
    setBusy(button, true, 'Creating account...');
    try {
      const user = await api.register({
        fullName: $('#register-fullname').value.trim(),
        username: $('#register-username').value.trim(),
        className: $('#register-class').value.trim(),
        password: $('#register-password').value
      });
      saveCurrentUser(user);
      window.location.href = homePageFor(user);
    } catch (error) {
      showBanner(message, error.message, 'error');
      setBusy(button, false);
    }
  });
}

if (document.getElementById('login-form')) {
  document.addEventListener('DOMContentLoaded', initLoginPage);
}
