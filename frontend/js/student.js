/* ==========================================================
   student.js - student dashboard (student.html).
   Shows backend data and starts quizzes. No scoring here.
   ========================================================== */

(function () {
  const user = requireLogin('STUDENT');
  if (!user) { return; }
  initNavbar(user);
  $('#student-name').textContent = user.fullName;

  let subjects = []; // [{name, topics:[...]}] from the backend

  /** Fill the topic dropdown for the chosen subject. */
  function fillTopics() {
    const chosen = subjects.filter(function (s) { return s.name === $('#quiz-subject').value; })[0];
    const topics = chosen ? chosen.topics : [];
    fillSelect($('#quiz-topic'),
      topics.map(function (t) { return { value: t, label: t }; }),
      { value: '', label: 'All topics (mixed)' });
  }

  function renderSummary(summary) {
    $('#stat-attempts').textContent = summary.attemptsTaken;
    $('#stat-average').textContent = formatPercent(summary.averageScore);
    $('#stat-best').textContent = formatPercent(summary.bestScore);

    const list = $('#weak-topics-list');
    list.innerHTML = '';
    if (!summary.weakTopics || summary.weakTopics.length === 0) {
      list.innerHTML = '<li><span class="muted">No weak topics yet. Take a quiz to find out!</span></li>';
      return;
    }
    summary.weakTopics.forEach(function (item) {
      const li = document.createElement('li');
      li.innerHTML = '<span>' + escapeHtml(item.subject) + ' &rsaquo; ' + escapeHtml(item.topic) + '</span>' +
                     '<span class="badge badge-warning">' + escapeHtml(formatPercent(item.scorePercent)) + '</span>';
      list.appendChild(li);
    });
  }

  function renderHistory(attempts) {
    const body = $('#history-body');
    if (!attempts || attempts.length === 0) {
      body.innerHTML = '<tr><td colspan="5" class="empty-row">No quizzes yet. Start your first quiz above!</td></tr>';
      return;
    }
    // Newest first (the backend lists oldest first).
    body.innerHTML = attempts.slice().reverse().map(function (a) {
      return '<tr><td>' + escapeHtml(a.timestamp) + '</td><td>' + escapeHtml(a.subject) + '</td><td>' +
             escapeHtml(a.topic) + '</td><td>' + escapeHtml(a.correct) + '/' + escapeHtml(a.total) +
             ' (' + escapeHtml(formatPercent(a.scorePercent)) + ')</td><td>' + passBadge(a.passed) + '</td></tr>';
    }).join('');
  }

  async function loadDashboard() {
    setLoading($('#dashboard-loading'), true);
    hideBanner($('#dashboard-error'));
    try {
      const results = await Promise.all([api.summary(), api.subjects(), api.history()]);
      renderSummary(results[0]);
      subjects = results[1].subjects || [];
      fillSelect($('#quiz-subject'), subjects.map(function (s) { return { value: s.name, label: s.name }; }));
      fillTopics();
      renderHistory(results[2].attempts);
    } catch (error) {
      showBanner($('#dashboard-error'), error.message, 'error');
    } finally {
      setLoading($('#dashboard-loading'), false);
    }
  }

  $('#quiz-subject').addEventListener('change', fillTopics);

  // Remember the choice and open the quiz page, which asks the backend for the questions.
  $('#start-quiz-form').addEventListener('submit', function (event) {
    event.preventDefault();
    sessionStorage.setItem('studyquiz_quiz_config', JSON.stringify({
      subject: $('#quiz-subject').value,
      topic: $('#quiz-topic').value,
      count: Number($('#quiz-count').value)
    }));
    window.location.href = 'quiz.html';
  });

  $('#study-plan-button').addEventListener('click', async function () {
    const button = this;
    setBusy(button, true, 'Thinking...');
    try {
      showAiReply($('#study-plan-output'), await api.studyPlan());
    } catch (error) {
      showToast(error.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });

  $('#report-button').addEventListener('click', async function () {
    const button = this;
    setBusy(button, true, 'Generating...');
    try {
      const report = await api.studentReport();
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

  loadDashboard();
})();
