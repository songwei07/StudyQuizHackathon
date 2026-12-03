/* ==========================================================
   tutor.js - AI Personal Tutor (tutor.html).
   Sends questions + optional material context + teaching mode
   to Java (/api/tutor/ask), which runs AIHelper.ask(...) and
   logs every reply to data/ai_log.txt.
   ========================================================== */

(async function () {
  await initSession();

  let selectedMode = 'HINT';

  const modeHintBtn = $('#mode-hint');
  const modeExplainBtn = $('#mode-explain');
  const modeHintText = $('#tutor-mode-hint');

  function setMode(mode) {
    selectedMode = mode;
    const isHint = mode === 'HINT';
    modeHintBtn.classList.toggle('active', isHint);
    modeExplainBtn.classList.toggle('active', !isHint);
    modeHintBtn.setAttribute('aria-checked', isHint ? 'true' : 'false');
    modeExplainBtn.setAttribute('aria-checked', isHint ? 'false' : 'true');
    modeHintText.textContent = isHint
      ? 'Gives guiding hints and a quick check question before revealing the full answer.'
      : 'Walks through the concept step-by-step with a worked example and a quick check question.';
  }

  modeHintBtn.addEventListener('click', function () { setMode('HINT'); });
  modeExplainBtn.addEventListener('click', function () { setMode('EXPLAIN'); });

  // Deep-link support from Materials, Knowledge Gap Tracker, or Mistake Notebook
  const params = new URLSearchParams(window.location.search);
  const presetTopic = params.get('topic');
  const presetQuestion = params.get('q');
  const presetMaterialId = params.get('materialId') || '';
  if (presetTopic) {
    $('#tutor-topic').value = presetTopic.slice(0, 80);
  }
  if (presetQuestion) {
    $('#tutor-question').value = presetQuestion.slice(0, 900);
  }

  // Quick starter prompt chips
  $all('#tutor-starters .chip').forEach(function (chip) {
    chip.addEventListener('click', function () {
      const topic = $('#tutor-topic').value.trim();
      const base = chip.dataset.prompt;
      $('#tutor-question').value = topic ? ('About ' + topic + ': ' + base) : base;
      $('#tutor-question').focus();
    });
  });

  // Load uploaded materials into the context dropdown
  async function loadMaterials() {
    try {
      const data = await api.materials();
      const items = (data.materials || []).map(function (m) {
        return { value: m.materialId, label: m.fileName + ' (' + m.kind + ')' };
      });
      fillSelect($('#tutor-material'), items, {
        value: '',
        label: items.length > 0 ? 'General study mode (or choose one of your files)' : 'General study mode (no files uploaded yet)'
      });
      if (presetMaterialId) {
        $('#tutor-material').value = presetMaterialId;
      }
    } catch (error) {
      // Keep default option if materials cannot be fetched
    }
  }

  function appendExchange(questionText, topic, reply, contextLabel, mode) {
    $('#tutor-empty').classList.add('hidden');
    const thread = $('#tutor-thread');
    const block = document.createElement('article');
    block.className = 'tutor-exchange';

    const modeBadge = mode === 'HINT'
      ? '<span class="badge badge-warning">Hint mode</span>'
      : '<span class="badge badge-info">Step-by-step</span>';
    const quizTopic = topic || 'Study review';

    block.innerHTML =
      '<div class="tutor-user-msg">' +
        '<span class="tutor-who">You</span>' +
        '<p>' + escapeHtml(questionText) + '</p>' +
      '</div>' +
      '<div class="tutor-ai-msg">' +
        '<div class="tutor-ai-head">' +
          '<span class="tutor-who">StudyMate Tutor</span>' +
          '<div class="tutor-badges">' + modeBadge +
            '<span class="badge badge-muted">' + escapeHtml(contextLabel) + '</span></div>' +
        '</div>' +
        '<div class="tutor-reply-body">' + escapeHtml(reply) + '</div>' +
        '<div class="tutor-ai-actions">' +
          (mode === 'HINT'
            ? '<button type="button" class="btn btn-secondary btn-sm tutor-full-btn">Show full explanation</button>'
            : '') +
          '<button type="button" class="btn btn-secondary btn-sm tutor-quiz-btn">Quiz me on ' + escapeHtml(quizTopic) + '</button>' +
        '</div>' +
      '</div>';

    const fullBtn = $('.tutor-full-btn', block);
    if (fullBtn) {
      fullBtn.addEventListener('click', function () {
        setMode('EXPLAIN');
        $('#tutor-question').value = questionText;
        $('#tutor-form').requestSubmit();
      });
    }

    $('.tutor-quiz-btn', block).addEventListener('click', function () {
      const materialId = $('#tutor-material').value;
      if (materialId) {
        launchQuiz({ source: 'MATERIAL', materialId: materialId, topic: quizTopic, difficulty: 'ANY', count: 5, timed: false });
      } else {
        launchQuiz({ source: 'AI', topic: quizTopic, difficulty: 'ANY', count: 5, timed: false });
      }
    });

    thread.insertBefore(block, thread.firstChild);
  }

  $('#tutor-form').addEventListener('submit', async function (event) {
    event.preventDefault();
    hideBanner($('#tutor-error'));

    const question = $('#tutor-question').value.trim();
    const topic = $('#tutor-topic').value.trim();
    const materialId = $('#tutor-material').value;
    if (!question) {
      showBanner($('#tutor-error'), 'Please type a question first.', 'error');
      return;
    }

    const submitBtn = $('#tutor-submit');
    setBusy(submitBtn, true, 'Asking tutor...');
    setLoading($('#tutor-loading'), true);
    try {
      const data = await api.tutorAsk({
        question: question,
        topic: topic,
        materialId: materialId,
        mode: selectedMode
      });
      appendExchange(question, topic, data.reply, data.contextLabel, data.mode);
      $('#tutor-question').value = '';
    } catch (error) {
      const msg = error.code === 'AI_UNAVAILABLE'
        ? 'The AI Tutor is unavailable right now (' + error.message + '). You can still review your Mistake Notebook, Progress charts, or Revision Planner.'
        : error.message;
      showBanner($('#tutor-error'), msg, 'error');
    } finally {
      setBusy(submitBtn, false);
      setLoading($('#tutor-loading'), false);
    }
  });

  loadMaterials();
})();
