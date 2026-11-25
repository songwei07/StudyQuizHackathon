/* ==========================================================
   auth.js - guest-first session, navbar and the login/sign-up dialog.

   Nobody is forced to log in. On the first visit the backend gives
   the browser a GUEST id, which is remembered in localStorage.
   Logging in or signing up replaces it with a MEMBER id (and the
   backend attaches the guest's earlier history to the account).
   The Java backend decides what each role is allowed to do.
   ========================================================== */

const USER_KEY = 'studyquiz_user';

/** Return the saved user {userId, role, displayName} or null. */
function getCurrentUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY));
  } catch (error) {
    return null;
  }
}

/** Remember the user returned by the backend. */
function saveCurrentUser(user) {
  localStorage.setItem(USER_KEY, JSON.stringify(user));
}

/** True when the user is a registered member (not a guest). */
function isMember(user) {
  return !!user && user.role !== 'GUEST';
}

/**
 * Call at the top of every page.
 * Makes sure there is a user (creating a guest if needed), fills the navbar
 * and returns the user. Returns null when the backend cannot be reached.
 */
async function initSession() {
  let user = getCurrentUser();
  if (!user) {
    try {
      user = await api.guestStart();
      saveCurrentUser(user);
    } catch (error) {
      user = null; // pages show their own error message when their requests fail
    }
  }
  initNavbar(user);
  return user;
}

/** Fill the navbar, highlight the current page, wire the buttons and mobile menu. */
function initNavbar(user) {
  const page = window.location.pathname.split('/').pop() || 'index.html';
  $all('.main-nav .nav-link').forEach(function (link) {
    if (link.getAttribute('href') === page) {
      link.classList.add('active');
      link.setAttribute('aria-current', 'page');
    }
  });

  const member = isMember(user);
  $('#nav-auth').classList.toggle('hidden', member);
  $('#nav-user').classList.toggle('hidden', !member);
  if (member) { $('#nav-user-name').textContent = user.displayName; }

  $('#nav-login-button').addEventListener('click', function () { openAuthDialog('login'); });
  $('#nav-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });
  $('#logout-button').addEventListener('click', function () {
    localStorage.removeItem(USER_KEY); // next page load starts a fresh guest session
    window.location.href = 'index.html';
  });

  const toggle = $('#nav-toggle');
  const nav = $('#main-nav');
  toggle.addEventListener('click', function () {
    const open = nav.classList.toggle('open');
    toggle.setAttribute('aria-expanded', open ? 'true' : 'false');
  });
}

/**
 * Use before a members-only action. Returns true for members.
 * For guests it opens the sign-up dialog with a short reason and returns false.
 */
function requireMember(reason) {
  if (isMember(getCurrentUser())) { return true; }
  openAuthDialog('signup', reason);
  return false;
}

/* ---------- Login / sign-up dialog (built by JavaScript so every page shares it) ---------- */

function buildAuthDialog() {
  if ($('#auth-dialog')) { return; }

  const dialog = document.createElement('dialog');
  dialog.id = 'auth-dialog';
  dialog.setAttribute('aria-labelledby', 'auth-dialog-title');
  dialog.innerHTML =
    '<div class="dialog-body">' +
      '<div class="section-head">' +
        '<h2 id="auth-dialog-title">Welcome to StudyQuiz</h2>' +
        '<button type="button" id="auth-close" class="btn btn-ghost btn-sm" aria-label="Close">&times;</button>' +
      '</div>' +
      '<p id="auth-reason" class="muted"></p>' +
      '<div class="tabs" role="tablist" aria-label="Account options">' +
        '<button type="button" id="auth-tab-login" class="tab active" role="tab" aria-selected="true">Login</button>' +
        '<button type="button" id="auth-tab-signup" class="tab" role="tab" aria-selected="false">Sign Up</button>' +
      '</div>' +
      '<div id="auth-message" class="banner hidden" role="alert"></div>' +

      '<form id="auth-login-form">' +
        '<div class="form-group"><label for="auth-login-username">Username</label>' +
          '<input type="text" id="auth-login-username" required autocomplete="username"></div>' +
        '<div class="form-group"><label for="auth-login-password">Password</label>' +
          '<input type="password" id="auth-login-password" required autocomplete="current-password"></div>' +
        '<button type="submit" id="auth-login-button" class="btn btn-primary btn-block">Login</button>' +
      '</form>' +

      '<form id="auth-signup-form" class="hidden">' +
        '<div class="form-group"><label for="auth-signup-display">Display name</label>' +
          '<input type="text" id="auth-signup-display" required maxlength="30">' +
          '<span class="hint">Shown on the leaderboard</span></div>' +
        '<div class="form-group"><label for="auth-signup-username">Username</label>' +
          '<input type="text" id="auth-signup-username" required autocomplete="username">' +
          '<span class="hint">3-20 letters or digits</span></div>' +
        '<div class="form-row">' +
          '<div class="form-group"><label for="auth-signup-password">Password</label>' +
            '<input type="password" id="auth-signup-password" required autocomplete="new-password">' +
            '<span class="hint">At least 6 characters</span></div>' +
          '<div class="form-group"><label for="auth-signup-confirm">Confirm password</label>' +
            '<input type="password" id="auth-signup-confirm" required autocomplete="new-password"></div>' +
        '</div>' +
        '<button type="submit" id="auth-signup-button" class="btn btn-primary btn-block">Create account</button>' +
        '<p class="hint" style="margin-top:0.8rem">Your guest history will be kept when you sign up.</p>' +
      '</form>' +
    '</div>';
  document.body.appendChild(dialog);

  $('#auth-close').addEventListener('click', function () { dialog.close(); });
  $('#auth-tab-login').addEventListener('click', function () { showAuthTab('login'); });
  $('#auth-tab-signup').addEventListener('click', function () { showAuthTab('signup'); });

  /** The id of the current guest, so the backend can attach the guest's history to the account. */
  function currentGuestId() {
    const user = getCurrentUser();
    return user && !isMember(user) ? user.userId : '';
  }

  async function finishAuth(button, busyText, action) {
    hideBanner($('#auth-message'));
    setBusy(button, true, busyText);
    try {
      const user = await action();
      saveCurrentUser(user);
      dialog.close();
      showToast('Welcome, ' + user.displayName + '!', 'success');
      window.location.reload();
    } catch (error) {
      showBanner($('#auth-message'), error.message, 'error');
      setBusy(button, false);
    }
  }

  $('#auth-login-form').addEventListener('submit', function (event) {
    event.preventDefault();
    finishAuth($('#auth-login-button'), 'Logging in...', function () {
      return api.login({
        username: $('#auth-login-username').value.trim(),
        password: $('#auth-login-password').value,
        guestId: currentGuestId()
      });
    });
  });

  $('#auth-signup-form').addEventListener('submit', function (event) {
    event.preventDefault();
    // Convenience check only; the backend validates everything again.
    if ($('#auth-signup-password').value !== $('#auth-signup-confirm').value) {
      showBanner($('#auth-message'), 'The two passwords do not match.', 'error');
      return;
    }
    finishAuth($('#auth-signup-button'), 'Creating account...', function () {
      return api.register({
        displayName: $('#auth-signup-display').value.trim(),
        username: $('#auth-signup-username').value.trim(),
        password: $('#auth-signup-password').value,
        guestId: currentGuestId()
      });
    });
  });
}

function showAuthTab(which) {
  const isLogin = which === 'login';
  $('#auth-login-form').classList.toggle('hidden', !isLogin);
  $('#auth-signup-form').classList.toggle('hidden', isLogin);
  $('#auth-tab-login').classList.toggle('active', isLogin);
  $('#auth-tab-signup').classList.toggle('active', !isLogin);
  $('#auth-tab-login').setAttribute('aria-selected', isLogin ? 'true' : 'false');
  $('#auth-tab-signup').setAttribute('aria-selected', isLogin ? 'false' : 'true');
  hideBanner($('#auth-message'));
}

/** Open the dialog on the 'login' or 'signup' tab, with an optional reason line. */
function openAuthDialog(tab, reason) {
  buildAuthDialog();
  $('#auth-reason').textContent = reason || 'Log in or sign up to save your progress and join the leaderboard.';
  showAuthTab(tab || 'login');
  $('#auth-dialog').showModal();
}
