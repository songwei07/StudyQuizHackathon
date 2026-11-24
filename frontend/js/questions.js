/* ==========================================================
   questions.js - teacher question bank (questions.html).
   Lists, adds, edits and deletes questions through the backend.
   The Java backend validates every field; this page only shows
   the error message it sends back.
   ========================================================== */

(function () {
  const user = requireLogin('TEACHER');
  if (!user) { return; }
  initNavbar(user);

  let questions = []; // last list received from the backend
  const dialog = $('#question-dialog');

  /** Show/hide the option boxes and fill the "correct answer" choices to match the question type. */
  function applyTypeLayout(selectedAnswer) {
    const isMcq = $('#question-type').value === 'MCQ';
    $('#mcq-options').classList.toggle('hidden', !isMcq);
    const choices = isMcq
      ? [{ value: 'A', label: 'A' }, { value: 'B', label: 'B' }, { value: 'C', label: 'C' }, { value: 'D', label: 'D' }]
      : [{ value: 'TRUE', label: 'True' }, { value: 'FALSE', label: 'False' }];
    fillSelect($('#correct-answer'), choices);
    if (selectedAnswer) { $('#correct-answer').value = selectedAnswer; }
  }

  function renderQuestions() {
    const body = $('#questions-body');
    if (questions.length === 0) {
      body.innerHTML = '<tr><td colspan="8" class="empty-row">No questions found. Click "Add question" to create one.</td></tr>';
      return;
    }
    body.innerHTML = questions.map(function (q) {
      const difficultyClass = q.difficulty === 'HARD' ? 'badge-danger' : (q.difficulty === 'MEDIUM' ? 'badge-warning' : 'badge-success');
      return '<tr>' +
        '<td>' + escapeHtml(q.id) + '</td>' +
        '<td><span class="badge badge-info">' + escapeHtml(q.type) + '</span></td>' +
        '<td>' + escapeHtml(q.subject) + '</td>' +
        '<td>' + escapeHtml(q.topic) + '</td>' +
        '<td><span class="badge ' + difficultyClass + '">' + escapeHtml(q.difficulty) + '</span></td>' +
        '<td style="min-width:240px">' + escapeHtml(q.text) + '</td>' +
        '<td>' + escapeHtml(q.correctAnswer) + '</td>' +
        '<td><div class="cell-actions">' +
          '<button type="button" class="btn btn-secondary btn-sm" data-action="edit" data-id="' + escapeHtml(q.id) + '">Edit</button>' +
          '<button type="button" class="btn btn-danger btn-sm" data-action="delete" data-id="' + escapeHtml(q.id) + '">Delete</button>' +
        '</div></td></tr>';
    }).join('');
  }

  async function loadQuestions() {
    setLoading($('#questions-loading'), true);
    hideBanner($('#questions-error'));
    try {
      const data = await api.listQuestions($('#filter-subject').value.trim(), $('#filter-topic').value.trim());
      questions = data.questions || [];
      renderQuestions();
    } catch (error) {
      showBanner($('#questions-error'), error.message, 'error');
    } finally {
      setLoading($('#questions-loading'), false);
    }
  }

  /** Open the dialog empty (add) or filled with an existing question (edit). */
  function openDialog(question) {
    hideBanner($('#form-error'));
    $('#question-form').reset();
    $('#dialog-title').textContent = question ? 'Edit question' : 'Add question';
    $('#question-id').value = question ? question.id : '';

    if (question) {
      $('#question-type').value = question.type;
      $('#question-difficulty').value = question.difficulty;
      $('#question-subject').value = question.subject;
      $('#question-topic').value = question.topic;
      $('#question-text').value = question.text;
      const options = question.options || [];
      ['a', 'b', 'c', 'd'].forEach(function (letter, i) {
        $('#option-' + letter).value = options[i] || '';
      });
    }
    applyTypeLayout(question ? question.correctAnswer : null);
    dialog.showModal();
  }

  $('#add-question-button').addEventListener('click', function () { openDialog(null); });
  $('#cancel-question-button').addEventListener('click', function () { dialog.close(); });
  $('#question-type').addEventListener('change', function () { applyTypeLayout(null); });

  $('#question-form').addEventListener('submit', async function (event) {
    event.preventDefault();
    hideBanner($('#form-error'));
    const isMcq = $('#question-type').value === 'MCQ';
    const body = {
      type: $('#question-type').value,
      subject: $('#question-subject').value.trim(),
      topic: $('#question-topic').value.trim(),
      difficulty: $('#question-difficulty').value,
      text: $('#question-text').value.trim(),
      options: isMcq
        ? ['a', 'b', 'c', 'd'].map(function (letter) { return $('#option-' + letter).value.trim(); })
        : [],
      correctAnswer: $('#correct-answer').value
    };

    const id = $('#question-id').value;
    const button = $('#save-question-button');
    setBusy(button, true, 'Saving...');
    try {
      if (id) { await api.updateQuestion(id, body); } else { await api.addQuestion(body); }
      dialog.close();
      showToast(id ? 'Question updated.' : 'Question added.', 'success');
      loadQuestions();
    } catch (error) {
      showBanner($('#form-error'), error.message, 'error'); // e.g. "Question text cannot be empty."
    } finally {
      setBusy(button, false);
    }
  });

  // Edit / Delete buttons inside the table (one listener for all rows).
  $('#questions-body').addEventListener('click', async function (event) {
    const button = event.target.closest('button[data-action]');
    if (!button) { return; }
    const id = button.dataset.id;

    if (button.dataset.action === 'edit') {
      const question = questions.filter(function (q) { return q.id === id; })[0];
      if (question) { openDialog(question); }
    } else if (button.dataset.action === 'delete') {
      if (!window.confirm('Delete question ' + id + '? This cannot be undone.')) { return; }
      try {
        await api.deleteQuestion(id);
        showToast('Question deleted.', 'success');
        loadQuestions();
      } catch (error) {
        showToast(error.message, 'error');
      }
    }
  });

  $('#question-filter-form').addEventListener('submit', function (event) {
    event.preventDefault();
    loadQuestions();
  });
  $('#filter-clear-button').addEventListener('click', function () {
    $('#filter-subject').value = '';
    $('#filter-topic').value = '';
    loadQuestions();
  });

  loadQuestions();
})();
