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

/** Return an HTML badge for pass/fail. */
function passBadge(passed) {
  return passed
    ? '<span class="badge badge-success">Passed</span>'
    : '<span class="badge badge-danger">Not passed</span>';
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

/** Offer a block of text as a downloadable .txt file through a link element. */
function offerDownload(linkElement, fileName, text) {
  const blob = new Blob([text], { type: 'text/plain' });
  linkElement.href = URL.createObjectURL(blob);
  linkElement.download = fileName;
  linkElement.classList.remove('hidden');
}

/** Show an AI reply (or its fallback message) inside an output box. */
function showAiReply(box, data) {
  const available = data && data.available !== false;
  box.className = 'output-box ai-box' + (available ? '' : ' unavailable');
  box.innerHTML = '<span class="ai-label">' + (available ? 'AI answer' : 'AI unavailable') + '</span><br>';
  box.appendChild(document.createTextNode(data && data.reply ? data.reply : 'No reply received.'));
  box.classList.remove('hidden');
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
