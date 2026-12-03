/* ==========================================================
   ui.js - small helpers for presentation only
   (toasts, banners, loading states, safe text, formatting).
   No business rules live here.
   ========================================================== */

/** Short shortcut for document.querySelector. */
function $(selector, root) {
  return (root || document).querySelector(selector);
}

/** Short shortcut for document.querySelectorAll (returns a real array). */
function $all(selector, root) {
  return Array.prototype.slice.call((root || document).querySelectorAll(selector));
}

/** Escape text before putting it into innerHTML so user text can never inject HTML. */
function escapeHtml(value) {
  return String(value === undefined || value === null ? '' : value)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
}

/** Show a small popup message in the bottom-right corner. type: info | success | error */
function showToast(message, type) {
  let container = $('#toast-container');
  if (!container) {
    container = document.createElement('div');
    container.id = 'toast-container';
    container.className = 'toast-container';
    container.setAttribute('aria-live', 'polite');
    document.body.appendChild(container);
  }
  const toast = document.createElement('div');
  toast.className = 'toast ' + (type || 'info');
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(function () { toast.remove(); }, 4000);
}

/** Show a message inside a banner element. type: error | success | info | warning */
function showBanner(element, message, type) {
  if (!element) { return; }
  element.className = 'banner ' + (type || 'info');
  element.textContent = message;
  element.classList.remove('hidden');
}

/** Hide a banner element. */
function hideBanner(element) {
  if (element) { element.classList.add('hidden'); }
}

/** Show or hide a loading indicator element (the .loading block with a spinner). */
function setLoading(element, isLoading) {
  if (!element) { return; }
  element.classList.toggle('hidden', !isLoading);
}

/** Disable a button and change its label while a request is running. */
function setBusy(button, isBusy, busyText) {
  if (!button) { return; }
  if (isBusy) {
    button.dataset.originalText = button.textContent;
    button.textContent = busyText || 'Please wait...';
    button.disabled = true;
  } else {
    button.textContent = button.dataset.originalText || button.textContent;
    button.disabled = false;
  }
}

/** Format a number as a percentage with one decimal, e.g. 72.5%. */
function formatPercent(value) {
  const number = Number(value);
  return isNaN(number) ? '-' : number.toFixed(1).replace(/\.0$/, '') + '%';
}

/** Format seconds as a clock, e.g. 75 -> 1:15. */
function formatClock(totalSeconds) {
  const seconds = Math.max(0, Math.floor(Number(totalSeconds) || 0));
  const minutes = Math.floor(seconds / 60);
  const rest = seconds % 60;
  return minutes + ':' + (rest < 10 ? '0' : '') + rest;
}

/** Format seconds as a friendly study time, e.g. 5400 -> 1 h 30 min. */
function formatStudyTime(totalSeconds) {
  const minutes = Math.round((Number(totalSeconds) || 0) / 60);
  if (minutes < 60) { return minutes + ' min'; }
  return Math.floor(minutes / 60) + ' h ' + (minutes % 60) + ' min';
}

/** Turn "2026-11-24 19:40:00" into a short date such as "Nov 24". Falls back to the original text. */
function formatShortDate(timestamp) {
  const date = new Date(String(timestamp || '').replace(' ', 'T'));
  if (isNaN(date.getTime())) { return String(timestamp || ''); }
  return date.toLocaleDateString(undefined, { month: 'short', day: 'numeric' });
}

/** First letter of a name, upper case, for avatar circles. */
function initialOf(name) {
  const text = String(name || '').trim();
  return text ? text.charAt(0).toUpperCase() : '?';
}

/** Return an HTML badge for a difficulty level (EASY, MEDIUM, HARD). */
function difficultyBadge(difficulty) {
  const level = String(difficulty || '').toUpperCase();
  const css = level === 'HARD' ? 'badge-danger' : (level === 'MEDIUM' ? 'badge-warning' : 'badge-success');
  const label = level.charAt(0) + level.slice(1).toLowerCase();
  return '<span class="badge ' + css + '">' + escapeHtml(label || '-') + '</span>';
}

/** Fill a <select> with options. items = array of {value, label}. */
function fillSelect(select, items, firstOption) {
  select.innerHTML = '';
  if (firstOption) {
    const first = document.createElement('option');
    first.value = firstOption.value;
    first.textContent = firstOption.label;
    select.appendChild(first);
  }
  items.forEach(function (item) {
    const option = document.createElement('option');
    option.value = item.value;
    option.textContent = item.label;
    select.appendChild(option);
  });
}

/** Return the URL only when it uses http:// or https://; otherwise '#' to prevent javascript: injection. */
function safeHttpUrl(url) {
  const text = String(url || '').trim();
  return /^https?:\/\//i.test(text) ? text : '#';
}

/** Offer a block of text as a downloadable .txt file through a link element. */
function offerDownload(linkElement, fileName, text) {
  if (linkElement.dataset.blobUrl) {
    URL.revokeObjectURL(linkElement.dataset.blobUrl);
  }
  const blob = new Blob([text], { type: 'text/plain' });
  const url = URL.createObjectURL(blob);
  linkElement.dataset.blobUrl = url;
  linkElement.href = url;
  linkElement.download = fileName;
  linkElement.classList.remove('hidden');
}

/** Remember a quiz choice and open the quiz page, which asks the backend for the questions. */
function launchQuiz(config) {
  sessionStorage.setItem('studyquiz_quiz_config', JSON.stringify(config));
  window.location.href = 'quiz.html';
}

/** Show a small "demo data" badge when the page runs without the Java backend. */
document.addEventListener('DOMContentLoaded', function () {
  if (window.MOCK_MODE) {
    const badge = document.createElement('div');
    badge.className = 'mock-badge';
    badge.textContent = 'DEMO DATA - no backend';
    document.body.appendChild(badge);
  }
});
