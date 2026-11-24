/* ==========================================================
   quiz.js - quiz-taking page (quiz.html).
   Asks the backend for questions (without answers), lets the
   student choose answers, then sends them back for scoring.
   The browser never knows the correct answers.
   ========================================================== */

(function () {
  const user = requireLogin('STUDENT');
  if (!user) { return; }
  initNavbar(user);

  const config = JSON.parse(sessionStorage.getItem('studyquiz_quiz_config') || 'null');
  if (!config) {
    window.location.href = 'student.html';
    return;
  }

  let questions = [];   // questions from the backend
  let current = 0;      // index of the question on screen
  const answers = {};   // questionId -> chosen answer ("A".."D" or "TRUE"/"FALSE")

  const letters = ['A', 'B', 'C', 'D'];

  /** Build the radio buttons for the current question. */
  function renderQuestion() {
    const q = questions[current];
    $('#question-text').textContent = q.text;

    const choices = q.type === 'TF'
      ? [{ value: 'TRUE', label: 'True', letter: 'T' }, { value: 'FALSE', label: 'False', letter: 'F' }]
      : q.options.map(function (text, i) { return { value: letters[i], label: text, letter: letters[i] }; });

    const list = $('#options-list');
    list.innerHTML = '';
    choices.forEach(function (choice, i) {
      const id = 'option-' + i;
      const wrapper = document.createElement('div');
      wrapper.className = 'option-item';

      const input = document.createElement('input');
      input.type = 'radio';
      input.name = 'answer';
      input.id = id;
      input.value = choice.value;
      input.checked = answers[q.id] === choice.value;
      input.addEventListener('change', function () {
        answers[q.id] = choice.value;
        updateProgress();
      });

      const label = document.createElement('label');
      label.setAttribute('for', id);
      label.innerHTML = '<span class="option-letter">' + escapeHtml(choice.letter) + '</span><span>' + escapeHtml(choice.label) + '</span>';

      wrapper.appendChild(input);
      wrapper.appendChild(label);
      list.appendChild(wrapper);
    });

    const isLast = current === questions.length - 1;
    $('#prev-button').disabled = current === 0;
    $('#next-button').classList.toggle('hidden', isLast);
    $('#submit-button').classList.toggle('hidden', !isLast);
    updateProgress();
  }

  function answeredCount() {
    return questions.filter(function (q) { return answers[q.id]; }).length;
  }

  function updateProgress() {
    $('#quiz-progress-text').textContent = 'Question ' + (current + 1) + ' of ' + questions.length;
    $('#quiz-answered-text').textContent = answeredCount() + ' answered';
    const bar = $('#quiz-progress-bar');
    bar.max = questions.length;
    bar.value = current + 1;
  }

  async function startQuiz() {
    try {
      const data = await api.startQuiz(config.subject, config.topic, config.count);
      questions = data.questions || [];
      if (questions.length === 0) { throw new Error('The backend returned no questions.'); }

      $('#quiz-title').textContent = config.subject + (config.topic ? ' - ' + config.topic : ' - Mixed topics');
      $('#quiz-meta').innerHTML = '<span class="badge badge-info">' + escapeHtml(config.subject) + '</span>' +
        '<span class="badge">' + escapeHtml(config.topic || 'All topics') + '</span>' +
        '<span class="badge badge-muted">' + questions.length + ' questions</span>';

      setLoading($('#quiz-loading'), false);
      $('#quiz-card').classList.remove('hidden');
      renderQuestion();
    } catch (error) {
      setLoading($('#quiz-loading'), false);
      showBanner($('#quiz-error'), error.message + ' Go back to the dashboard and try a different choice.', 'error');
    }
  }

  $('#prev-button').addEventListener('click', function () {
    if (current > 0) { current--; renderQuestion(); }
  });
  $('#next-button').addEventListener('click', function () {
    if (current < questions.length - 1) { current++; renderQuestion(); }
  });

  $('#question-form').addEventListener('submit', async function (event) {
    event.preventDefault();
    const unanswered = questions.length - answeredCount();
    if (unanswered > 0 && !window.confirm('You left ' + unanswered + ' question(s) unanswered. Submit anyway?')) {
      return;
    }
    const button = $('#submit-button');
    setBusy(button, true, 'Submitting...');
    try {
      const payload = questions.map(function (q) {
        return { questionId: q.id, answer: answers[q.id] || '' };
      });
      const result = await api.submitQuiz(config.subject, config.topic, payload);
      sessionStorage.setItem('studyquiz_last_result', JSON.stringify(result));
      sessionStorage.removeItem('studyquiz_quiz_config');
      window.location.href = 'result.html';
    } catch (error) {
      showToast(error.message, 'error');
      setBusy(button, false);
    }
  });

  startQuiz();
})();
