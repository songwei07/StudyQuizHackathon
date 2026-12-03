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
  let knownTopics = [];

  // Default exam date picker to 7 days from today
  const defaultDate = new Date();
  defaultDate.setDate(defaultDate.getDate() + 7);
  $('#exam-date').value = defaultDate.toISOString().slice(0, 10);
  $('#exam-date').min = new Date().toISOString().slice(0, 10);

  /** Parse the comma-separated topics input into a clean list. */
  function selectedTopicsList() {
    return $('#exam-topics').value
      .split(',')
      .map(function (t) { return t.trim(); })
      .filter(Boolean);
  }

  /** Render clickable topic chips from the student's Knowledge Gap Tracker + presets. */
  function renderTopicPicker() {
    const picker = $('#planner-topic-picker');
    if (!picker) { return; }
    const selected = selectedTopicsList().map(function (t) { return t.toLowerCase(); });
    const subjectText = $('#exam-subject').value.trim().toLowerCase();

    // Subject-aware preset suggestions when typing common university courses
    const presets = [];
    if (subjectText.indexOf('math') !== -1 || subjectText.indexOf('calc') !== -1) {
      presets.push('Differentiation', 'Matrices', 'Integration', 'Vectors', 'Probability');
    } else if (subjectText.indexOf('java') !== -1 || subjectText.indexOf('fop') !== -1 || subjectText.indexOf('program') !== -1) {
      presets.push('Loops', 'Arrays', 'Methods', 'Classes & Objects', 'Inheritance');
    } else if (subjectText.indexOf('data') !== -1 || subjectText.indexOf('sql') !== -1 || subjectText.indexOf('db') !== -1) {
      presets.push('ER Modeling', 'Normalization', 'SQL Joins', 'Transactions');
    }

    const items = [];
    presets.forEach(function (name) {
      items.push({ topic: name, label: name });
    });
    knownTopics.forEach(function (row) {
      const exists = items.some(function (it) { return it.topic.toLowerCase() === row.topic.toLowerCase(); });
      if (!exists) {
        items.push({ topic: row.topic, label: row.topic + ' (' + Math.round(row.accuracy) + '%)' });
      }
    });

    if (items.length === 0) {
      picker.innerHTML = '';
      return;
    }

    picker.innerHTML = items.slice(0, 8).map(function (it) {
      const isSelected = selected.indexOf(it.topic.toLowerCase()) !== -1;
      return '<button type="button" class="chip' + (isSelected ? ' selected' : '') +
        '" aria-pressed="' + (isSelected ? 'true' : 'false') +
        '" data-pick-topic="' + escapeHtml(it.topic) + '">' + escapeHtml(it.label) + '</button>';
    }).join('');

    $all('.chip[data-pick-topic]', picker).forEach(function (chip) {
      chip.addEventListener('click', function () {
        const topic = chip.dataset.pickTopic;
        let current = selectedTopicsList();
        const idx = current.findIndex(function (t) { return t.toLowerCase() === topic.toLowerCase(); });
        if (idx >= 0) {
          current.splice(idx, 1);
        } else {
          current.push(topic);
        }
        $('#exam-topics').value = current.join(', ');
        renderTopicPicker();
      });
    });
  }

  $('#exam-subject').addEventListener('input', renderTopicPicker);
  $('#exam-topics').addEventListener('input', renderTopicPicker);

  async function loadKnownTopics() {
    try {
      const data = await api.progress();
      knownTopics = data.topicMastery || [];
    } catch (error) {
      knownTopics = [];
    }
    renderTopicPicker();
  }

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
    $('#plan-progress-label').textContent = doneMin + ' of ' + totalMin + ' min done today (tick blocks as you finish)';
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
      // Immediately show the newly created exam & blocks so the UI never waits or looks blank
      if (data && data.exam) {
        state.exams = [data.exam].concat((state.exams || []).filter(function (e) {
          return e.examId !== data.exam.examId;
        }));
        const createdTasks = Array.isArray(data.tasks) ? data.tasks : [];
        state.tasks = createdTasks.concat((state.tasks || []).filter(function (t) {
          return t.examId !== data.exam.examId;
        }));
        activeExamId = data.exam.examId;
        hideBanner($('#advice-box'));
        renderExams();
        renderTasks();
      }
      $('#exam-subject').value = '';
      $('#exam-topics').value = '';
      renderTopicPicker();
      showToast('Revision plan created for ' + data.exam.subject + '!', 'success');
      // Sync with server in the background without wiping freshly created data if empty
      try {
        const fresh = await api.planner();
        if (fresh && Array.isArray(fresh.exams) && fresh.exams.length > 0) {
          state = fresh;
          if (!state.exams.some(function (e) { return e.examId === activeExamId; })) {
            activeExamId = state.exams[0].examId;
          }
          renderExams();
          renderTasks();
        }
      } catch (syncError) {
        // Keep the already-rendered plan visible
      }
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

  loadKnownTopics();
  loadPlanner();
})();
