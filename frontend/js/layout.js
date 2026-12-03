/* ==========================================================
   layout.js - the parts every page shares: skip link, header with
   navigation, footer, and the small date + "motion" control that
   sits next to each page heading.

   A page only needs:
     <div id="site-header"></div>
     <main class="site-main" id="main-content"> ... </main>
     <div id="site-footer"></div>
   Presentation only: nothing here talks to the backend.
   ========================================================== */

(function () {
  // [file, icon, label, other pages that should highlight this link]
  const NAV_ITEMS = [
    ['index.html', 'grid', 'Overview', []],
    ['tutor.html', 'message', 'AI Tutor', []],
    ['study-quiz.html', 'book', 'Study quiz', ['quiz.html', 'results.html']],
    ['planner.html', 'calendar', 'Planner', []],
    ['progress.html', 'chart', 'My progress', []],
    ['leaderboard.html', 'trophy', 'Leaderboard', []],
    ['materials.html', 'layers', 'Materials', []]
  ];

  function currentPage() {
    return window.location.pathname.split('/').pop() || 'index.html';
  }

  function buildHeader() {
    const page = currentPage();
    const links = NAV_ITEMS.map(function (item) {
      const active = item[0] === page || item[3].indexOf(page) !== -1;
      return '<a href="' + item[0] + '" class="nav-link' + (active ? ' active' : '') + '"' +
        (active ? ' aria-current="page"' : '') + '><span class="icon" data-icon="' + item[1] + '"></span>' + item[2] + '</a>';
    }).join('');

    return '<a class="skip-link" href="#main-content">Skip to content</a>' +
      '<header class="site-header"><div class="header-inner">' +
        '<a class="brand" href="index.html"><span class="brand-mark"><span class="icon" data-icon="book"></span></span>studyquiz<span class="brand-dot">.</span></a>' +
        '<nav id="main-nav" class="main-nav" aria-label="Main navigation">' + links +
          '<div id="nav-auth" class="nav-auth">' +
            '<span class="guest-chip"><span class="avatar">G</span><span>Guest learner</span></span>' +
            '<button type="button" id="nav-login-button" class="btn btn-secondary btn-sm">Login</button>' +
            '<button type="button" id="nav-signup-button" class="btn btn-primary btn-sm">Sign Up</button>' +
          '</div>' +
          '<div id="nav-user" class="nav-user hidden">' +
            '<span id="nav-avatar" class="avatar">S</span><span id="nav-user-name" class="nav-user-name"></span>' +
            '<button type="button" id="logout-button" class="btn btn-secondary btn-sm">Log out</button>' +
          '</div>' +
        '</nav>' +
        '<button type="button" id="nav-toggle" class="nav-toggle" aria-expanded="false" aria-controls="main-nav" aria-label="Toggle navigation"><span class="icon" data-icon="menu"></span></button>' +
      '</div></header>';
  }

  function buildFooter() {
    return '<footer class="site-footer"><div class="footer-inner">' +
      '<span class="footer-left"><span class="icon" data-icon="book"></span>Made for curious minds. At your own pace.</span>' +
      '<span>Less scrolling. More knowing. <span class="footer-slash">/</span> StudyQuiz &middot; Supporting UN SDG 4: Quality Education</span>' +
      '</div></footer>';
  }

  /** The "Motion on/off" switch pauses the slow background animations (also respects reduced-motion). */
  function setMotion(on) {
    document.documentElement.classList.toggle('motion-paused', !on);
    try { localStorage.setItem('studyquiz_motion', on ? 'on' : 'off'); } catch (error) { /* storage can be blocked */ }
  }

  function addHeadingTools() {
    const heading = document.querySelector('.page-heading');
    if (!heading) { return; }
    const tools = document.createElement('div');
    tools.className = 'heading-tools';
    const date = new Date().toLocaleDateString(undefined, { weekday: 'short', month: 'short', day: 'numeric' });
    tools.innerHTML =
      '<span class="heading-date"><span class="icon" data-icon="clock"></span>' + date + '</span>' +
      '<button type="button" id="motion-toggle" class="motion-toggle" aria-pressed="true">' +
        '<span class="icon" data-icon="pause"></span><span id="motion-label">Motion on</span></button>';
    heading.appendChild(tools);

    const button = tools.querySelector('#motion-toggle');
    function refresh() {
      const on = !document.documentElement.classList.contains('motion-paused');
      button.setAttribute('aria-pressed', on ? 'true' : 'false');
      button.setAttribute('aria-label', on ? 'Pause ambient animations' : 'Resume ambient animations');
      button.querySelector('.icon').innerHTML = iconSvg(on ? 'pause' : 'play');
      document.getElementById('motion-label').textContent = on ? 'Motion on' : 'Motion off';
    }
    button.addEventListener('click', function () {
      setMotion(document.documentElement.classList.contains('motion-paused'));
      refresh();
    });
    refresh();
  }

  let savedMotion = 'on';
  try { savedMotion = localStorage.getItem('studyquiz_motion') || 'on'; } catch (error) { /* ignore */ }
  document.documentElement.classList.toggle('motion-paused', savedMotion === 'off');

  const headerSlot = document.getElementById('site-header');
  const footerSlot = document.getElementById('site-footer');
  if (headerSlot) { headerSlot.innerHTML = buildHeader(); }
  if (footerSlot) { footerSlot.innerHTML = buildFooter(); }
  addHeadingTools();
  renderIcons();
})();
