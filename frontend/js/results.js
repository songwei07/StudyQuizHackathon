/* ==========================================================
   results.js - quiz summary (results.html).
   Displays the summary the Java backend returned from
   /api/quiz/finish (saved by quiz.js in sessionStorage).
   ========================================================== */

(async function () {
  await initSession();

  const result = JSON.parse(sessionStorage.getItem('studyquiz_last_result') || 'null');
  if (!result) {
    showBanner($('#result-error'), 'No recent quiz result found. Take a quiz first.', 'error');
    return;
  }

  $('#result-topic').textContent = result.topic;
  $('#score-percent').textContent = formatPercent(result.accuracy);
  $('#score-circle').style.setProperty('--score', result.accuracy);
  $('#score-circle').setAttribute('aria-label', 'Score ' + formatPercent(result.accuracy));
  $('#score-detail').textContent = result.correct + ' out of ' + result.total + ' correct';
  $('#result-message').textContent = result.message || '';
  $('#stat-correct').textContent = result.correct + '/' + result.total;
  $('#stat-time').textContent = formatClock(result.secondsTaken);
  $('#stat-points').textContent = result.countsForLeaderboard ? '+' + result.pointsEarned : '-';

  $('#result-card').classList.remove('hidden');
  if (result.timedOut) { $('#timeout-banner').classList.remove('hidden'); }

  // Guests are invited to sign up; the backend already refused them leaderboard points.
  if (!result.countsForLeaderboard) {
    $('#guest-prompt').classList.remove('hidden');
    $('#guest-signup-button').addEventListener('click', function () {
      openAuthDialog('signup', 'Sign up to earn points and join the leaderboard.');
    });
  }
})();
