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
    ? 'Welcome back, ' + user.displayName + '. Pick up your revision loop right where you left off.'
    : 'StudyMate reads your lecture notes, diagnoses knowledge gaps, tracks every mistake, and plans your daily exam revision.';
  $('#guest-note').classList.toggle('hidden', member);
  $('#guest-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });

  /* ---------- learning history with retry ---------- */
  function renderHistory(history) {
    const body = $('#history-body');
    if (!history || history.length === 0) {
      body.innerHTML = '<tr><td colspan="5" class="empty-row">No quizzes yet. Upload your notes or type a topic to start.</td></tr>';
      return;
    }
    body.innerHTML = history.map(function (item) {
      const percent = item.total ? Math.round((item.correct * 100) / item.total) : 0;
      const pillClass = percent >= 80 ? 'score-pill' : (percent >= 50 ? 'score-pill score-mid' : 'score-pill score-low');
      return '<tr>' +
        '<td class="cell-muted">' + escapeHtml(formatShortDate(item.timestamp)) + '</td>' +
        '<td class="cell-strong">' + escapeHtml(item.topic) + '</td>' +
        '<td class="cell-muted">' + escapeHtml(item.total) + '</td>' +
        '<td>' + escapeHtml(item.correct) + '/' + escapeHtml(item.total) +
          '<span class="' + pillClass + '">' + percent + '%</span></td>' +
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
    // A streak of 0 shows a dim flame; any streak lights it up.
    $('.streak-panel').classList.toggle('is-idle', !streak);
    const foot = $('#streak-foot');
    if (foot) {
      foot.textContent = streak > 0
        ? 'You are on a roll. Complete one quiz tomorrow to extend your streak.'
        : 'Finish one quiz today to ignite your study streak.';
    }
  }

  /* ---------- recommendations ---------- */
  function topicIconFor(topic) {
    const t = String(topic || '').toLowerCase();
    if (t.indexOf('java') !== -1 || t.indexOf('code') !== -1 || t.indexOf('program') !== -1 || t.indexOf('data') !== -1) { return 'code'; }
    if (t.indexOf('trig') !== -1 || t.indexOf('math') !== -1 || t.indexOf('calc') !== -1 || t.indexOf('algebra') !== -1) { return 'math'; }
    if (t.indexOf('cyber') !== -1 || t.indexOf('security') !== -1 || t.indexOf('net') !== -1) { return 'shield'; }
    if (t.indexOf('chem') !== -1 || t.indexOf('bio') !== -1 || t.indexOf('phys') !== -1) { return 'flask'; }
    return 'book';
  }

  function renderRecommendations(recommendations) {
    const grid = $('#recommend-grid');
    if (!recommendations || recommendations.length === 0) {
      grid.innerHTML = '<div class="panel panel-pad"><p class="muted">Take a quiz and we will suggest what to practise next.</p></div>';
      return;
    }
    const tints = ['tint-lime', 'tint-cobalt', 'tint-amber'];
    grid.innerHTML = recommendations.map(function (item, idx) {
      return '<button type="button" class="topic-card recommend-card" data-topic="' +
        escapeHtml(item.topic) + '" data-difficulty="' + escapeHtml(item.difficulty) + '">' +
        '<div class="topic-card-top">' +
          '<span class="tile ' + tints[idx % tints.length] + '"><span class="icon">' + iconSvg(topicIconFor(item.topic)) + '</span></span>' +
          difficultyBadge(item.difficulty) +
        '</div>' +
        '<div><div class="topic-title"><span>' + escapeHtml(item.topic) + '</span>' +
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

  /* ---------- today's focus (exam countdown + mistake notebook) ---------- */
  function renderStudyFocus(upcomingExam, unresolvedMistakes) {
    const examSlot = $('#focus-exam');
    if (examSlot) {
      if (upcomingExam) {
        const daysLabel = upcomingExam.daysLeft === 0
          ? 'Exam is today'
          : (upcomingExam.daysLeft + ' day' + (upcomingExam.daysLeft === 1 ? '' : 's') + ' left');
        examSlot.innerHTML =
          '<div class="focus-exam-row">' +
            '<strong>' + escapeHtml(upcomingExam.subject) + '</strong>' +
            '<span class="badge badge-warning">' + escapeHtml(daysLabel) + '</span>' +
          '</div>' +
          '<p class="muted" style="font-size:13px;margin-top:6px">' +
            escapeHtml(upcomingExam.tasksDone) + ' of ' + escapeHtml(upcomingExam.tasksTotal) +
            ' study blocks done today &middot; ' + escapeHtml(upcomingExam.dailyMinutes) + ' min/day</p>';
      } else {
        examSlot.innerHTML = '<p class="muted" style="font-size:13px">No exam scheduled yet. <a href="planner.html">Add an exam date</a> for a personalized daily revision plan.</p>';
      }
    }
    const badge = $('#focus-mistakes-count');
    const count = Number(unresolvedMistakes) || 0;
    if (badge) {
      badge.textContent = count + ' open';
      badge.className = count > 0 ? 'badge badge-danger' : 'badge badge-success';
    }
    const gapsStatus = $('#cycle-gaps-status');
    if (gapsStatus) {
      gapsStatus.textContent = count > 0
        ? (count + ' mistake' + (count === 1 ? '' : 's') + ' to fix \u2192')
        : 'All clear \u00b7 View mastery \u2192';
    }
    const planStatus = $('#cycle-plan-status');
    if (planStatus && upcomingExam) {
      planStatus.textContent = upcomingExam.daysLeft + 'd left \u00b7 '
        + upcomingExam.tasksDone + '/' + upcomingExam.tasksTotal + ' done \u2192';
    }
  }

  try {
    const data = await api.dashboard();
    renderHistory(data.history);
    renderStreak(data.streak || 0);
    renderStudyFocus(data.upcomingExam, data.unresolvedMistakes);
    renderRecommendations(data.recommendations);
  } catch (error) {
    showBanner($('#dashboard-error'), error.message, 'error');
  } finally {
    setLoading($('#dashboard-loading'), false);
  }
})();
