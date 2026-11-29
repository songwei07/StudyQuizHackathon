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
    $('#stat-avg-time').textContent = hasData ? Math.round(totals.avgSecondsPerQuestion) + ' s' : '-';
    $('#stat-study-time').textContent = formatStudyTime(totals.studySeconds);
  }

  function renderActivity(days) {
    const chart = $('#activity-chart');
    const max = Math.max.apply(null, days.map(function (d) { return d.questions; }).concat([1]));
    chart.innerHTML = days.map(function (day) {
      const height = Math.round((day.questions / max) * 80);
      return '<div class="bar-col">' +
        '<span class="bar-value">' + escapeHtml(day.questions) + '</span>' +
        '<div class="bar" style="height:' + height + '%"></div>' +
        '<span class="bar-label">' + escapeHtml(day.date.slice(5)) + '</span></div>';
    }).join('');
  }

  function renderTopicBars(containerId, topics, emptyText) {
    const container = $(containerId);
    if (!topics || topics.length === 0) {
      container.innerHTML = '<p class="muted">' + escapeHtml(emptyText) + '</p>';
      return;
    }
    container.innerHTML = topics.map(function (t) {
      return '<div class="topic-bar"><div class="topic-bar-top"><span>' + escapeHtml(t.topic) + '</span><span>' +
        escapeHtml(formatPercent(t.accuracy)) + '</span></div>' +
        '<progress max="100" value="' + escapeHtml(Math.round(t.accuracy)) + '" aria-label="' + escapeHtml(t.topic) + ' accuracy"></progress></div>';
    }).join('');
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
      return '<tr><td class="cell-muted">' + escapeHtml(formatShortDate(h.timestamp)) +
        '</td><td class="cell-strong">' + escapeHtml(h.topic) +
        '</td><td class="cell-muted">' + escapeHtml(h.total) +
        '</td><td><span class="score-pill">' + escapeHtml(h.correct) + '/' + escapeHtml(h.total) +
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
    renderHistory(data.history);
  } catch (error) {
    showBanner($('#progress-error'), error.message, 'error');
  } finally {
    setLoading($('#progress-loading'), false);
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
