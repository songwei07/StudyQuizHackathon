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
  $('#score-percent').textContent = Math.round(Number(result.accuracy) || 0);
  $('#score-detail').textContent = result.correct + ' out of ' + result.total + ' correct';
  $('#result-message').textContent = result.message || '';
  $('#stat-time').textContent = formatClock(result.secondsTaken);
  $('#stat-points').textContent = result.countsForLeaderboard ? '+' + result.pointsEarned : '-';

  $('#result-card').classList.remove('hidden');
  if (result.timedOut) { $('#timeout-banner').classList.remove('hidden'); }

  /* ---------- revise the wrong questions ---------- */
  const wrong = result.wrongQuestions || [];
  if (wrong.length > 0) {
    $('#revise-count').textContent = wrong.length;
    $('#revise-plural').textContent = wrong.length === 1 ? '' : 's';
    $('#revise-box').classList.remove('hidden');
    $('#revise-button').addEventListener('click', function () {
      // One line per wrong question: "question -> correct answer".
      // The Java backend builds the revision prompt from this data.
      const data = wrong.map(function (q) {
        return q.text + ' -> ' + q.correctAnswer;
      }).join('\n');
      launchQuiz({
        source: 'WRONG',
        topic: data,
        difficulty: 'ANY',
        count: Math.min(10, Math.max(5, wrong.length + 2)),
        timed: false
      });
    });
  }

  // Guests are invited to sign up; the backend already refused them leaderboard points.
  if (!result.countsForLeaderboard) {
    $('#guest-prompt').classList.remove('hidden');
    $('#guest-signup-button').addEventListener('click', function () {
      openAuthDialog('signup', 'Sign up to earn points and join the leaderboard.');
    });
  }

  // Bonus section under the result card: YouTube search links for this topic.
  loadTopicVideos('topic-videos', result.topic);
})();
