/* ==========================================================
   tutor.js - Interactive AI Personal Tutor (tutor.html).
   Maintains a multi-turn back-and-forth study conversation
   and sends the recent transcript to Java (/api/tutor/ask),
   which calls AIHelper.ask(...) and logs replies to data/ai_log.txt.
   ========================================================== */

(async function () {
  await initSession();

  let selectedMode = 'HINT';
  let chatHistory = []; // [{ role: 'Student'|'Tutor', text: string }]
  let isSending = false;

  const modeHintBtn = $('#mode-hint');
  const modeExplainBtn = $('#mode-explain');
  const modeHintText = $('#tutor-mode-hint');
  const messagesBox = $('#tutor-messages');
  const emptyBox = $('#tutor-empty');
  const quickReplies = $('#tutor-quick-replies');
  const inputBox = $('#tutor-input');
  const sendBtn = $('#tutor-send');
  const turnBadge = $('#tutor-turn-badge');
  const contextLine = $('#tutor-context-line');

  function setMode(mode) {
    selectedMode = mode;
    const isHint = mode === 'HINT';
    modeHintBtn.classList.toggle('active', isHint);
    modeExplainBtn.classList.toggle('active', !isHint);
    modeHintBtn.setAttribute('aria-checked', isHint ? 'true' : 'false');
    modeExplainBtn.setAttribute('aria-checked', isHint ? 'false' : 'true');
    modeHintText.textContent = isHint
      ? 'Guides you with hints and checks your answer before giving away the full solution.'
      : 'Explains each step clearly with a tiny example and a quick check question.';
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
    inputBox.value = presetQuestion.slice(0, 900);
  }

  function updateTurnBadge() {
    const turns = Math.floor(chatHistory.length / 2);
    if (turns === 0) {
      turnBadge.textContent = 'Ready';
    } else {
      turnBadge.textContent = turns + ' turn' + (turns === 1 ? '' : 's');
    }
  }

  function scrollToBottom() {
    messagesBox.scrollTop = messagesBox.scrollHeight;
  }

  /** Build a compact plain-text transcript of the last 8 messages for Java. */
  function serializeHistory() {
    if (chatHistory.length === 0) { return ''; }
    return chatHistory.slice(-8).map(function (entry) {
      const compact = String(entry.text || '').replace(/\s+/g, ' ').trim().slice(0, 260);
      return entry.role + ': ' + compact;
    }).join('\n');
  }

  /** Append one chat bubble to the chronological conversation log. */
  function appendBubble(role, text, meta) {
    emptyBox.classList.add('hidden');
    const bubble = document.createElement('article');
    bubble.className = 'chat-bubble ' + (role === 'Student' ? 'user' : 'tutor');

    if (role === 'Student') {
      bubble.innerHTML =
        '<div class="chat-meta"><span class="tutor-who">You</span></div>' +
        '<div class="chat-body">' + formatRichText(text) + '</div>';
    } else {
      const modeBadge = meta && meta.mode === 'HINT'
        ? '<span class="badge badge-warning">Hint mode</span>'
        : '<span class="badge badge-info">Step-by-step</span>';
      bubble.innerHTML =
        '<div class="chat-meta">' +
          '<span class="tutor-who">StudyMate Tutor</span>' +
          '<div class="tutor-badges">' + modeBadge + '</div>' +
        '</div>' +
        '<div class="chat-body tutor-reply-body">' + formatRichText(text) + '</div>';
    }

    messagesBox.appendChild(bubble);
    scrollToBottom();
    return bubble;
  }

  /** Send one message in the interactive tutor conversation. */
  async function sendTutorMessage(questionText) {
    const cleaned = String(questionText || '').trim();
    if (!cleaned || isSending) { return; }

    hideBanner($('#tutor-error'));
    const topic = $('#tutor-topic').value.trim();
    const materialId = $('#tutor-material').value;
    const historyPayload = serializeHistory();

    isSending = true;
    const userBubble = appendBubble('Student', cleaned);
    inputBox.value = '';
    setBusy(sendBtn, true, 'Sending...');
    setLoading($('#tutor-loading'), true);
    scrollToBottom();

    try {
      const data = await api.tutorAsk({
        question: cleaned,
        topic: topic,
        materialId: materialId,
        mode: selectedMode,
        history: historyPayload
      });

      chatHistory.push({ role: 'Student', text: cleaned });
      chatHistory.push({ role: 'Tutor', text: data.reply });

      appendBubble('Tutor', data.reply, { mode: data.mode });
      contextLine.textContent = data.contextLabel || 'Interactive tutoring session';
      quickReplies.classList.remove('hidden');
      updateTurnBadge();
      inputBox.placeholder = 'Type your answer or ask a follow-up... (Enter to send)';
      inputBox.focus();
    } catch (error) {
      // Remove the unsent bubble and restore draft text so the student never loses it
      if (userBubble && userBubble.parentNode) {
        userBubble.parentNode.removeChild(userBubble);
      }
      if (chatHistory.length === 0) {
        emptyBox.classList.remove('hidden');
      }
      inputBox.value = cleaned;
      const msg = error.code === 'AI_UNAVAILABLE'
        ? 'The AI Tutor is unavailable right now (' + error.message + '). You can still use the Mistake Notebook, Progress charts, and Revision Planner.'
        : error.message;
      showBanner($('#tutor-error'), msg, 'error');
    } finally {
      isSending = false;
      setBusy(sendBtn, false);
      setLoading($('#tutor-loading'), false);
    }
  }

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

  // "Start guided lesson" launches an interactive bite-sized concept + check question
  $('#tutor-start-lesson').addEventListener('click', function () {
    const topic = $('#tutor-topic').value.trim();
    const materialSelect = $('#tutor-material');
    const materialId = materialSelect.value;
    const materialLabel = materialId && materialSelect.selectedOptions[0]
      ? materialSelect.selectedOptions[0].textContent
      : '';

    if (!topic && !materialId) {
      showToast('Enter a focus topic or choose uploaded notes first!', 'info');
      $('#tutor-topic').focus();
      return;
    }

    const subjectLabel = topic || materialLabel;
    const prompt = 'Teach me ' + subjectLabel +
      ' interactively: explain the first core concept simply with a short example, then ask me one quick question to check my understanding.';
    sendTutorMessage(prompt);
  });

  // Starter chips inside the empty state
  $all('#tutor-starters .chip').forEach(function (chip) {
    chip.addEventListener('click', function () {
      const topic = $('#tutor-topic').value.trim();
      const starter = chip.dataset.starter;
      const msg = topic ? ('About ' + topic + ': ' + starter) : starter;
      sendTutorMessage(msg);
    });
  });

  // Quick-reply chips above the chat bar
  $all('#tutor-quick-replies .chip').forEach(function (chip) {
    chip.addEventListener('click', function () {
      sendTutorMessage(chip.dataset.quick);
    });
  });

  // Bottom chat form submission
  $('#tutor-chat-form').addEventListener('submit', function (event) {
    event.preventDefault();
    const text = inputBox.value.trim();
    if (!text) {
      showBanner($('#tutor-error'), 'Please type your reply or question first.', 'error');
      inputBox.focus();
      return;
    }
    sendTutorMessage(text);
  });

  // Enter sends, Shift+Enter adds a newline
  inputBox.addEventListener('keydown', function (event) {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      $('#tutor-chat-form').requestSubmit();
    }
  });

  // Reset / start fresh session
  $('#tutor-reset').addEventListener('click', function () {
    chatHistory = [];
    $all('.chat-bubble', messagesBox).forEach(function (el) { el.remove(); });
    emptyBox.classList.remove('hidden');
    quickReplies.classList.add('hidden');
    contextLine.textContent = 'Ask anything or click "Start guided lesson" on the left';
    inputBox.placeholder = "Reply to your tutor's question, or ask anything... (Enter to send)";
    hideBanner($('#tutor-error'));
    updateTurnBadge();
    showToast('Started a fresh tutor session.', 'info');
  });

  // Jump straight into a practice quiz on the current topic/notes
  $('#tutor-quiz-topic').addEventListener('click', function () {
    const topic = $('#tutor-topic').value.trim() || 'Study review';
    const materialId = $('#tutor-material').value;
    if (materialId) {
      launchQuiz({ source: 'MATERIAL', materialId: materialId, topic: topic, difficulty: 'ANY', count: 5, timed: false });
    } else {
      launchQuiz({ source: 'AI', topic: topic, difficulty: 'ANY', count: 5, timed: false });
    }
  });

  loadMaterials();
})();
