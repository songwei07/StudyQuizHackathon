/* ==========================================================
   study-quiz.js - quiz setup and question import (study-quiz.html).
   Collects the student's choices and hands them to quiz.html.
   The Java backend validates every value again.
   ========================================================== */

(async function () {
  await initSession();

  if (window.MOCK_MODE) { $('#mock-hint').classList.remove('hidden'); }
  if (window.location.hash === '#topic-form') { $('#quiz-topic').focus(); }

  // A topic typed on the Overview page arrives as ?topic=...
  const presetTopic = new URLSearchParams(window.location.search).get('topic');
  if (presetTopic) {
    $('#quiz-topic').value = presetTopic.slice(0, 80);
    $('#quiz-difficulty').focus();
  }

  /** Fill the topic box from a suggestion chip. */
  $all('#suggestion-chips .chip').forEach(function (chip) {
    chip.addEventListener('click', function () {
      $('#quiz-topic').value = chip.dataset.topic;
      $('#quiz-topic').focus();
    });
  });

  /** Show the topics that are already in the saved question bank. */
  async function loadBankTopics() {
    const box = $('#bank-topics');
    try {
      const data = await api.topics();
      const topics = data.topics || [];
      if (topics.length === 0) {
        box.innerHTML = '<span class="empty-note">No saved questions yet. Import a file below.</span>';
        return;
      }
      box.innerHTML = topics.map(function (t) {
        return '<button type="button" class="chip chip-tile" data-topic="' + escapeHtml(t.name) + '">' +
          '<span class="icon">' + iconSvg('book') + '</span><span class="name">' + escapeHtml(t.name) + '</span>' +
          '<span class="count">' + escapeHtml(t.count) + '</span></button>';
      }).join('');
      $all('.chip', box).forEach(function (chip) {
        chip.addEventListener('click', function () {
          $('#quiz-topic').value = chip.dataset.topic;
          $('#quiz-source').value = 'BANK';
          showToast('Topic chosen. The source is now saved questions.', 'info');
          $('#topic-form').scrollIntoView({ behavior: 'smooth', block: 'center' });
        });
      });
    } catch (error) {
      showBanner($('#setup-error'), error.message, 'error');
    }
  }

  $('#topic-form').addEventListener('submit', function (event) {
    event.preventDefault();
    launchQuiz({
      source: $('#quiz-source').value,
      topic: $('#quiz-topic').value.trim(),
      difficulty: $('#quiz-difficulty').value,
      count: Number($('#quiz-count').value),
      timed: $('#quiz-timed').checked
    });
  });

  /** Read the chosen JSON file in the browser and send its text to the backend. */
  $('#import-button').addEventListener('click', async function () {
    const button = this;
    const result = $('#import-result');
    const messages = $('#import-messages');
    hideBanner(result);
    messages.classList.add('hidden');

    const file = $('#import-file').files[0];
    if (!file) {
      showBanner(result, 'Choose a .json file first.', 'warning');
      return;
    }
    setBusy(button, true, 'Importing...');
    try {
      const text = await file.text();
      const summary = await api.importQuestions(file.name, text);
      const type = summary.imported > 0 ? 'success' : 'warning';
      showBanner(result, 'Imported ' + summary.imported + ' question(s). Skipped ' + summary.skipped + '.', type);
      if (summary.messages && summary.messages.length > 0) {
        messages.innerHTML = summary.messages.map(function (m) { return '<li>' + escapeHtml(m) + '</li>'; }).join('');
        messages.classList.remove('hidden');
      }
      loadBankTopics();
    } catch (error) {
      showBanner(result, error.message, 'error');
    } finally {
      setBusy(button, false);
    }
  });

  loadBankTopics();
})();
