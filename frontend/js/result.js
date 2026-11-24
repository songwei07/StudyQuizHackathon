/* ==========================================================
   result.js - quiz result page (result.html).
   Displays the result computed by the Java backend and lets
   the student ask the AI to explain wrong answers.
   ========================================================== */

(function () {
  const user = requireLogin('STUDENT');
  if (!user) { return; }
  initNavbar(user);

  const result = JSON.parse(sessionStorage.getItem('studyquiz_last_result') || 'null');
  if (!result) {
    showBanner($('#result-error'), 'No recent quiz result found. Take a quiz from your dashboard first.', 'error');
    return;
  }

  /** Turn an answer code into readable text, e.g. "B" -> "B. array.length". */
  function describeAnswer(item, answer) {
    if (!answer) { return 'No answer'; }
    if (item.type === 'MCQ' && item.options) {
      const index = ['A', 'B', 'C', 'D'].indexOf(answer);
      if (index !== -1 && item.options[index] !== undefined) {
        return answer + '. ' + item.options[index];
      }
    }
    return answer.charAt(0) + answer.slice(1).toLowerCase(); // TRUE -> True
  }

  function renderSummary() {
    $('#score-percent').textContent = formatPercent(result.scorePercent);
    $('#score-circle').style.setProperty('--score', result.scorePercent);
    $('#score-circle').setAttribute('aria-label', 'Score ' + formatPercent(result.scorePercent));
    $('#score-detail').textContent = result.correct + ' out of ' + result.total + ' correct';
    $('#pass-status').innerHTML = passBadge(result.passed);
    $('#result-summary').classList.remove('hidden');
  }

  function renderReview() {
    const list = $('#review-list');
    const template = $('#review-item-template');

    result.review.forEach(function (item, index) {
      const card = template.content.firstElementChild.cloneNode(true);
      card.classList.add(item.isCorrect ? 'correct' : 'incorrect');

      const status = $('.review-status', card);
      status.textContent = item.isCorrect ? 'Correct' : 'Incorrect';
      status.classList.add(item.isCorrect ? 'badge-success' : 'badge-danger');
      $('.review-number', card).textContent = 'Question ' + (index + 1);
      $('.review-question', card).textContent = item.text;
      $('.review-your-answer', card).textContent = describeAnswer(item, item.yourAnswer);
      $('.review-correct-answer', card).textContent = describeAnswer(item, item.correctAnswer);

      const explainButton = $('.explain-button', card);
      const output = $('.explain-output', card);

      if (item.isCorrect) {
        // Nothing to explain for a correct answer.
        explainButton.classList.add('hidden');
        $('.review-correct-line', card).classList.add('hidden');
      } else {
        explainButton.addEventListener('click', async function () {
          setBusy(explainButton, true, 'Asking AI...');
          try {
            showAiReply(output, await api.explain(item.questionId, item.yourAnswer));
          } catch (error) {
            showToast(error.message, 'error');
          } finally {
            setBusy(explainButton, false);
          }
        });
      }
      list.appendChild(card);
    });
    $('#review-section').classList.remove('hidden');
  }

  renderSummary();
  renderReview();
})();
