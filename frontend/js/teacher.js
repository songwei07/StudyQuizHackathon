/* ==========================================================
   teacher.js - teacher dashboard (teacher.html).
   Shows class data calculated by the Java backend.
   ========================================================== */

(function () {
  const user = requireLogin('TEACHER');
  if (!user) { return; }
  initNavbar(user);

  let allAttempts = []; // everything the backend sent; the search box only filters what is shown

  function renderSummary(summary) {
    $('#stat-students').textContent = summary.totalStudents;
    $('#stat-attempts').textContent = summary.totalAttempts;
    $('#stat-class-average').textContent = formatPercent(summary.classAverage);

    const list = $('#class-weak-topics');
    list.innerHTML = '';
    if (!summary.weakTopics || summary.weakTopics.length === 0) {
      list.innerHTML = '<li><span class="muted">No weak topics yet.</span></li>';
      return;
    }
    summary.weakTopics.forEach(function (item) {
      const li = document.createElement('li');
      li.innerHTML = '<span>' + escapeHtml(item.subject) + ' &rsaquo; ' + escapeHtml(item.topic) + '</span>' +
                     '<span class="badge badge-warning">' + escapeHtml(formatPercent(item.scorePercent)) + '</span>';
      list.appendChild(li);
    });
  }

  function renderAttempts() {
    const term = $('#attempt-search').value.trim().toLowerCase();
    const shown = allAttempts.filter(function (a) {
      return (a.studentName + ' ' + a.subject + ' ' + a.topic).toLowerCase().indexOf(term) !== -1;
    });
    const body = $('#attempts-body');
    if (shown.length === 0) {
      body.innerHTML = '<tr><td colspan="6" class="empty-row">No attempts to show.</td></tr>';
      return;
    }
    body.innerHTML = shown.slice().reverse().map(function (a) {
      return '<tr><td>' + escapeHtml(a.timestamp) + '</td><td>' + escapeHtml(a.studentName) + '</td><td>' +
             escapeHtml(a.subject) + '</td><td>' + escapeHtml(a.topic) + '</td><td>' + escapeHtml(a.correct) + '/' +
             escapeHtml(a.total) + ' (' + escapeHtml(formatPercent(a.scorePercent)) + ')</td><td>' +
             passBadge(a.passed) + '</td></tr>';
    }).join('');
  }

  async function loadDashboard() {
    setLoading($('#dashboard-loading'), true);
    hideBanner($('#dashboard-error'));
    try {
      const results = await Promise.all([api.summary(), api.history()]);
      renderSummary(results[0]);
      allAttempts = results[1].attempts || [];
      renderAttempts();
    } catch (error) {
      showBanner($('#dashboard-error'), error.message, 'error');
    } finally {
      setLoading($('#dashboard-loading'), false);
    }
  }

  $('#attempt-search').addEventListener('input', renderAttempts);

  $('#class-report-button').addEventListener('click', async function () {
    const button = this;
    setBusy(button, true, 'Generating...');
    try {
      const report = await api.classReport();
      const output = $('#class-report-output');
      output.textContent = report.content;
      output.classList.remove('hidden');
      offerDownload($('#class-report-download'), report.fileName, report.content);
      showToast('Class report generated.', 'success');
    } catch (error) {
      showToast(error.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });

  loadDashboard();
})();
