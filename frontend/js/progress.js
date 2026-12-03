/* ==========================================================
   progress.js - learning progress (progress.html).
   Displays statistics calculated by the Java backend.
   ========================================================== */

(async function () {
  const user = await initSession();

  if (!isMember(user)) {
    $('#guest-note').classList.remove('hidden');
    $('#guest-signup-button').addEventListener('click', function () { openAuthDialog('signup'); });
  }

  function renderTotals(totals) {
    const hasData = totals.questionsAnswered > 0;
    $('#stat-quizzes').textContent = totals.quizzes;
    $('#stat-questions').textContent = totals.questionsAnswered;
    $('#stat-split').textContent = totals.correct + ' / ' + totals.incorrect;
    $('#stat-accuracy').textContent = hasData ? formatPercent(totals.accuracy) : '-';
    $('#stat-study-time').textContent = formatStudyTime(totals.studySeconds);
  }

  function renderActivity(days) {
    const chart = $('#activity-chart');
    if (!chart) { return; }
    if (!days || days.length === 0) {
      chart.innerHTML = '<p class="muted">No activity in the last 7 days yet.</p>';
      return;
    }
    const max = Math.max.apply(null, days.map(function (d) { return d.questions; }).concat([1]));
    chart.innerHTML = days.map(function (day) {
      const height = day.questions > 0 ? Math.max(12, Math.round((day.questions / max) * 80)) : 4;
      return '<div class="bar-col">' +
        '<span class="bar-value">' + escapeHtml(day.questions) + '</span>' +
        '<div class="bar' + (day.questions === 0 ? ' bar-zero' : '') + '" style="height:' + height + '%"></div>' +
        '<span class="bar-label">' + escapeHtml(day.date.slice(5)) + '</span></div>';
    }).join('');
  }

  function masteryBadgeClass(band) {
    if (band === 'Strong') { return 'badge badge-success'; }
    if (band === 'Good') { return 'badge badge-info'; }
    if (band === 'Average') { return 'badge badge-warning'; }
    return 'badge badge-danger';
  }

  /** Knowledge Gap Tracker: full mastery list with Practice + Ask Tutor actions. */
  function renderMastery(rows) {
    const container = $('#mastery-list');
    if (!container) { return; }
    if (!rows || rows.length === 0) {
      container.innerHTML = '<p class="muted" style="margin-top:14px">Complete a quiz to track your topic mastery and knowledge gaps.</p>';
      return;
    }
    container.innerHTML = rows.map(function (row) {
      const pct = Math.round(Number(row.accuracy) || 0);
      const mistakesNote = row.unresolvedMistakes > 0
        ? ' &middot; ' + row.unresolvedMistakes + ' open mistake' + (row.unresolvedMistakes === 1 ? '' : 's')
        : '';
      return '<div class="mastery-row">' +
        '<div class="mastery-head">' +
          '<div><strong>' + escapeHtml(row.topic) + '</strong>' +
          '<span class="mastery-sub">' + escapeHtml(row.totalQuestions) + ' Qs' + mistakesNote + '</span></div>' +
          '<div class="mastery-right">' +
            '<span class="' + masteryBadgeClass(row.band) + '">' + escapeHtml(row.band) + '</span>' +
            '<span class="mono mastery-pct">' + escapeHtml(formatPercent(row.accuracy)) + '</span>' +
          '</div>' +
        '</div>' +
        '<progress max="100" value="' + pct + '" aria-label="' + escapeHtml(row.topic) + ' mastery"></progress>' +
        '<div class="mastery-actions">' +
          '<button type="button" class="text-link mastery-practice-btn" data-topic="' + escapeHtml(row.topic) +
            '" data-difficulty="' + (pct < 60 ? 'EASY' : 'MEDIUM') + '">Practice topic</button>' +
          '<a class="text-link" href="tutor.html?topic=' + encodeURIComponent(row.topic) + '">Ask AI Tutor</a>' +
        '</div>' +
      '</div>';
    }).join('');

    $all('.mastery-practice-btn', container).forEach(function (btn) {
      btn.addEventListener('click', function () {
        launchQuiz({
          source: 'AI',
          topic: btn.dataset.topic,
          difficulty: btn.dataset.difficulty,
          count: 5,
          timed: false
        });
      });
    });
  }

  /* ---------- AI Mistake Notebook ---------- */
  let allMistakes = [];
  let activeTopicFilter = 'ALL';

  function renderMistakeFilters() {
    const bar = $('#mistake-filters');
    if (!bar) { return; }
    const showResolved = $('#show-resolved-mistakes') && $('#show-resolved-mistakes').checked;
    const visible = allMistakes.filter(function (m) { return showResolved || m.status !== 'RESOLVED'; });
    const topics = [];
    visible.forEach(function (m) {
      if (topics.indexOf(m.topic) === -1) { topics.push(m.topic); }
    });
    if (topics.length <= 1) {
      bar.innerHTML = '';
      activeTopicFilter = 'ALL';
      return;
    }
    if (activeTopicFilter !== 'ALL' && topics.indexOf(activeTopicFilter) === -1) {
      activeTopicFilter = 'ALL';
    }
    bar.innerHTML = '<button type="button" class="chip' + (activeTopicFilter === 'ALL' ? ' selected' : '') + '" data-filter="ALL">All topics</button>' +
      topics.map(function (t) {
        return '<button type="button" class="chip' + (activeTopicFilter === t ? ' selected' : '') + '" data-filter="' + escapeHtml(t) + '">' + escapeHtml(t) + '</button>';
      }).join('');
    $all('.chip', bar).forEach(function (chip) {
      chip.addEventListener('click', function () {
        activeTopicFilter = chip.dataset.filter;
        renderMistakes();
      });
    });
  }

  function renderMistakes() {
    const list = $('#mistakes-list');
    const empty = $('#mistakes-empty');
    const practiceBtn = $('#practice-mistakes-btn');
    setLoading($('#mistakes-loading'), false);

    renderMistakeFilters();
    const showResolved = $('#show-resolved-mistakes') && $('#show-resolved-mistakes').checked;
    const unresolved = allMistakes.filter(function (m) { return m.status !== 'RESOLVED'; });
    practiceBtn.classList.toggle('hidden', unresolved.length === 0);

    const shown = allMistakes.filter(function (m) {
      if (!showResolved && m.status === 'RESOLVED') { return false; }
      if (activeTopicFilter !== 'ALL' && m.topic !== activeTopicFilter) { return false; }
      return true;
    });

    if (shown.length === 0) {
      list.innerHTML = '';
      empty.classList.remove('hidden');
      return;
    }
    empty.classList.add('hidden');

    list.innerHTML = shown.map(function (m) {
      const resolved = m.status === 'RESOLVED';
      return '<li class="mistake-card' + (resolved ? ' is-resolved' : '') + '">' +
        '<div class="mistake-head">' +
          '<div class="quiz-meta" style="margin-top:0">' +
            '<span class="badge badge-info">' + escapeHtml(m.topic) + '</span>' +
            difficultyBadge(m.difficulty) +
            (resolved ? '<span class="badge badge-success">Mastered</span>' : '<span class="badge badge-danger">Needs review</span>') +
          '</div>' +
          '<span class="hint mono">' + escapeHtml(formatShortDate(m.recordedAt)) + '</span>' +
        '</div>' +
        '<div class="mistake-q">' + formatRichText(m.questionText) + '</div>' +
        '<div class="mistake-answers">' +
          '<div class="mistake-ans wrong"><span>Your answer</span><strong>' + formatInlineMathAndCode(m.studentAnswer) + '</strong></div>' +
          '<div class="mistake-ans right"><span>Correct answer</span><strong>' + formatInlineMathAndCode(m.correctAnswer) + '</strong></div>' +
        '</div>' +
        (m.explanation ? '<div class="mistake-exp">' + formatRichText(m.explanation) + '</div>' : '') +
        '<div class="mistake-actions">' +
          '<button type="button" class="btn btn-secondary btn-sm mistake-toggle" data-id="' + escapeHtml(m.mistakeId) + '" data-resolved="' + (resolved ? '0' : '1') + '">' +
            (resolved ? 'Reopen' : 'Mark mastered') + '</button>' +
          '<a class="btn btn-ghost btn-sm" href="tutor.html?topic=' + encodeURIComponent(m.topic) +
            '&q=' + encodeURIComponent('Help me understand why the answer to "' + m.questionText + '" is "' + m.correctAnswer + '".') + '">Ask AI Tutor</a>' +
          '<button type="button" class="btn btn-ghost btn-sm mistake-delete" data-id="' + escapeHtml(m.mistakeId) + '">Delete</button>' +
        '</div>' +
      '</li>';
    }).join('');

    $all('.mistake-toggle', list).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.dataset.id;
        const nextResolved = btn.dataset.resolved === '1';
        try {
          await api.setMistakeStatus(id, nextResolved);
          allMistakes.forEach(function (m) {
            if (m.mistakeId === id) { m.status = nextResolved ? 'RESOLVED' : 'UNRESOLVED'; }
          });
          renderMistakes();
          showToast(nextResolved ? 'Marked as mastered!' : 'Moved back to review.', 'success');
        } catch (error) {
          showToast(error.message, 'error');
        }
      });
    });

    $all('.mistake-delete', list).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.dataset.id;
        try {
          await api.deleteMistake(id);
          allMistakes = allMistakes.filter(function (m) { return m.mistakeId !== id; });
          renderMistakes();
          showToast('Removed from Mistake Notebook.', 'success');
        } catch (error) {
          showToast(error.message, 'error');
        }
      });
    });
  }

  if ($('#show-resolved-mistakes')) {
    $('#show-resolved-mistakes').addEventListener('change', renderMistakes);
  }
  if ($('#practice-mistakes-btn')) {
    $('#practice-mistakes-btn').addEventListener('click', function () {
      const unresolved = allMistakes.filter(function (m) {
        if (m.status === 'RESOLVED') { return false; }
        if (activeTopicFilter !== 'ALL' && m.topic !== activeTopicFilter) { return false; }
        return true;
      });
      if (unresolved.length === 0) { return; }
      const data = unresolved.slice(0, 10).map(function (m) {
        return m.questionText + ' -> ' + m.correctAnswer;
      }).join('\n');
      launchQuiz({
        source: 'WRONG',
        topic: data,
        difficulty: 'ANY',
        count: Math.min(10, Math.max(5, unresolved.length + 2)),
        timed: false
      });
    });
  }

  function renderHistory(history) {
    const body = $('#history-body');
    if (!history || history.length === 0) {
      body.innerHTML = '<tr><td colspan="5" class="empty-row">No quizzes yet. Take your first quiz to see it here.</td></tr>';
      return;
    }
    // The backend already lists the newest attempt first.
    body.innerHTML = history.map(function (h) {
      const percent = h.total ? Math.round((h.correct * 100) / h.total) : 0;
      const pillClass = percent >= 80 ? 'score-pill' : (percent >= 50 ? 'score-pill score-mid' : 'score-pill score-low');
      return '<tr><td class="cell-muted">' + escapeHtml(formatShortDate(h.timestamp)) +
        '</td><td class="cell-strong">' + escapeHtml(h.topic) +
        '</td><td class="cell-muted">' + escapeHtml(h.total) +
        '</td><td><span class="' + pillClass + '">' + escapeHtml(h.correct) + '/' + escapeHtml(h.total) +
        ' &middot; ' + percent + '%</span></td>' +
        '<td><button type="button" class="btn btn-secondary btn-sm retry-button" data-topic="' +
          escapeHtml(h.topic) + '" data-difficulty="' + escapeHtml(h.difficulty) + '">Retry</button></td></tr>';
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

  function renderFlags(flagList) {
    const list = $('#flags-list');
    setLoading($('#flags-loading'), false);
    if (!flagList || flagList.length === 0) {
      $('#flags-empty').classList.remove('hidden');
      return;
    }
    list.innerHTML = flagList.map(function (f) {
      return '<li class="video-item" style="cursor:default">' +
        '<span class="tile tint-amber"><span class="icon">' + iconSvg('book') + '</span></span>' +
        '<span><strong>' + escapeHtml(f.questionText) + '</strong>' +
        '<small>Correct answer: ' + escapeHtml(f.correctAnswer) + '</small>' +
        '<em>' + escapeHtml(f.topic) + ' &middot; ' + escapeHtml(f.difficulty) +
        ' &middot; flagged ' + escapeHtml(formatShortDate(f.flaggedAt)) + '</em></span>' +
        '<button type="button" class="text-link" data-flag-id="' + escapeHtml(f.flagId) + '">Reviewed &ndash; remove</button></li>';
    }).join('');
    $all('#flags-list button[data-flag-id]').forEach(function (button) {
      button.addEventListener('click', async function () {
        try {
          await api.removeFlag(button.dataset.flagId);
          button.closest('li').remove();
          if ($('#flags-list').children.length === 0) { $('#flags-empty').classList.remove('hidden'); }
          showToast('Removed from your review list.', 'success');
        } catch (error) {
          showToast(error.message, 'error');
        }
      });
    });
  }

  try {
    const data = await api.progress();
    renderTotals(data.totals);
    renderActivity(data.dailyActivity || []);
    renderMastery(data.topicMastery || []);
    renderHistory(data.history);
  } catch (error) {
    showBanner($('#progress-error'), error.message, 'error');
  } finally {
    setLoading($('#progress-loading'), false);
  }

  try {
    const mistakeData = await api.mistakes(true);
    allMistakes = mistakeData.mistakes || [];
    renderMistakes();
  } catch (error) {
    setLoading($('#mistakes-loading'), false);
    $('#mistakes-empty').textContent = 'Mistake notebook could not be loaded: ' + error.message;
    $('#mistakes-empty').classList.remove('hidden');
  }

  try {
    const flagData = await api.flags();
    renderFlags(flagData.flags);
  } catch (error) {
    setLoading($('#flags-loading'), false);
    $('#flags-empty').textContent = 'Flagged questions could not be loaded: ' + error.message;
    $('#flags-empty').classList.remove('hidden');
  }

  $('#report-button').addEventListener('click', async function () {
    const button = this;
    setBusy(button, true, 'Generating...');
    try {
      const report = await api.progressReport();
      const output = $('#report-output');
      output.textContent = report.content;
      output.classList.remove('hidden');
      offerDownload($('#report-download'), report.fileName, report.content);
      showToast('Report generated.', 'success');
    } catch (error) {
      showToast(error.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });
})();
