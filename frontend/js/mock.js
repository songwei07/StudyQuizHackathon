/* ==========================================================
   mock.js - DEV ONLY demo data so the website can be viewed
   before the Java backend exists.

   Turn on  : open  login.html?mock=1   (remembered for the browser tab)
   Turn off : open  login.html?mock=0
   AT INTEGRATION TIME: delete this file and its <script> tags.

   The scoring below exists ONLY to make the demo feel real.
   In the real app, all scoring and rules live in Java.
   ========================================================== */

(function () {
  const params = new URLSearchParams(window.location.search);
  if (params.get('mock') === '1') { sessionStorage.setItem('studyquiz_mock', '1'); }
  if (params.get('mock') === '0') { sessionStorage.removeItem('studyquiz_mock'); }
  window.MOCK_MODE = sessionStorage.getItem('studyquiz_mock') === '1';
  if (!window.MOCK_MODE) { return; }

  // ----- fake data (lives only in memory, resets on refresh) -----
  let questions = [
    { id: 'Q001', type: 'MCQ', subject: 'Java', topic: 'Arrays', difficulty: 'EASY', text: 'Which index is the first element of a Java array?', options: ['0', '1', '-1', '2'], correctAnswer: 'A' },
    { id: 'Q002', type: 'MCQ', subject: 'Java', topic: 'Arrays', difficulty: 'MEDIUM', text: 'How do you get the number of elements an array can hold?', options: ['array.size()', 'array.length', 'array.count', 'length(array)'], correctAnswer: 'B' },
    { id: 'Q003', type: 'TF', subject: 'Java', topic: 'Loops', difficulty: 'EASY', text: 'A while loop can run zero times.', options: [], correctAnswer: 'TRUE' },
    { id: 'Q004', type: 'MCQ', subject: 'Java', topic: 'Loops', difficulty: 'MEDIUM', text: 'Which loop always runs its body at least once?', options: ['for', 'while', 'do-while', 'for-each'], correctAnswer: 'C' },
    { id: 'Q005', type: 'TF', subject: 'Mathematics', topic: 'Algebra', difficulty: 'EASY', text: 'The equation 2x + 4 = 10 has the solution x = 3.', options: [], correctAnswer: 'TRUE' },
    { id: 'Q006', type: 'MCQ', subject: 'Mathematics', topic: 'Algebra', difficulty: 'HARD', text: 'What are the roots of x^2 - 5x + 6 = 0?', options: ['1 and 6', '2 and 3', '-2 and -3', '5 and 1'], correctAnswer: 'B' }
  ];
  let attempts = [
    { attemptId: 'A001', studentName: 'Songwei', subject: 'Java', topic: 'Arrays', total: 10, correct: 7, scorePercent: 70, passed: true, timestamp: '2026-11-20 14:30' },
    { attemptId: 'A002', studentName: 'Aisyah', subject: 'Java', topic: 'Loops', total: 8, correct: 3, scorePercent: 37.5, passed: false, timestamp: '2026-11-21 09:15' },
    { attemptId: 'A003', studentName: 'Songwei', subject: 'Mathematics', topic: 'Algebra', total: 5, correct: 4, scorePercent: 80, passed: true, timestamp: '2026-11-22 20:05' }
  ];
  let lastQuizQuestions = [];
  let nextQuestionNumber = 7;

  // Remove the correct answer before sending a question to a student (the real backend does this too).
  function hideAnswer(q) {
    return { id: q.id, type: q.type, subject: q.subject, topic: q.topic, difficulty: q.difficulty, text: q.text, options: q.options };
  }

  function handle(method, fullPath, body) {
    const parts = fullPath.split('?');
    const path = parts[0];
    const query = new URLSearchParams(parts[1] || '');
    const user = getCurrentUser();
    const key = method + ' ' + path;

    switch (key) {
      case 'POST /api/auth/login': {
        if (!body.username || !body.password) { throw new Error('Please enter your username and password.'); }
        const isTeacher = body.username.toLowerCase().indexOf('teacher') === 0;
        return { userId: isTeacher ? 'U900' : 'U001', role: isTeacher ? 'TEACHER' : 'STUDENT', fullName: isTeacher ? 'Demo Teacher' : 'Songwei (demo)' };
      }
      case 'POST /api/auth/register':
        return { userId: 'U001', role: 'STUDENT', fullName: body.fullName || 'New Student' };

      case 'GET /api/quiz/subjects': {
        const result = [];
        questions.forEach(function (q) {
          let entry = result.filter(function (s) { return s.name === q.subject; })[0];
          if (!entry) { entry = { name: q.subject, topics: [] }; result.push(entry); }
          if (entry.topics.indexOf(q.topic) === -1) { entry.topics.push(q.topic); }
        });
        return { subjects: result };
      }
      case 'POST /api/quiz/start': {
        const pool = questions.filter(function (q) {
          return q.subject === body.subject && (!body.topic || q.topic === body.topic);
        });
        if (pool.length === 0) { throw new Error('No questions available for that choice.'); }
        lastQuizQuestions = pool.slice(0, body.count);
        return { questions: lastQuizQuestions.map(hideAnswer) };
      }
      case 'POST /api/quiz/submit': {
        const review = lastQuizQuestions.map(function (q) {
          const given = body.answers.filter(function (a) { return a.questionId === q.id; })[0];
          const yourAnswer = given ? given.answer : '';
          return { questionId: q.id, type: q.type, text: q.text, options: q.options, yourAnswer: yourAnswer, correctAnswer: q.correctAnswer, isCorrect: yourAnswer === q.correctAnswer };
        });
        const correct = review.filter(function (r) { return r.isCorrect; }).length;
        const scorePercent = review.length ? (correct * 100) / review.length : 0;
        attempts.push({ attemptId: 'A00' + (attempts.length + 1), studentName: user ? user.fullName : 'Student', subject: body.subject, topic: body.topic || 'Mixed', total: review.length, correct: correct, scorePercent: scorePercent, passed: scorePercent >= 50, timestamp: '2026-11-24 20:00' });
        return { attemptId: 'A00' + attempts.length, total: review.length, correct: correct, scorePercent: scorePercent, passed: scorePercent >= 50, review: review };
      }
      case 'GET /api/quiz/history':
        return { attempts: attempts };
      case 'GET /api/quiz/summary':
        if (user && user.role === 'TEACHER') {
          return { totalStudents: 2, totalAttempts: attempts.length, classAverage: 62.5, weakTopics: [{ subject: 'Java', topic: 'Loops', scorePercent: 37.5 }] };
        }
        return { attemptsTaken: 2, averageScore: 75, bestScore: 80, weakTopics: [{ subject: 'Java', topic: 'Arrays', scorePercent: 70 }] };

      case 'GET /api/questions': {
        const subject = query.get('subject').toLowerCase();
        const topic = query.get('topic').toLowerCase();
        return { questions: questions.filter(function (q) {
          return q.subject.toLowerCase().indexOf(subject) !== -1 && q.topic.toLowerCase().indexOf(topic) !== -1;
        }) };
      }
      case 'POST /api/questions': {
        if (!body.text) { throw new Error('Question text cannot be empty.'); }
        body.id = 'Q00' + nextQuestionNumber++;
        questions.push(body);
        return body;
      }
      case 'PUT /api/questions': {
        questions = questions.map(function (q) { return q.id === query.get('id') ? Object.assign({ id: q.id }, body) : q; });
        return { ok: true };
      }
      case 'DELETE /api/questions': {
        questions = questions.filter(function (q) { return q.id !== query.get('id'); });
        return { ok: true };
      }

      case 'POST /api/ai/explain':
        return { available: true, reply: '(Demo reply) The correct answer works because of how Java handles this concept. Re-read your lecture notes on this topic and try a similar question again.' };
      case 'POST /api/ai/study-plan':
        return { available: true, reply: '(Demo study plan)\n1. Review Java arrays: indexes start at 0.\n2. Practise 5 loop questions daily.\n3. Retake the Arrays quiz on Friday.' };

      case 'GET /api/report/student':
        return { fileName: 'student_report_demo.txt', content: 'STUDENT REPORT (demo)\nAttempts: 2\nAverage score: 75%\nWeak topics: Java / Arrays\n' };
      case 'GET /api/report/class':
        return { fileName: 'class_report_demo.txt', content: 'CLASS REPORT (demo)\nStudents: 2\nAttempts: ' + attempts.length + '\nClass average: 62.5%\n' };
      default:
        throw new Error('Demo mode: no fake data for ' + key);
    }
  }

  // Pretend the network takes a moment, so loading states can be seen.
  window.mockRequest = function (method, path, body) {
    return new Promise(function (resolve, reject) {
      setTimeout(function () {
        try { resolve(handle(method, path, body)); } catch (error) { reject(error); }
      }, 350);
    });
  };
})();
