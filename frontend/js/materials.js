/* ==========================================================
   materials.js - upload study material (materials.html).
   1. The file is sent to Java, which extracts the text.
   2. The student can generate a quiz from it (source MATERIAL).
   3. Java also asks the AI for key concepts, shown as
      "videos to watch" (YouTube search links).
   ========================================================== */

(async function () {
  await initSession();

  let current = null; // the material that is selected right now

  const dropzone = $('#dropzone');
  const input = $('#material-file');

  /** Show one uploaded material and ask for video ideas. */
  function select(material) {
    current = material;
    $('#material-kind').textContent = material.kind + ' · READY';
    $('#material-name').textContent = material.fileName;
    const tutorLink = $('#material-tutor-link');
    if (tutorLink) {
      tutorLink.href = 'tutor.html?materialId=' + encodeURIComponent(material.materialId)
        + '&topic=' + encodeURIComponent(material.suggestedTopic || '');
    }
    $('#material-card').classList.remove('hidden');
    loadVideos(material);
  }

  async function loadVideos(material) {
    const list = $('#video-list');
    list.innerHTML = '';
    $('#video-note').classList.add('hidden');
    $('#video-intro').textContent = 'Based on ' + material.fileName + ':';
    setLoading($('#video-loading'), true);
    try {
      const data = await api.videoSuggestions(material.materialId);
      list.innerHTML = (data.suggestions || []).map(function (s) {
        const watchUrl = escapeHtml(safeHttpUrl(s.watchUrl));
        const thumbUrl = escapeHtml(safeHttpUrl(s.thumbnailUrl));
        const title = escapeHtml(s.title);
        return '<li class="video-card">' +
          '<a class="video-thumb" href="' + watchUrl + '" target="_blank" rel="noopener noreferrer" aria-label="Watch ' + title + ' on YouTube">' +
            '<img src="' + thumbUrl + '" alt="" loading="lazy" onerror="this.style.display=\'none\'">' +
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
      if (list.children.length === 0) { $('#video-intro').textContent = 'No video ideas this time. Try another file.'; }
      else { $('#video-note').classList.remove('hidden'); }
    } catch (error) {
      // Videos are a bonus: an AI problem must not block the quiz.
      $('#video-intro').textContent = error.code === 'AI_UNAVAILABLE'
        ? 'The AI service is not available right now, so video ideas are paused. You can still make a quiz.'
        : error.message;
    } finally {
      setLoading($('#video-loading'), false);
    }
  }

  async function upload(file) {
    hideBanner($('#material-error'));
    if (!file) { return; }
    if (!/\.(pdf|pptx|txt)$/i.test(file.name)) {
      showBanner($('#material-error'), 'Please choose a PDF, PPTX or TXT file.', 'error');
      return;
    }
    if (file.size > 5 * 1024 * 1024) {
      showBanner($('#material-error'), 'That file is larger than 5 MB.', 'error');
      return;
    }
    $('#material-card').classList.add('hidden');
    setLoading($('#upload-loading'), true);
    try {
      const material = await api.uploadMaterial(file);
      select(material);
      loadList();
    } catch (error) {
      showBanner($('#material-error'), error.message, 'error');
    } finally {
      setLoading($('#upload-loading'), false);
      input.value = '';
    }
  }

  input.addEventListener('change', function () { upload(input.files[0]); });
  ['dragenter', 'dragover'].forEach(function (name) {
    dropzone.addEventListener(name, function (e) { e.preventDefault(); dropzone.classList.add('is-over'); });
  });
  ['dragleave', 'drop'].forEach(function (name) {
    dropzone.addEventListener(name, function (e) { e.preventDefault(); dropzone.classList.remove('is-over'); });
  });
  dropzone.addEventListener('drop', function (e) { upload(e.dataTransfer.files[0]); });

  $('#material-form').addEventListener('submit', function (event) {
    event.preventDefault();
    if (!current) { return; }
    launchQuiz({
      source: 'MATERIAL',
      materialId: current.materialId,
      topic: current.suggestedTopic,
      difficulty: $('#material-difficulty').value,
      count: Number($('#material-count').value),
      timed: false
    });
  });

  /** Earlier uploads, so a file does not have to be uploaded twice. */
  async function loadList() {
    const list = $('#material-list');
    try {
      const data = await api.materials();
      const items = data.materials || [];
      if (items.length === 0) {
        list.innerHTML = '<li class="empty-note">Nothing uploaded yet.</li>';
        return;
      }
      list.innerHTML = items.map(function (m, i) {
        return '<li><button type="button" class="material-row" data-index="' + i + '"><span class="icon">' + iconSvg('book') + '</span>' +
          '<span class="name">' + escapeHtml(m.fileName) + '</span><span class="count">' + escapeHtml(m.kind) + '</span></button></li>';
      }).join('');
      $all('.material-row', list).forEach(function (button) {
        button.addEventListener('click', function () {
          select(items[Number(button.dataset.index)]);
          $('#material-card').scrollIntoView({ behavior: 'smooth', block: 'center' });
        });
      });
    } catch (error) {
      showBanner($('#material-error'), error.message, 'error');
    }
  }

  loadList();
})();
