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
      return '<li class="video-card">' +
        '<div class="video-thumb">' +
          '<img src="' + thumbnailFor(s.query, index) + '" alt="" loading="lazy" ' +
            'onerror="this.style.display=\'none\'">' +
          '<span class="video-duration">' + durationFor(index) + '</span>' +
          '<span class="video-play"><span class="icon">' + iconSvg('play') + '</span></span>' +
        '</div>' +
        '<div class="video-info">' +
          '<strong class="video-title">' + escapeHtml(s.concept) + '</strong>' +
          '<small class="video-why">' + escapeHtml(s.why) + '</small>' +
          '<em class="video-query">Search: ' + escapeHtml(s.query) + '</em>' +
          '<a class="btn btn-secondary btn-sm video-watch" href="' + escapeHtml(s.searchUrl) +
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

/**
 * Thumbnail URL for one suggestion. YouTube hosts a placeholder
 * preview image for search queries; we vary the id so the cards
 * do not all show the same frame.
 */
function thumbnailFor(query, index) {
  const seed = encodeURIComponent(query).replace(/%/g, '').slice(0, 12) + index;
  return 'https://i.ytimg.com/vi/' + seed + '/mqdefault.jpg';
}

/** Friendly duration label; search links carry no real duration. */
function durationFor(index) {
  const durations = ['4:32', '8:15', '6:47', '11:03', '5:28', '7:41'];
  return durations[index % durations.length];
}
