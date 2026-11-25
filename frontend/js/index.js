/* ==========================================================
   index.js - the home dashboard (index.html).
   Guests can use everything here. All numbers come from the
   Java backend; this file only displays them.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);

  $('#welcome-title').textContent = member ? 'Welcome back, ' + user.displayName + '!' : 'Welcome to StudyQuiz!';
  $('#guest-banner').classList.toggle('hidden', member);
  $('#guest-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });

  let firstRecommendation = null;

  // Quick start: use the top recommendation, or open the setup page when there is none yet.
  $('#quick-start-button').addEventListener('click', function () {
    if (firstRecommendation) {
      launchQuiz({ source: 'AI', topic: firstRecommendation.topic, difficulty: firstRecommendation.difficulty, count: 10, timed: false });
    } else {
      window.location.href = 'study-quiz.html';
    }
  });

  function renderStats(stats) {
    $('#stat-quizzes').textContent = stats.quizzesTaken;
    $('#stat-questions').textContent = stats.questionsAnswered;
    $('#stat-accuracy').textContent = stats.questionsAnswered ? formatPercent(stats.accuracy) : '-';
    $('#stat-time').textContent = formatStudyTime(stats.studySeconds);
  }

  function renderRecent(recent) {
    const list = $('#recent-list');
    if (!recent || recent.length === 0) {
      list.innerHTML = '<li class="activity-item"><span class="muted">No quizzes yet. Start your first one above!</span></li>';
      return;
    }
    list.innerHTML = recent.map(function (item) {
      return '<li class="activity-item">' +
        '<div><div class="activity-title">' + escapeHtml(item.topic) + ' ' + difficultyBadge(item.difficulty) + '</div>' +
        '<div class="activity-sub">' + escapeHtml(item.timestamp) + '</div></div>' +
        '<span class="badge badge-info">' + escapeHtml(item.correct) + '/' + escapeHtml(item.total) + '</span></li>';
    }).join('');
  }

  function renderGoals(goals) {
    const section = $('#goals-section');
    if (!goals || goals.length === 0) {
      section.classList.add('hidden');
      return;
    }
    $('#goals-list').innerHTML = goals.map(function (goal) {
      return '<li class="goal-item' + (goal.done ? ' done' : '') + '">' +
        '<div class="goal-top"><span>' + escapeHtml(goal.label) + '</span><span>' + escapeHtml(goal.current) + ' / ' + escapeHtml(goal.target) + '</span></div>' +
        '<progress max="' + escapeHtml(goal.target) + '" value="' + escapeHtml(goal.current) + '" aria-label="' + escapeHtml(goal.label) + '"></progress></li>';
    }).join('');
  }

  function renderRecommendations(recommendations) {
    const grid = $('#recommend-grid');
    if (!recommendations || recommendations.length === 0) {
      grid.innerHTML = '<div class="card"><p class="muted">Take a quiz and we will suggest what to practise next.</p></div>';
      return;
    }
    firstRecommendation = recommendations[0];
    grid.innerHTML = recommendations.map(function (item, index) {
      return '<div class="card recommend-card"><div>' +
        '<h3>' + escapeHtml(item.topic) + ' ' + difficultyBadge(item.difficulty) + '</h3>' +
        '<p class="muted">' + escapeHtml(item.reason) + '</p></div>' +
        '<button type="button" class="btn btn-secondary btn-sm" data-index="' + index + '">Start 10-question quiz</button></div>';
    }).join('');
    $all('button[data-index]', grid).forEach(function (button) {
      button.addEventListener('click', function () {
        const pick = recommendations[Number(button.dataset.index)];
        launchQuiz({ source: 'AI', topic: pick.topic, difficulty: pick.difficulty, count: 10, timed: false });
      });
    });
  }

  try {
    const data = await api.dashboard();
    renderStats(data.stats);
    renderRecent(data.recent);
    renderGoals(data.dailyGoals);
    renderRecommendations(data.recommendations);
  } catch (error) {
    showBanner($('#dashboard-error'), error.message, 'error');
  } finally {
    setLoading($('#dashboard-loading'), false);
  }
})();
