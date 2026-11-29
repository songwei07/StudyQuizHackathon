/* ==========================================================
   index.js - the Overview page (index.html).
   Upload hero + learning history with retry + streak.
   All numbers come from the Java backend; this file only
   displays them.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);

  $('#welcome-message').textContent = member
    ? 'Back where you left off, ' + user.displayName + '.'
    : 'StudyQuiz writes the questions, checks every answer in Java, and keeps your progress on this computer.';
  $('#guest-note').classList.toggle('hidden', member);
  $('#guest-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });

  /* ---------- hero teaser (decorative, never scored) ---------- */
  const TEASER_RIGHT = 1;
  $all('#teaser-options .teaser-option').forEach(function (button) {
    button.addEventListener('click', function () {
      const picked = Number(button.dataset.index);
      $all('#teaser-options .teaser-option').forEach(function (other) {
        const index = Number(other.dataset.index);
        other.classList.toggle('right', index === TEASER_RIGHT);
        other.classList.toggle('wrong', index === picked && picked !== TEASER_RIGHT);
        $('.dot', other).innerHTML = index === TEASER_RIGHT ? iconSvg('check') : '';
      });
      $('#teaser-hint').textContent = picked === TEASER_RIGHT ? 'Exactly. You\u2019re a natural.' : 'It\u2019s gravity. Now you know!';
    });
  });

  /* ---------- learning history with retry ---------- */
  function renderHistory(history) {
    const body = $('#history-body');
    if (!history || history.length === 0) {
      body.innerHTML = '<tr><td colspan="5" class="empty-row">No quizzes yet. Upload your notes or type a topic to start.</td></tr>';
      return;
    }
    body.innerHTML = history.map(function (item) {
      const percent = item.total ? Math.round((item.correct * 100) / item.total) : 0;
      return '<tr>' +
        '<td class="cell-muted">' + escapeHtml(formatShortDate(item.timestamp)) + '</td>' +
        '<td class="cell-strong">' + escapeHtml(item.topic) + '</td>' +
        '<td class="cell-muted">' + escapeHtml(item.total) + '</td>' +
        '<td>' + escapeHtml(item.correct) + '/' + escapeHtml(item.total) +
          '<span class="score-pill">' + percent + '%</span></td>' +
        '<td><button type="button" class="btn btn-secondary btn-sm retry-button" data-topic="' +
          escapeHtml(item.topic) + '" data-difficulty="' + escapeHtml(item.difficulty) + '">Retry</button></td>' +
      '</tr>';
    }).join('');
    $all('.retry-button', body).forEach(function (button) {
      button.addEventListener('click', function () {
        launchQuiz({
          source: 'AI',
          topic: button.dataset.topic,
          difficulty: button.dataset.difficulty === 'MIXED' ? 'ANY' : button.dataset.difficulty,
          count: 10,
          timed: false
        });
      });
    });
  }

  /* ---------- streak ---------- */
  function renderStreak(streak) {
    $('#streak-count').textContent = streak;
    $('#streak-plural').textContent = streak === 1 ? '' : 's';
    const dots = $('#streak-dots');
    dots.innerHTML = '';
    for (let i = 0; i < 7; i++) {
      const dot = document.createElement('span');
      dot.className = 'streak-dot' + (i < streak ? ' lit' : '');
      dots.appendChild(dot);
    }
  }

  /* ---------- recommendations ---------- */
  function renderRecommendations(recommendations) {
    const grid = $('#recommend-grid');
    if (!recommendations || recommendations.length === 0) {
      grid.innerHTML = '<div class="panel panel-pad"><p class="muted">Take a quiz and we will suggest what to practise next.</p></div>';
      return;
    }
    grid.innerHTML = recommendations.map(function (item) {
      return '<button type="button" class="panel topic-card recommend-card" data-topic="' +
        escapeHtml(item.topic) + '" data-difficulty="' + escapeHtml(item.difficulty) + '">' +
        '<div class="topic-body"><div class="topic-title"><span>' + escapeHtml(item.topic) + '</span>' +
        '<span class="icon">' + iconSvg('arrow') + '</span></div>' +
        '<p class="topic-caption">' + escapeHtml(item.reason) + '</p></div></button>';
    }).join('');
    $all('.recommend-card', grid).forEach(function (card) {
      card.addEventListener('click', function () {
        launchQuiz({
          source: 'AI',
          topic: card.dataset.topic,
          difficulty: card.dataset.difficulty,
          count: 10,
          timed: false
        });
      });
    });
  }

  try {
    const data = await api.dashboard();
    renderHistory(data.history);
    renderStreak(data.streak || 0);
    renderRecommendations(data.recommendations);
  } catch (error) {
    showBanner($('#dashboard-error'), error.message, 'error');
  } finally {
    setLoading($('#dashboard-loading'), false);
  }
})();
