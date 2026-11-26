/* ==========================================================
   leaderboard.js - rankings (leaderboard.html).
   The Java backend sorts and ranks; this file only shows it.
   Guests can look, but only members appear on the board.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);

  function renderYourRank(you) {
    $('#your-rank-card').classList.remove('hidden');
    const text = $('#your-rank-text');

    if (!member) {
      text.textContent = 'Guest learner · Not ranked. Guests cannot submit leaderboard scores, so sign up to earn points and appear here.';
      $('#guest-signup-button').classList.remove('hidden');
      $('#guest-signup-button').addEventListener('click', function () {
        openAuthDialog('signup', 'Sign up to earn points and join the leaderboard.');
      });
    } else if (you) {
      $('#your-rank-title').textContent = 'Your seat at the table.';
      text.textContent = 'You are ranked #' + you.rank + ' with ' + you.points + ' points from ' + you.quizzes + ' completed quizzes.';
    } else {
      $('#your-rank-title').textContent = 'Your seat is waiting.';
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
      const rank = entry.rank < 10 ? '0' + entry.rank : String(entry.rank);
      return '<tr' + (isYou ? ' class="you-row"' : '') + '>' +
        '<td class="rank-cell' + rankClass + '">' + escapeHtml(rank) + '</td>' +
        '<td><div class="lb-name"><span class="avatar">' + escapeHtml(initialOf(entry.displayName)) + '</span>' +
          '<span>' + escapeHtml(entry.displayName) + (isYou ? ' <span class="badge">You</span>' : '') + '</span></div></td>' +
        '<td class="pts">' + escapeHtml(entry.points) + '<small>pts</small></td>' +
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
