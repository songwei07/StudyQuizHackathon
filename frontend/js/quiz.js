/* ==========================================================
   quiz.js - the quiz player (quiz.html).

   Flow: ask the backend for questions (without answers) ->
   student answers one question -> "Check answer" sends it to the
   backend -> backend replies correct/incorrect + explanation ->
   next question -> "Finish" asks the backend for the summary.

   The browser never knows a correct answer before it is checked.
   The countdown is only DISPLAYED here; Java measures real time.
   ========================================================== */

(async function () {
  await initSession();

  const config = JSON.parse(sessionStorage.getItem('studyquiz_quiz_config') || 'null');
  if (!config) {
    window.location.href = 'study-quiz.html';
    return;
  }

  const TYPE_LABELS = { MCQ: 'Multiple choice', FIB: 'Fill in the blank', ORDER: 'Ordering' };
  const DEFAULT_INSTRUCTIONS = {
    MCQ: 'Choose the one correct answer.',
    FIB: 'Type the missing word, phrase or value.',
    ORDER: 'Drag the items (or use the arrow buttons) into the correct order.'
  };

  let session = null;      // reply of /api/quiz/start
  let current = 0;         // index of the question on screen
  let correctCount = 0;    // for the small score label only; the backend keeps the real score
  let checked = false;     // has the current question been checked?
  let busy = false;        // a request is running
  let finished = false;    // the quiz is being closed
  let timerId = null;
  let remaining = 0;
  const answerHistory = {}; // index -> { given, result } so students can review previous questions
  const flaggedMap = {};    // index -> true when flagged during this session

  /* ---------- building the answer controls ---------- */

  function buildMultipleChoice(question) {
    const list = document.createElement('div');
    list.className = 'options-list';
    list.setAttribute('role', 'radiogroup');
    list.setAttribute('aria-labelledby', 'question-text');
    question.options.forEach(function (option) {
      const wrapper = document.createElement('div');
      wrapper.className = 'option-item';
      wrapper.dataset.optionId = option.id;
      wrapper.innerHTML =
        '<input type="radio" name="answer" id="option-' + escapeHtml(option.id) + '" value="' + escapeHtml(option.id) + '">' +
        '<label for="option-' + escapeHtml(option.id) + '"><span class="option-letter">' + escapeHtml(option.id) + '</span>' +
        '<span class="option-body">' + formatInlineMathAndCode(option.text) + '</span></label>';
      list.appendChild(wrapper);
    });
    return list;
  }

  function buildFillInBlank() {
    const input = document.createElement('input');
    input.type = 'text';
    input.id = 'fib-input';
    input.className = 'fib-input';
    input.placeholder = 'Type your answer';
    input.autocomplete = 'off';
    input.setAttribute('aria-label', 'Your answer');
    return input;
  }

  /** Renumber the items after they move. */
  function updateOrderPositions() {
    $all('#order-list .order-item').forEach(function (item, index) {
      $('.order-position', item).textContent = index + 1;
    });
  }

  /** Find the item the dragged one should be placed before (null = at the end). */
  function itemAfter(list, y) {
    let result = null;
    let closest = Number.NEGATIVE_INFINITY;
    $all('.order-item:not(.dragging)', list).forEach(function (item) {
      const box = item.getBoundingClientRect();
      const offset = y - box.top - box.height / 2;
      if (offset < 0 && offset > closest) { closest = offset; result = item; }
    });
    return result;
  }

  function buildOrdering(question) {
    const list = document.createElement('ul');
    list.id = 'order-list';
    list.className = 'order-list';
    list.setAttribute('aria-label', 'Items to arrange');

    question.options.forEach(function (option, index) {
      const item = document.createElement('li');
      item.className = 'order-item';
      item.draggable = true;
      item.dataset.id = option.id;
      item.innerHTML =
        '<span class="order-position">' + (index + 1) + '</span>' +
        '<span class="order-grip" aria-hidden="true">&#8942;&#8942;</span>' +
        '<span class="order-text">' + formatInlineMathAndCode(option.text) + '</span>' +
        '<span class="order-buttons">' +
          '<button type="button" class="btn btn-secondary btn-sm" data-move="up" aria-label="Move up">&uarr;</button>' +
          '<button type="button" class="btn btn-secondary btn-sm" data-move="down" aria-label="Move down">&darr;</button>' +
        '</span>';
      list.appendChild(item);
    });

    // Drag and drop (mouse). The arrow buttons below work for keyboard and touch.
    let dragged = null;
    list.addEventListener('dragstart', function (event) {
      const item = event.target.closest('.order-item');
      if (!item || checked) { event.preventDefault(); return; }
      dragged = item;
      item.classList.add('dragging');
      event.dataTransfer.effectAllowed = 'move';
      event.dataTransfer.setData('text/plain', item.dataset.id);
    });
    list.addEventListener('dragover', function (event) {
      if (!dragged) { return; }
      event.preventDefault();
      const after = itemAfter(list, event.clientY);
      if (after === null) { list.appendChild(dragged); } else { list.insertBefore(dragged, after); }
    });
    list.addEventListener('dragend', function () {
      if (dragged) { dragged.classList.remove('dragging'); dragged = null; updateOrderPositions(); }
    });

    list.addEventListener('click', function (event) {
      const button = event.target.closest('button[data-move]');
      if (!button || checked) { return; }
      const item = button.closest('.order-item');
      if (button.dataset.move === 'up' && item.previousElementSibling) {
        list.insertBefore(item, item.previousElementSibling);
      } else if (button.dataset.move === 'down' && item.nextElementSibling) {
        list.insertBefore(item.nextElementSibling, item);
      }
      updateOrderPositions();
      button.focus();
    });
    return list;
  }

  /* ---------- showing a question ---------- */

  function pad2(number) { return number < 10 ? '0' + number : String(number); }

  function answeredCount() {
    return Object.keys(answerHistory).length;
  }

  function unansweredIndices() {
    const missing = [];
    for (let i = 0; i < session.questions.length; i++) {
      if (!answerHistory[i]) { missing.push(i); }
    }
    return missing;
  }

  function updateProgress() {
    const total = session.questions.length;
    const done = answeredCount();
    $('#quiz-progress-text').textContent = 'QUESTION ' + pad2(current + 1) + ' / ' + pad2(total);
    $('#quiz-score-text').textContent = correctCount + ' correct';
    const bar = $('#quiz-progress-bar');
    bar.max = total;
    bar.value = done;
    const navCount = $('#quiz-nav-count');
    if (navCount) { navCount.textContent = done + ' / ' + total; }
    const finishSideBtn = $('#finish-early-button');
    if (finishSideBtn) {
      finishSideBtn.textContent = done >= total ? 'Finish quiz' : ('Finish quiz (' + done + '/' + total + ')');
      finishSideBtn.classList.toggle('btn-primary', done >= total);
      finishSideBtn.classList.toggle('btn-secondary', done < total);
    }
    renderNavigator();
  }

  /** Render the right-hand Question Navigator grid so students can jump to & review any question. */
  function renderNavigator() {
    const grid = $('#quiz-nav-grid');
    if (!grid || !session) { return; }
    grid.innerHTML = session.questions.map(function (q, idx) {
      const saved = answerHistory[idx];
      const classes = ['q-tile'];
      if (idx === current) { classes.push('is-current'); }
      if (saved) { classes.push(saved.result.correct ? 'is-correct' : 'is-wrong'); }
      if (flaggedMap[idx]) { classes.push('is-flagged'); }
      const statusText = saved
        ? (saved.result.correct ? 'correct' : 'incorrect')
        : 'unanswered';
      return '<button type="button" class="' + classes.join(' ') + '" data-q-index="' + idx + '"' +
        (idx === current ? ' aria-current="step"' : '') +
        ' aria-label="Question ' + (idx + 1) + ', ' + statusText + (flaggedMap[idx] ? ', flagged' : '') + '">' +
        (idx + 1) + '</button>';
    }).join('');

    $all('.q-tile', grid).forEach(function (tile) {
      tile.addEventListener('click', function () {
        if (busy || finished) { return; }
        const targetIndex = Number(tile.dataset.qIndex);
        if (targetIndex !== current) {
          current = targetIndex;
          renderQuestion();
        }
      });
    });
  }

  /** Re-apply a previously submitted answer into the rendered inputs when reviewing a past question. */
  function restoreGivenAnswer(question, given) {
    if (question.type === 'MCQ') {
      const radio = $('input[name="answer"][value="' + CSS.escape(given) + '"]');
      if (radio) { radio.checked = true; }
    } else if (question.type === 'FIB') {
      const input = $('#fib-input');
      if (input) { input.value = given; }
    } else {
      const list = $('#order-list');
      if (list && given) {
        given.split(',').forEach(function (id) {
          const item = $('.order-item[data-id="' + CSS.escape(id.trim()) + '"]', list);
          if (item) { list.appendChild(item); }
        });
        updateOrderPositions();
      }
    }
  }

  function syncNavButtons() {
    const total = session.questions.length;
    const allDone = answeredCount() >= total;
    const prevBtn = $('#prev-button');
    const nextBtn = $('#next-button');
    const checkBtn = $('#check-button');
    const finishBtn = $('#finish-button');

    if (prevBtn) { prevBtn.disabled = current === 0; }
    if (nextBtn) { nextBtn.disabled = current >= total - 1; }
    if (checkBtn) { checkBtn.classList.toggle('hidden', checked); }
    if (finishBtn) {
      // Show prominent Finish quiz button on the last question OR whenever every question is done
      finishBtn.classList.toggle('hidden', !(allDone || (checked && current === total - 1)));
    }
  }

  function renderQuestion() {
    const question = session.questions[current];
    const saved = answerHistory[current];
    checked = !!saved;
    $('#flag-button').disabled = !!flaggedMap[current];

    $('#question-badges').innerHTML =
      '<span class="badge badge-info">' + escapeHtml(TYPE_LABELS[question.type] || question.type) + '</span>' +
      difficultyBadge(question.difficulty);
    $('#question-text').innerHTML = formatRichText(question.text);
    $('#question-instructions').textContent = question.instructions || DEFAULT_INSTRUCTIONS[question.type] || '';

    const area = $('#answer-area');
    area.innerHTML = '';
    if (question.type === 'MCQ') { area.appendChild(buildMultipleChoice(question)); }
    else if (question.type === 'FIB') { area.appendChild(buildFillInBlank()); }
    else { area.appendChild(buildOrdering(question)); }

    if (saved) {
      restoreGivenAnswer(question, saved.given);
      showFeedback(question, saved.result, saved.given, true);
    } else {
      hideBanner($('#feedback-panel'));
      $('#feedback-panel').classList.add('hidden');
      syncNavButtons();
      updateProgress();
      const firstInput = $('#fib-input');
      if (firstInput) { firstInput.focus(); }
    }
  }

  /** Read the student's current answer in the format the backend expects. */
  function readAnswer(question) {
    if (question.type === 'MCQ') {
      const chosen = $('input[name="answer"]:checked');
      return chosen ? chosen.value : '';
    }
    if (question.type === 'FIB') { return $('#fib-input').value.trim(); }
    return $all('#order-list .order-item').map(function (item) { return item.dataset.id; }).join(',');
  }

  
/** Render leftover markdown emphasis as real bold/italic (escaped input). */
function formatAiText(escaped) {
  return escaped
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/\*([^*]+)\*/g, '<em>$1</em>');
}

/* ---------- checking an answer ---------- */

  function lockAnswerArea(question, result, given) {
    if (question.type === 'MCQ') {
      $all('.option-item').forEach(function (item) {
        item.classList.add('locked');
        $('input', item).disabled = true;
        if (item.dataset.optionId === result.correctOptionId) { item.classList.add('correct-answer'); }
        else if (item.dataset.optionId === given && !result.correct) { item.classList.add('wrong-answer'); }
      });
    } else if (question.type === 'FIB') {
      const input = $('#fib-input');
      input.disabled = true;
      input.classList.add(result.correct ? 'correct' : 'incorrect');
    } else {
      const list = $('#order-list');
      list.classList.add('locked');
      $all('.order-item', list).forEach(function (item) { item.draggable = false; });
    }
  }

  function showFeedback(question, result, given, isReplay) {
    checked = true;
    if (!isReplay) {
      answerHistory[current] = { given: given, result: result };
      if (result.correct) { correctCount++; }
    }
    lockAnswerArea(question, result, given);

    const panel = $('#feedback-panel');
    panel.className = 'feedback-panel ' + (result.correct ? 'correct' : 'incorrect');
    panel.innerHTML =
      '<p>Correct answer: <strong>' + formatInlineMathAndCode(result.correctAnswer) + '</strong></p>' +
      '<div class="feedback-rich">' + formatRichText(result.explanation) + '</div>' +
      (result.pointsEarned > 0 ? '<p class="hint">+' + escapeHtml(result.pointsEarned) + ' points</p>' : '');
    panel.classList.remove('hidden');

    syncNavButtons();
    updateProgress();
    if (!isReplay) {
      const nextFocus = !$('#finish-button').classList.contains('hidden')
        ? $('#finish-button')
        : $('#next-button');
      if (nextFocus && !nextFocus.disabled) { nextFocus.focus(); }
    }
  }

  $('#question-form').addEventListener('submit', async function (event) {
    event.preventDefault();
    if (busy || finished) { return; }
    if (checked) { goNext(); return; } // pressing Enter after checking moves on

    const question = session.questions[current];
    const given = readAnswer(question);
    if (!given) {
      showToast('Choose or type an answer first.', 'error');
      return;
    }
    busy = true;
    const button = $('#check-button');
    setBusy(button, true, 'Checking...');
    try {
      const result = await api.answer(session.sessionId, question.id, given);
      showFeedback(question, result, given);
    } catch (error) {
      showToast(error.message, 'error');
    } finally {
      busy = false;
      setBusy(button, false);
    }
  });

  /** Pure Next navigation: always advances by 1 question (never loops Finish). */
  function goNext() {
    if (busy || finished) { return; }
    if (current < session.questions.length - 1) {
      current++;
      renderQuestion();
    } else {
      requestFinish();
    }
  }

  /**
   * Dedicated Finish action:
   * - If all questions are answered -> finishes immediately in 1 click (from ANY question).
   * - If any questions were skipped -> shows a clear warning modal with Jump to Q# or Finish anyway.
   */
  let firstSkippedIndex = 0;
  function requestFinish() {
    if (busy || finished) { return; }
    const missing = unansweredIndices();
    if (missing.length === 0) {
      finishQuiz(false);
      return;
    }
    firstSkippedIndex = missing[0];
    const labels = missing.map(function (idx) { return 'Q' + (idx + 1); }).join(', ');
    const dialog = $('#finish-confirm-dialog');
    if (dialog && typeof dialog.showModal === 'function') {
      $('#finish-dialog-text').textContent =
        'You still have ' + missing.length + ' unanswered question' + (missing.length === 1 ? '' : 's')
        + ' (' + labels + '). Unanswered questions will be marked incorrect.';
      $('#finish-jump-button').textContent = 'Go to Q' + (firstSkippedIndex + 1);
      dialog.showModal();
    } else {
      finishQuiz(false);
    }
  }

  $('#next-button').addEventListener('click', goNext);

  if ($('#prev-button')) {
    $('#prev-button').addEventListener('click', function () {
      if (busy || finished || current <= 0) { return; }
      current--;
      renderQuestion();
    });
  }
  if ($('#finish-button')) {
    $('#finish-button').addEventListener('click', requestFinish);
  }
  if ($('#finish-early-button')) {
    $('#finish-early-button').addEventListener('click', requestFinish);
  }
  if ($('#finish-dialog-close')) {
    $('#finish-dialog-close').addEventListener('click', function () { $('#finish-confirm-dialog').close(); });
  }
  if ($('#finish-jump-button')) {
    $('#finish-jump-button').addEventListener('click', function () {
      $('#finish-confirm-dialog').close();
      current = firstSkippedIndex;
      renderQuestion();
    });
  }
  if ($('#finish-confirm-button')) {
    $('#finish-confirm-button').addEventListener('click', function () {
      $('#finish-confirm-dialog').close();
      finishQuiz(false);
    });
  }

  /* ---------- finishing ---------- */

  async function finishQuiz(timedOut) {
    if (finished) { return; }
    finished = true;
    clearInterval(timerId);
    const button = $('#finish-button') || $('#finish-early-button');
    setBusy(button, true, 'Finishing...');
    try {
      const result = await api.finishQuiz(session.sessionId);
      result.timedOut = !!timedOut;
      sessionStorage.setItem('studyquiz_last_result', JSON.stringify(result));
      sessionStorage.removeItem('studyquiz_quiz_config');
      window.location.href = 'results.html';
    } catch (error) {
      finished = false;
      showToast(error.message, 'error');
      setBusy(button, false);
    }
  }

  /* ---------- countdown (display only) ---------- */

  function startTimer() {
    const chip = $('#timer-chip');
    chip.classList.remove('hidden');

    // Untimed quiz: just show how long the student has been studying (display only).
    if (!session.timed || !(session.timeLimitSeconds > 0)) {
      let elapsed = 0;
      $('#timer-label').textContent = '';
      $('#timer-display').textContent = formatClock(0);
      timerId = setInterval(function () {
        elapsed++;
        $('#timer-display').textContent = formatClock(elapsed);
      }, 1000);
      return;
    }

    remaining = session.timeLimitSeconds;
    $('#timer-label').textContent = 'left';
    $('#timer-display').textContent = formatClock(remaining);
    timerId = setInterval(function () {
      remaining--;
      $('#timer-display').textContent = formatClock(remaining);
      chip.classList.toggle('timer-low', remaining <= 30);
      if (remaining <= 0) {
        clearInterval(timerId);
        showToast("Time's up! Finishing your quiz...", 'error');
        finishQuiz(true);
      }
    }, 1000);
  }

  /* ---------- start ---------- */

  async function start() {
    try {
      session = await api.startQuiz(config);
      if (!session.questions || session.questions.length === 0) {
        throw new Error('The backend returned no questions for that choice.');
      }
      $('#quiz-title').textContent = session.topic;
      $('#quiz-meta').innerHTML =
        '<span class="badge badge-muted">' + session.questions.length + ' questions</span>' +
        (session.timed ? '<span class="badge badge-warning">Timed</span>' : '<span class="badge badge-muted">Untimed</span>') +
        '<span class="badge">' + (config.source === 'BANK' ? 'Saved questions' : 'AI generated') + '</span>';
      document.title = 'StudyMate — ' + session.topic;
      setLoading($('#quiz-loading'), false);
      $('#quiz-layout').classList.remove('hidden');
      renderQuestion();
      startTimer();
      // Bonus section under the quiz card: YouTube search links for this topic.
      loadTopicVideos('topic-videos', session.topic);
    } catch (error) {
      setLoading($('#quiz-loading'), false);
      if (error.code === 'AI_UNAVAILABLE') {
        $('#fallback-message').textContent = error.message;
        $('#ai-fallback').classList.remove('hidden');
      } else {
        showBanner($('#quiz-error'), error.message + ' Go back and try a different choice.', 'error');
      }
    }
  }

  // Fallback button: retry the same topic with saved questions instead of AI.
  $('#fallback-bank-button').addEventListener('click', function () {
    config.source = 'BANK';
    sessionStorage.setItem('studyquiz_quiz_config', JSON.stringify(config));
    window.location.reload();
  });

  // "Flag for review": remember this question so the student can review it later.
  $('#flag-button').addEventListener('click', async function () {
    const button = $('#flag-button');
    if (!session || !session.questions || current >= session.questions.length) { return; }
    const questionId = session.questions[current].id;
    setBusy(button, true, 'Flagging...');
    try {
      const reply = await api.flagQuestion(session.sessionId, questionId);
      flaggedMap[current] = true;
      renderNavigator();
      showToast(reply.message || 'Question flagged.', 'success');
      button.disabled = true; // one flag per question
    } catch (error) {
      if (error.code === 'ALREADY_FLAGGED') {
        flaggedMap[current] = true;
        renderNavigator();
        showToast('You already flagged this question.', 'info');
        button.disabled = true;
      } else {
        showToast(error.message, 'error');
      }
    } finally {
      setBusy(button, false);
    }
  });

  start();
})();
