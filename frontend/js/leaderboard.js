/* ==========================================================
   leaderboard.js - rankings (leaderboard.html).
   The Java backend sorts and ranks; this file only shows it.
   Guests can look, but only members appear on the board.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);

  function renderYourRank(you) {
    const card = $('#your-rank-card');
    const text = $('#your-rank-text');
    card.classList.remove('hidden');

    if (!member) {
      text.textContent = 'You are studying as a guest. Guests cannot submit leaderboard scores, so sign up to earn points and appear here.';
      $('#guest-signup-button').classList.remove('hidden');
      $('#guest-signup-button').addEventListener('click', function () {
        openAuthDialog('signup', 'Sign up to earn points and join the leaderboard.');
      });
    } else if (you) {
      text.textContent = 'You are ranked #' + you.rank + ' with ' + you.points + ' points from ' + you.quizzes + ' completed quizzes.';
    } else {
      text.textContent = 'Complete a quiz to earn points and join the ranking.';
    }
  }

  function renderEntries(entries, you) {
    const body = $('#leaderboard-body');
    if (!entries || entries.length === 0) {
      body.innerHTML = '<tr><td colspan="4" class="empty-row">No rankings yet. Be the first to finish a quiz!</td></tr>';
      return;
    }
    body.innerHTML = entries.map(function (entry) {
      const isYou = you && entry.rank === you.rank;
      const rankClass = entry.rank <= 3 ? ' rank-' + entry.rank : '';
      return '<tr' + (isYou ? ' class="you-row"' : '') + '>' +
        '<td class="rank-cell' + rankClass + '">#' + escapeHtml(entry.rank) + '</td>' +
        '<td>' + escapeHtml(entry.displayName) + (isYou ? ' <span class="badge">You</span>' : '') + '</td>' +
        '<td>' + escapeHtml(entry.points) + '</td>' +
        '<td>' + escapeHtml(entry.quizzes) + '</td></tr>';
    }).join('');
  }

  try {
    const data = await api.leaderboard();
    renderYourRank(data.you);
    renderEntries(data.entries, data.you);
  } catch (error) {
    showBanner($('#leaderboard-error'), error.message, 'error');
  } finally {
    setLoading($('#leaderboard-loading'), false);
  }
})();
