/* ==========================================================
   study-quiz.js - quiz setup (study-quiz.html).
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
    queueTopicVideos();
    $('#quiz-difficulty').focus();
  }

  /* ---------- learning videos for the typed topic ---------- */

  let videoTimer = null;
  let lastVideoTopic = '';

  /** Load videos for the topic in the box (skips repeats, waits for typing pauses). */
  function queueTopicVideos() {
    const topic = $('#quiz-topic').value.trim();
    if (topic === lastVideoTopic) { return; }
    clearTimeout(videoTimer);
    if (!topic) {
      lastVideoTopic = '';
      $('#topic-videos-list').innerHTML = '';
      $('#topic-videos-hint').classList.remove('hidden');
      $('#topic-videos-hint').textContent = 'Type a topic above to find helpful videos.';
      return;
    }
    videoTimer = setTimeout(function () {
      lastVideoTopic = topic;
      // The section is always visible on this page; loadTopicVideos fills the list.
      loadTopicVideos('topic-videos', topic);
      $('#topic-videos-hint').classList.add('hidden');
    }, 600);
  }

  $('#quiz-topic').addEventListener('input', queueTopicVideos);

  /** Fill the topic box from a suggestion chip. */
  const chips = $all('#suggestion-chips .chip');
  chips.forEach(function (chip) {
    chip.setAttribute('aria-pressed', 'false');
    chip.addEventListener('click', function () {
      chips.forEach(function (c) {
        const active = c === chip;
        c.classList.toggle('selected', active);
        c.setAttribute('aria-pressed', active ? 'true' : 'false');
      });
      $('#quiz-topic').value = chip.dataset.topic;
      queueTopicVideos();
      $('#quiz-topic').focus();
    });
  });

  $('#topic-form').addEventListener('submit', function (event) {
    event.preventDefault();
    launchQuiz({
      source: $('#quiz-source').value,
      topic: $('#quiz-topic').value.trim(),
      difficulty: $('#quiz-difficulty').value,
      count: Number($('#quiz-count').value),
      timed: false
    });
  });
})();
