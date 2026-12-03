/* ==========================================================
   planner.js - Personalized AI Revision Planner (planner.html).
   All schedule weighting and persistence happen in Java
   (RevisionPlannerManager); this file only displays the plan
   and sends task toggles / exam updates.
   ========================================================== */

(async function () {
  await initSession();

  let state = { exams: [], tasks: [], unresolvedMistakes: 0 };
  let activeExamId = '';

  // Default exam date picker to 7 days from today
  const defaultDate = new Date();
  defaultDate.setDate(defaultDate.getDate() + 7);
  $('#exam-date').value = defaultDate.toISOString().slice(0, 10);
  $('#exam-date').min = new Date().toISOString().slice(0, 10);

  function priorityBadge(priority) {
    const p = String(priority || 'MEDIUM').toUpperCase();
    if (p === 'HIGH') { return '<span class="badge badge-danger">High priority</span>'; }
    if (p === 'LOW') { return '<span class="badge badge-success">Review</span>'; }
    return '<span class="badge badge-warning">Focus</span>';
  }

  function renderExams() {
    const list = $('#exams-list');
    if (!state.exams || state.exams.length === 0) {
      list.innerHTML = '<p class="empty-note">No exams scheduled yet. Add one above to generate today&rsquo;s plan.</p>';
      return;
    }
    list.innerHTML = state.exams.map(function (exam) {
      const selected = exam.examId === activeExamId;
      const daysText = exam.daysLeft === 0 ? 'Today' : (exam.daysLeft + ' day' + (exam.daysLeft === 1 ? '' : 's') + ' left');
      return '<div class="exam-item' + (selected ? ' active' : '') + '">' +
        '<button type="button" class="exam-select" data-exam-id="' + escapeHtml(exam.examId) + '">' +
          '<strong>' + escapeHtml(exam.subject) + '</strong>' +
          '<span class="exam-meta">' + escapeHtml(daysText) + ' &middot; ' + escapeHtml(exam.examDate) + ' &middot; ' + escapeHtml(exam.dailyMinutes) + ' min/day</span>' +
        '</button>' +
        '<button type="button" class="btn btn-ghost btn-sm exam-delete" data-delete-exam="' + escapeHtml(exam.examId) + '" aria-label="Delete ' + escapeHtml(exam.subject) + '">Remove</button>' +
      '</div>';
    }).join('');

    $all('.exam-select', list).forEach(function (btn) {
      btn.addEventListener('click', function () {
        activeExamId = btn.dataset.examId;
        hideBanner($('#advice-box'));
        renderExams();
        renderTasks();
      });
    });

    $all('.exam-delete', list).forEach(function (btn) {
      btn.addEventListener('click', async function () {
        const id = btn.dataset.deleteExam;
        try {
          await api.deleteExam(id);
          showToast('Exam removed.', 'success');
          await loadPlanner();
        } catch (error) {
          showBanner($('#planner-error'), error.message, 'error');
        }
      });
    });
  }

  function renderTasks() {
    const list = $('#tasks-list');
    const summary = $('#plan-summary');
    const exam = state.exams.filter(function (e) { return e.examId === activeExamId; })[0];

    if (!exam) {
      summary.classList.add('hidden');
      $('#today-plan-sub').textContent = 'Add an exam on the left to generate your weighted study blocks.';
      list.innerHTML = '<li class="empty-note">Your scheduled study blocks will appear here, prioritizing your weakest topics and unresolved mistakes.</li>';
      return;
    }

    const examTasks = state.tasks.filter(function (t) { return t.examId === exam.examId; });
    const daysText = exam.daysLeft === 0 ? 'Exam is today' : ('Exam in ' + exam.daysLeft + ' day' + (exam.daysLeft === 1 ? '' : 's'));
    $('#today-plan-sub').textContent = exam.subject + ' · ' + daysText + ' · ' + exam.dailyMinutes + ' min budget';

    let totalMin = 0;
    let doneMin = 0;
    examTasks.forEach(function (t) {
      totalMin += t.minutes;
      if (t.done) { doneMin += t.minutes; }
    });
    summary.classList.remove('hidden');
    $('#plan-progress-label').textContent = doneMin + ' / ' + totalMin + ' min completed';
    $('#plan-progress-bar').max = Math.max(1, totalMin);
    $('#plan-progress-bar').value = doneMin;

    if (examTasks.length === 0) {
      list.innerHTML = '<li class="empty-note">No blocks scheduled for today yet. Click "Rebalance plan" to generate today&rsquo;s blocks.</li>';
      return;
    }

    list.innerHTML = examTasks.map(function (t) {
      const isMistakeBlock = t.topic.toLowerCase().indexOf('mistake') !== -1;
      return '<li class="task-card' + (t.done ? ' is-done' : '') + '">' +
        '<label class="task-check">' +
          '<input type="checkbox" data-task-id="' + escapeHtml(t.taskId) + '"' + (t.done ? ' checked' : '') + '>' +
          '<span class="task-main">' +
            '<span class="task-top">' +
              '<strong>' + escapeHtml(t.topic) + '</strong>' +
              '<span class="task-mins mono">' + escapeHtml(t.minutes) + ' min</span>' +
            '</span>' +
            '<span class="task-reason">' + priorityBadge(t.priority) + ' <span>' + escapeHtml(t.reason) + '</span></span>' +
          '</span>' +
        '</label>' +
        '<div class="task-actions">' +
          (isMistakeBlock
            ? '<a class="btn btn-secondary btn-sm" href="progress.html#mistake-notebook">Open Notebook</a>'
            : '<button type="button" class="btn btn-secondary btn-sm task-quiz-btn" data-topic="' + escapeHtml(t.topic) + '">Practice quiz</button>' +
              '<a class="btn btn-ghost btn-sm" href="tutor.html?topic=' + encodeURIComponent(t.topic) + '">Ask Tutor</a>') +
        '</div>' +
      '</li>';
    }).join('');

    $all('input[data-task-id]', list).forEach(function (box) {
      box.addEventListener('change', async function () {
        const taskId = box.dataset.taskId;
        const done = box.checked;
        try {
          await api.setTaskDone(taskId, done);
          state.tasks.forEach(function (t) {
            if (t.taskId === taskId) { t.done = done; }
          });
          renderTasks();
        } catch (error) {
          box.checked = !done;
          showToast(error.message, 'error');
        }
      });
    });

    $all('.task-quiz-btn', list).forEach(function (btn) {
      btn.addEventListener('click', function () {
        launchQuiz({ source: 'AI', topic: btn.dataset.topic, difficulty: 'ANY', count: 5, timed: false });
      });
    });
  }

  async function loadPlanner() {
    hideBanner($('#planner-error'));
    setLoading($('#planner-loading'), true);
    try {
      state = await api.planner();
      const stillExists = state.exams.some(function (e) { return e.examId === activeExamId; });
      if (!stillExists) {
        activeExamId = state.exams.length > 0 ? state.exams[0].examId : '';
      }
      renderExams();
      renderTasks();
    } catch (error) {
      showBanner($('#planner-error'), error.message, 'error');
    } finally {
      setLoading($('#planner-loading'), false);
    }
  }

  $('#exam-form').addEventListener('submit', async function (event) {
    event.preventDefault();
    hideBanner($('#planner-error'));
    const btn = $('#exam-submit');
    setBusy(btn, true, 'Building plan...');
    try {
      const data = await api.createExam({
        subject: $('#exam-subject').value.trim(),
        examDate: $('#exam-date').value,
        dailyMinutes: Number($('#exam-minutes').value),
        topics: $('#exam-topics').value.trim()
      });
      activeExamId = data.exam.examId;
      $('#exam-subject').value = '';
      $('#exam-topics').value = '';
      showToast('Revision plan created for ' + data.exam.subject + '!', 'success');
      await loadPlanner();
    } catch (error) {
      showBanner($('#planner-error'), error.message, 'error');
    } finally {
      setBusy(btn, false);
    }
  });

  $('#rebalance-button').addEventListener('click', async function () {
    if (!activeExamId) { return; }
    const btn = this;
    setBusy(btn, true, 'Rebalancing...');
    try {
      await api.regeneratePlan(activeExamId);
      showToast('Today\'s study blocks updated from your latest mastery & mistakes.', 'success');
      await loadPlanner();
    } catch (error) {
      showBanner($('#planner-error'), error.message, 'error');
    } finally {
      setBusy(btn, false);
    }
  });

  $('#advice-button').addEventListener('click', async function () {
    if (!activeExamId) { return; }
    const btn = this;
    hideBanner($('#advice-box'));
    setBusy(btn, true, 'Thinking...');
    try {
      const data = await api.plannerAdvice(activeExamId);
      showBanner($('#advice-box'), 'AI Study Coach: ' + data.advice, 'info');
    } catch (error) {
      const msg = error.code === 'AI_UNAVAILABLE'
        ? 'AI study tip is unavailable right now. Your weighted revision schedule above still works offline!'
        : error.message;
      showBanner($('#advice-box'), msg, 'warning');
    } finally {
      setBusy(btn, false);
    }
  });

  loadPlanner();
})();
