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

/**
 * Pretty-print a Java/C-like/SQL snippet row-by-row with clean 2-space indentation.
 * Preserves for(init; cond; step) headers and inline array literals like {1, 2, 3}.
 */
function formatCodeSnippet(rawCode) {
  const src = String(rawCode || '').replace(/\r\n/g, '\n').trim();
  if (!src) { return ''; }
  // Already nicely multi-line? Just normalize indentation cleanly.
  if (src.indexOf('\n') !== -1) {
    const rawLines = src.split('\n');
    let indent = 0;
    const out = [];
    rawLines.forEach(function (line) {
      const trimmed = line.trim();
      if (!trimmed) { return; }
      if (trimmed.charAt(0) === '}') { indent = Math.max(0, indent - 1); }
      out.push('  '.repeat(indent) + trimmed);
      const opens = (trimmed.match(/\{/g) || []).length;
      const closes = (trimmed.match(/\}/g) || []).length;
      if (trimmed.charAt(0) === '}') {
        indent = Math.max(0, indent + opens - Math.max(0, closes - 1));
      } else {
        indent = Math.max(0, indent + opens - closes);
      }
    });
    return out.join('\n');
  }

  // Single-line squashed code -> split row by row while respecting strings & parentheses.
  let out = '';
  let indent = 0;
  let parenDepth = 0;
  let inQuote = '';
  for (let i = 0; i < src.length; i++) {
    const ch = src.charAt(i);
    const prev = i > 0 ? src.charAt(i - 1) : '';
    if (inQuote) {
      out += ch;
      if (ch === inQuote && prev !== '\\') { inQuote = ''; }
      continue;
    }
    if (ch === '"' || ch === "'") {
      inQuote = ch;
      out += ch;
      continue;
    }
    if (ch === '(') { parenDepth++; out += ch; continue; }
    if (ch === ')') { parenDepth = Math.max(0, parenDepth - 1); out += ch; continue; }

    if (ch === '{') {
      // Keep short array literals like {1, 2, 3} on one line
      const rest = src.slice(i);
      const closeIdx = rest.indexOf('}');
      if (closeIdx > 0 && closeIdx < 48 && rest.slice(1, closeIdx).indexOf(';') === -1 && rest.slice(1, closeIdx).indexOf('{') === -1) {
        out += rest.slice(0, closeIdx + 1);
        i += closeIdx;
        continue;
      }
      indent++;
      out = out.replace(/[ \t]+$/, '') + ' {\n' + '  '.repeat(indent);
      while (i + 1 < src.length && src.charAt(i + 1) === ' ') { i++; }
      continue;
    }
    if (ch === '}') {
      indent = Math.max(0, indent - 1);
      out = out.replace(/[ \t]+$/, '');
      if (out.length > 0 && out.charAt(out.length - 1) !== '\n') { out += '\n'; }
      out += '  '.repeat(indent) + '}';
      const nextChar = src.slice(i + 1).trim().charAt(0);
      if (nextChar && nextChar !== ';' && nextChar !== ',' && nextChar !== ')') {
        out += '\n' + '  '.repeat(indent);
      }
      while (i + 1 < src.length && src.charAt(i + 1) === ' ') { i++; }
      continue;
    }
    if (ch === ';' && parenDepth === 0) {
      out += ';';
      if (i + 1 < src.length && src.slice(i + 1).trim().length > 0) {
        out += '\n' + '  '.repeat(indent);
      }
      while (i + 1 < src.length && src.charAt(i + 1) === ' ') { i++; }
      continue;
    }
    out += ch;
  }
  return out.replace(/\n{3,}/g, '\n\n').trim();
}

/** True when a text fragment looks like a Java/C/SQL code snippet. */
function looksLikeCode(text) {
  return /\b(public\s+class|public\s+static|System\.out\.|for\s*\(|while\s*\(|if\s*\(|int\[\]|String\[\]|int\s+[a-zA-Z_]\w*\s*=|double\s+[a-zA-Z_]\w*\s*=|boolean\s+[a-zA-Z_]\w*\s*=|String\s+[a-zA-Z_]\w*\s*=|return\s+[^;]+;|SELECT\s+.+\s+FROM\s+)/i.test(text);
}

/** Format inline math symbols & inline code cleanly (safe: escapes HTML first). */
function formatInlineMathAndCode(raw) {
  let text = String(raw === undefined || raw === null ? '' : raw);
  // Strip raw LaTeX / markdown delimiters
  text = text
    .replace(/\$\$/g, '')
    .replace(/\$/g, '')
    .replace(/\\frac\{([^}]+)\}\{([^}]+)\}/g, '($1 / $2)')
    .replace(/\\sqrt\{([^}]+)\}/g, '√($1)')
    .replace(/\bsqrt\(([^)]+)\)/gi, '√($1)')
    .replace(/\\pi\b/g, 'π')
    .replace(/\\theta\b/g, 'θ')
    .replace(/\\alpha\b/g, 'α')
    .replace(/\\beta\b/g, 'β')
    .replace(/\\infty\b/g, '∞')
    .replace(/\\pm\b|\+\/-/g, '±')
    .replace(/\\leq\b|\\le\b/g, '≤')
    .replace(/\\geq\b|\\ge\b/g, '≥')
    .replace(/\\neq\b/g, '≠')
    .replace(/\\times\b/g, '×')
    .replace(/\\div\b/g, '÷')
    .replace(/\\rightarrow\b|->/g, '→');

  let safe = escapeHtml(text);

  // Convert clean math comparisons outside code (<=, >=, !=)
  if (!looksLikeCode(text)) {
    safe = safe
      .replace(/&lt;=/g, '≤')
      .replace(/&gt;=/g, '≥')
      .replace(/!=/g, '≠');
  }

  // Exponents: x^(n+1), x^2, 2^n -> superscripts
  safe = safe
    .replace(/([A-Za-z0-9)\]])\^\(([^)]+)\)/g, '$1<sup>$2</sup>')
    .replace(/([A-Za-z0-9)\]])\^([0-9]+|[a-zA-Z])\b/g, '$1<sup>$2</sup>');

  // Markdown bold/inline-code if any survived
  safe = safe
    .replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>')
    .replace(/`([^`]+)`/g, '<code class="inline-code">$1</code>');

  return safe;
}

/**
 * Render rich educational text (questions, explanations, tutor turns, mistakes):
 * - Separates prose from code cleanly and formats code row-by-row in a dark <pre> block
 * - Converts math notation into clean superscripts and Unicode math symbols
 * - Turns blank-line paragraphs and bullet lists into crisp structured HTML
 */
function formatRichText(raw) {
  let text = String(raw === undefined || raw === null ? '' : raw)
    .replace(/\r\n/g, '\n')
    .replace(/\/N\//g, '\n')
    .replace(/^#{1,6}\s+/gm, '')
    .replace(/^[-=*_]{3,}$/gm, '')
    .trim();
  if (!text) { return ''; }

  // 1. Handle explicit fenced ```code``` blocks if present
  if (text.indexOf('```') !== -1) {
    const parts = text.split(/```(?:[a-zA-Z0-9_+-]+)?\n?/);
    return parts.map(function (part, idx) {
      if (idx % 2 === 1) {
        return '<pre class="code-block"><code>' + escapeHtml(formatCodeSnippet(part)) + '</code></pre>';
      }
      return part.trim() ? formatRichText(part) : '';
    }).join('');
  }

  // 2. Detect embedded single-line or multi-line code inside a question (e.g. "What is the output? int[] a = ...;")
  const codeStartMatch = text.match(/(?:^|\n|[:?]\s+)(public\s+class|public\s+static|class\s+[A-Z]|int\[\]|String\[\]|int\s+[a-zA-Z_]\w*\s*=|double\s+[a-zA-Z_]\w*\s*=|boolean\s+[a-zA-Z_]\w*\s*=|String\s+[a-zA-Z_]\w*\s*=|for\s*\(|while\s*\(|if\s*\(|System\.out\.|SELECT\s+)/);
  if (codeStartMatch && (text.indexOf(';') !== -1 || text.indexOf('{') !== -1 || /\bSELECT\b.+\bFROM\b/i.test(text))) {
    const matchIndex = codeStartMatch.index + codeStartMatch[0].indexOf(codeStartMatch[1]);
    const before = text.slice(0, matchIndex).trim();
    let codePart = text.slice(matchIndex).trim();
    let after = '';

    // Check if there's trailing prose after the last ';' or '}' (e.g. "What does it print?")
    const lastCodeChar = Math.max(codePart.lastIndexOf(';'), codePart.lastIndexOf('}'));
    if (lastCodeChar > 0 && lastCodeChar < codePart.length - 1) {
      const tail = codePart.slice(lastCodeChar + 1).trim();
      if (tail.length > 0 && /[?]$|^[A-Z][a-z]+\s/.test(tail)) {
        after = tail;
        codePart = codePart.slice(0, lastCodeChar + 1).trim();
      }
    }

    let html = '';
    if (before) { html += formatProseBlocks(before); }
    html += '<pre class="code-block"><code>' + escapeHtml(formatCodeSnippet(codePart)) + '</code></pre>';
    if (after) { html += formatProseBlocks(after); }
    return html;
  }

  return formatProseBlocks(text);
}

/** Format plain prose paragraphs and bullet lists with inline math & code styling. */
function formatProseBlocks(text) {
  const lines = String(text || '').split('\n');
  const html = [];
  let inList = false;
  lines.forEach(function (rawLine) {
    const line = rawLine.trim();
    if (!line) {
      if (inList) { html.push('</ul>'); inList = false; }
      return;
    }
    if (/^[-*\u2022]\s+/.test(line)) {
      if (!inList) { html.push('<ul class="rich-list">'); inList = true; }
      html.push('<li>' + formatInlineMathAndCode(line.replace(/^[-*\u2022]\s+/, '')) + '</li>');
    } else {
      if (inList) { html.push('</ul>'); inList = false; }
      html.push('<p>' + formatInlineMathAndCode(line) + '</p>');
    }
  });
  if (inList) { html.push('</ul>'); }
  return html.join('');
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
