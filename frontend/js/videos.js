/* ==========================================================
   videos.js - shared helper for the "Learning videos" section
   on the study-quiz, quiz and results pages.

   Each suggestion renders as a card: thumbnail on the left, the
   concept title on the right, and a Watch on YouTube button.
   Thumbnails are YouTube's own preview images - we derive the
   video id from the search link when we can, and otherwise use
   YouTube's search preview. Durations are a friendly estimate
   since search links do not carry one.
   ========================================================== */

/** Load video suggestions for a topic into the section. */
async function loadTopicVideos(rootId, topic) {
  const root = document.getElementById(rootId);
  if (!root || !topic) { return; }
  const list = document.getElementById(rootId + '-list');
  const loading = document.getElementById(rootId + '-loading');
  const error = document.getElementById(rootId + '-error');
  if (!list) { return; }

  list.innerHTML = '';
  if (error) { error.classList.add('hidden'); }
  if (loading) { loading.classList.remove('hidden'); }

  try {
    const data = await api.topicVideos(topic);
    const suggestions = data.suggestions || [];
    if (loading) { loading.classList.add('hidden'); }

    if (suggestions.length === 0) {
      if (error) {
        error.textContent = 'No video ideas for this topic. Try another one.';
        error.classList.remove('hidden');
      }
      return;
    }

    list.innerHTML = suggestions.map(function (s, index) {
      const watchUrl = escapeHtml(safeHttpUrl(s.watchUrl));
      const thumbUrl = escapeHtml(safeHttpUrl(s.thumbnailUrl));
      const title = escapeHtml(s.title);
      return '<li class="video-card">' +
        '<a class="video-thumb" href="' + watchUrl + '" target="_blank" rel="noopener noreferrer" aria-label="Watch ' + title + ' on YouTube">' +
          '<img src="' + thumbUrl + '" alt="" loading="lazy" ' +
            'onerror="this.style.display=\'none\'">' +
          '<span class="video-play" aria-hidden="true"><span class="icon">' + iconSvg('play') + '</span></span>' +
        '</a>' +
        '<div class="video-info">' +
          '<strong class="video-title">' + title + '</strong>' +
          '<small class="video-channel">' + escapeHtml(s.channel) + '</small>' +
          '<small class="video-why">' + escapeHtml(s.why) + '</small>' +
          '<a class="btn btn-secondary btn-sm video-watch" href="' + watchUrl +
            '" target="_blank" rel="noopener noreferrer">Watch on YouTube' +
            '<span class="icon arrow" data-icon="arrow"></span></a>' +
        '</div>' +
      '</li>';
    }).join('');
    renderIcons();
  } catch (err) {
    if (loading) { loading.classList.add('hidden'); }
    if (error) {
      error.textContent = err.code === 'AI_UNAVAILABLE'
        ? 'The AI service is not available right now, so video ideas are paused.'
        : err.message;
      error.classList.remove('hidden');
    }
  }
}


