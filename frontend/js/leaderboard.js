/* ==========================================================
   leaderboard.js - rankings (leaderboard.html).
   The Java backend sorts and ranks for the chosen period
   (daily / weekly / all); this file only shows it.
   Top 3 stand on a podium, the rest in the table.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);
  let currentPeriod = 'all';

  const guestSignupButton = $('#guest-signup-button');
  if (guestSignupButton) {
    guestSignupButton.addEventListener('click', function () {
      openAuthDialog('signup', 'Sign up to earn points and join the leaderboard.');
    });
  }

  function renderYourRank(you) {
    $('#your-rank-card').classList.remove('hidden');
    const text = $('#your-rank-text');

    if (!member) {
      text.textContent = 'Guest learner \u00b7 Not ranked. Guests cannot submit leaderboard scores, so sign up to earn points and appear here.';
      guestSignupButton.classList.remove('hidden');
    } else if (you) {
      $('#your-rank-title').textContent = 'Your seat at the table.';
      text.textContent = 'You are ranked #' + you.rank + ' with ' + you.points + ' points from ' + you.quizzes + ' completed quizzes.';
    } else {
      $('#your-rank-title').textContent = 'Your seat is waiting.';
      text.textContent = 'Complete a quiz to earn points and join the ranking.';
    }
  }

  /** One podium column: avatar, name, points, the box with the rank. */
  function podiumColumn(entry, place) {
    if (!entry) {
      return '<div class="podium-col place-' + place + ' empty"></div>';
    }
    const heights = { 1: 'h-1', 2: 'h-2', 3: 'h-3' };
    return '<div class="podium-col place-' + place + '">' +
      '<span class="avatar">' + escapeHtml(initialOf(entry.displayName)) + '</span>' +
      '<span class="podium-name">' + escapeHtml(entry.displayName) + '</span>' +
      '<span class="podium-pts">' + escapeHtml(entry.points) + ' pts</span>' +
      '<span class="podium-quiz">' + escapeHtml(entry.quizzes) + ' quizzes</span>' +
      '<div class="podium-box ' + heights[place] + '"><span class="podium-rank">' + place + '</span></div>' +
    '</div>';
  }

  /** 2nd | 1st (taller, middle) | 3rd. */
  function renderPodium(entries) {
    const podium = $('#podium');
    if (!entries || entries.length === 0) {
      podium.innerHTML = '';
      return;
    }
    const first = entries[0];
    const second = entries.length > 1 ? entries[1] : null;
    const third = entries.length > 2 ? entries[2] : null;
    podium.innerHTML = podiumColumn(second, 2) + podiumColumn(first, 1) + podiumColumn(third, 3);
  }

  function renderEntries(entries, you) {
    const body = $('#leaderboard-body');
    if (!entries || entries.length === 0) {
      body.innerHTML = '<tr><td colspan="4" class="empty-row">No rankings yet in this period. Finish a quiz to be the first.</td></tr>';
      return;
    }
    // The table lists everyone (podium shows the top 3 as a visual,
    // but the full ranking stays visible below it).
    body.innerHTML = entries.map(function (entry) {
      const isYou = you && entry.rank === you.rank;
      const rankClass = entry.rank <= 3 ? ' rank-' + entry.rank : '';
      const rank = entry.rank < 10 ? '0' + entry.rank : String(entry.rank);
      return '<tr' + (isYou ? ' class="you-row"' : '') + '>' +
        '<td class="rank-cell' + rankClass + '">' + escapeHtml(rank) + '</td>' +
        '<td><div class="lb-name"><span class="avatar">' + escapeHtml(initialOf(entry.displayName)) + '</span>' +
          '<span>' + escapeHtml(entry.displayName) + (isYou ? ' <span class="badge">You</span>' : '') + '</span></div></td>' +
        '<td class="pts">' + escapeHtml(entry.points) + '<small>pts</small></td>' +
        '<td>' + escapeHtml(entry.quizzes) + '</td></tr>';
    }).join('');
  }

  function setPeriodTabs(period) {
    $all('.period-tab').forEach(function (tab) {
      const active = tab.id === 'period-' + period;
      tab.classList.toggle('active', active);
      tab.setAttribute('aria-selected', active ? 'true' : 'false');
    });
  }

  async function load(period) {
    currentPeriod = period;
    setPeriodTabs(period);
    hideBanner($('#leaderboard-error'));
    setLoading($('#leaderboard-loading'), true);
    try {
      const data = await api.leaderboard(period);
      renderPodium(data.entries);
      renderEntries(data.entries, data.you);
      renderYourRank(data.you);
    } catch (error) {
      showBanner($('#leaderboard-error'), error.message, 'error');
    } finally {
      setLoading($('#leaderboard-loading'), false);
    }
  }

  $('#period-daily').addEventListener('click', function () { load('daily'); });
  $('#period-weekly').addEventListener('click', function () { load('weekly'); });
  $('#period-all').addEventListener('click', function () { load('all'); });

  load(currentPeriod);
})();
