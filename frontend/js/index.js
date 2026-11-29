/* ==========================================================
   index.js - the Overview dashboard (index.html).
   Guests can use everything here. All numbers come from the
   Java backend; this file only displays them.
   ========================================================== */

(async function () {
  const user = await initSession();
  const member = isMember(user);

  $('#welcome-message').textContent = member
    ? 'Back where you left off, ' + user.displayName + '.'
    : 'StudyQuiz writes the questions, checks every answer in Java, and keeps your progress on this computer.';
  $('#guest-note').classList.toggle('hidden', member);
  $('#guest-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });

  let firstRecommendation = null;

  /* ---------- hero: pointer glow + decorative teaser ---------- */
  const hero = $('#hero');
  hero.addEventListener('pointermove', function (event) {
    const box = hero.getBoundingClientRect();
    hero.style.setProperty('--mx', (event.clientX - box.left) + 'px');
    hero.style.setProperty('--my', (event.clientY - box.top) + 'px');
  });

  // The teaser is just for fun (gravity is option 2). It is never sent to the backend or scored.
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
      $('#teaser-hint').textContent = picked === TEASER_RIGHT ? 'Exactly. You’re a natural.' : 'It’s gravity. Now you know!';
    });
  });

  /* ---------- quick start and topic entry ---------- */
  $('#quick-start-button').addEventListener('click', function () {
    if (firstRecommendation) {
      launchQuiz({ source: 'AI', topic: firstRecommendation.topic, difficulty: firstRecommendation.difficulty, count: 10, timed: false });
    } else {
      window.location.href = 'study-quiz.html';
    }
  });

  function openSetupFor(topic) {
    window.location.href = 'study-quiz.html?topic=' + encodeURIComponent(topic);
  }
  $('#hero-topic-form').addEventListener('submit', function (event) {
    event.preventDefault();
    const topic = $('#hero-topic-input').value.trim();
    if (topic) { openSetupFor(topic); }
  });
  $all('.idea-link').forEach(function (link) {
    link.addEventListener('click', function () { openSetupFor(link.dataset.topic); });
  });

  /* ---------- rendering the backend data ---------- */
  function renderStats(stats) {
    $('#stat-quizzes').textContent = stats.quizzesTaken;
    $('#stat-questions').textContent = stats.questionsAnswered;
    $('#stat-accuracy').textContent = stats.questionsAnswered ? formatPercent(stats.accuracy) : '-';
    $('#stat-time').textContent = formatStudyTime(stats.studySeconds);
  }

  function levelLabel(difficulty) {
    const text = String(difficulty || '');
    return text.charAt(0) + text.slice(1).toLowerCase();
  }

  function renderRecent(recent) {
    const body = $('#recent-body');
    if (!recent || recent.length === 0) {
      body.innerHTML = '<tr><td colspan="4" class="empty-row">A blank page. A lot of possibility.<br>Your first quiz will show up right here.</td></tr>';
      return;
    }
    body.innerHTML = recent.map(function (item) {
      const percent = item.total ? Math.round((item.correct * 100) / item.total) : 0;
      return '<tr><td class="cell-strong">' + escapeHtml(item.topic) + '</td>' +
        '<td class="cell-muted">' + escapeHtml(formatShortDate(item.timestamp)) + '</td>' +
        '<td>' + escapeHtml(item.correct) + '/' + escapeHtml(item.total) + '<span class="score-pill">' + percent + '%</span></td>' +
        '<td>' + difficultyBadge(item.difficulty) + '</td></tr>';
    }).join('');
  }

  function renderGoals(goals) {
    const section = $('#goals-section');
    if (!goals || goals.length === 0) {
      section.classList.add('hidden');
      return;
    }
    const done = goals.filter(function (goal) { return goal.done; }).length;
    const circle = 396; // circumference of the ring (2 x pi x 63)
    const filled = Math.round((done / goals.length) * circle);
    $('#goals-ring').innerHTML =
      '<svg viewBox="0 0 144 144" role="img" aria-label="' + done + ' of ' + goals.length + ' daily goals completed">' +
        '<circle class="ring-track" cx="72" cy="72" r="63"/>' +
        '<circle class="ring-fill" cx="72" cy="72" r="63" stroke-dasharray="' + filled + ' ' + circle + '"/></svg>' +
      '<div class="ring-text"><strong>' + done + '<span>/ ' + goals.length + '</span></strong><p>goals done today</p></div>';

    const icons = ['book', 'spark', 'clock', 'target'];
    $('#goals-list').innerHTML = goals.map(function (goal, index) {
      return '<li class="goal-item' + (goal.done ? ' done' : '') + '">' +
        '<div class="goal-top"><span class="icon">' + iconSvg(icons[index % icons.length]) + '</span>' +
        '<span class="name">' + escapeHtml(goal.label) + '</span>' +
        '<span class="count">' + escapeHtml(goal.current) + '/' + escapeHtml(goal.target) + '</span></div>' +
        '<progress max="' + escapeHtml(goal.target) + '" value="' + escapeHtml(goal.current) + '" aria-label="' + escapeHtml(goal.label) + '"></progress></li>';
    }).join('');
  }

  const ART_TINTS = ['green', 'orange', 'purple', 'blue'];
  const ART_ICONS = ['flask', 'math', 'globe', 'code'];

  function renderRecommendations(recommendations) {
    const grid = $('#recommend-grid');
    if (!recommendations || recommendations.length === 0) {
      grid.innerHTML = '<div class="panel panel-pad"><p class="muted">Take a quiz and we will suggest what to practise next.</p></div>';
      return;
    }
    firstRecommendation = recommendations[0];
    grid.innerHTML = recommendations.map(function (item, index) {
      return '<button type="button" class="panel topic-card recommend-card" data-index="' + index + '" style="animation-delay:' + (index * 70 + 220) + 'ms">' +
        '<div class="topic-art art-' + ART_TINTS[index % 4] + '" aria-hidden="true">' +
          '<span class="art-ring big"></span><span class="art-ring small"></span>' +
          '<span class="art-symbol"><span class="icon">' + iconSvg(ART_ICONS[index % 4]) + '</span></span>' +
          '<span class="topic-no">0' + (index + 1) + '</span></div>' +
        '<div class="topic-body"><div class="topic-title"><span>' + escapeHtml(item.topic) + '</span><span class="icon">' + iconSvg('arrow') + '</span></div>' +
        '<p class="topic-caption">' + escapeHtml(item.reason) + '</p>' +
        '<p class="topic-meta">' + escapeHtml(levelLabel(item.difficulty)) + ' <span aria-hidden="true">&middot;</span> 10 questions</p></div></button>';
    }).join('');
    $all('.recommend-card', grid).forEach(function (card) {
      card.addEventListener('click', function () {
        const pick = recommendations[Number(card.dataset.index)];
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
