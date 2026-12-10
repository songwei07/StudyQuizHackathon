/* ==========================================================
   mock.js - DEV ONLY demo data so the website can be viewed
   before the Java backend exists.

   Turn on  : open  index.html?mock=1   (remembered for this browser tab)
   Turn off : open  index.html?mock=0
   Reset    : open  index.html?mock=1&reset=1   (clears the demo history)
   Demo tip : type the topic  fail  with the AI source to see the AI-unavailable fallback.

   AT INTEGRATION TIME: delete this file and its <script> tags.

   The scoring below exists ONLY to make the demo feel real.
   In the real app, all scoring and rules live in Java.
   ========================================================== */

(function () {
  const STATE_KEY = 'studyquiz_mock_state';
  const params = new URLSearchParams(window.location.search);

  if (params.get('mock') === '1') { sessionStorage.setItem('studyquiz_mock', '1'); }
  if (params.get('mock') === '0') { sessionStorage.setItem('studyquiz_mock', '0'); }
  const host = (window.location && window.location.hostname) || '';
  const isStaticHost = /\.vercel\.app$/i.test(host) || window.location.protocol === 'file:';
  const storedMock = sessionStorage.getItem('studyquiz_mock');
  window.MOCK_MODE = storedMock === '1' || (storedMock !== '0' && isStaticHost);
  if (!window.MOCK_MODE) { return; }

  if (params.get('reset') === '1') {
    try { localStorage.removeItem(STATE_KEY); localStorage.removeItem('studyquiz_user'); } catch (error) { /* ignore */ }
  }

  /* ---------- small helpers ---------- */
  function pad(n) { return n < 10 ? '0' + n : '' + n; }
  function dateString(offsetDays) {
    const d = new Date();
    d.setDate(d.getDate() + offsetDays);
    return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate());
  }
  function nowStamp() {
    const d = new Date();
    return dateString(0) + ' ' + pad(d.getHours()) + ':' + pad(d.getMinutes()) + ':' + pad(d.getSeconds());
  }
  function shuffle(list) {
    for (let i = list.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      const temp = list[i]; list[i] = list[j]; list[j] = temp;
    }
    return list;
  }
  function fail(message, code) {
    const error = new Error(message);
    if (code) { error.code = code; }
    throw error;
  }

  /* ---------- demo question pool ---------- */
  // MCQ: options = choices, answer = letter. FIB: answers = accepted answers.
  // ORDER: options = items listed in the CORRECT order (the "backend" shuffles them).
  const POOL = [
    { id: 'D1', type: 'MCQ', topic: 'Java OOP', difficulty: 'EASY', text: 'What does the following Java code print?\nint[] nums = {2, 4, 6};\nint sum = 0;\nfor (int i = 0; i < nums.length; i++) {\n  sum += nums[i];\n}\nSystem.out.println(sum);',
      options: ['12', '6', '10', 'ArrayIndexOutOfBoundsException'], answer: 'A',
      explanation: 'The loop visits nums[0] = 2, nums[1] = 4, and nums[2] = 6, so sum becomes 2 + 4 + 6 = 12.' },
    { id: 'D2', type: 'MCQ', topic: 'Java OOP', difficulty: 'MEDIUM', text: 'For the quadratic equation x^2 - 5x + 6 = 0, what are the roots where x <= 3?',
      options: ['x = 2 and x = 3', 'x = -2 and x = -3', 'x = 1 and x = 6', 'x = sqrt(6)'], answer: 'A',
      explanation: 'Factoring x^2 - 5x + 6 = (x - 2)(x - 3) = 0 gives x = 2 and x = 3, both satisfying x <= 3.' },
    { id: 'D3', type: 'FIB', topic: 'Java OOP', difficulty: 'EASY', text: 'A class that cannot be instantiated and may contain abstract methods is called an ______ class.',
      answers: ['abstract'], explanation: 'An abstract class is declared with the abstract keyword. Subclasses must implement its abstract methods.' },
    { id: 'D4', type: 'ORDER', topic: 'Java OOP', difficulty: 'MEDIUM', text: 'Put these steps for creating and using an object in the correct order.',
      options: ['Declare the class', 'Write a constructor', 'Create an object with new', 'Call a method on the object'],
      explanation: 'A class must exist first, then a constructor defines how objects start, then new builds an object, and only then can you call its methods.' },
    { id: 'D5', type: 'MCQ', topic: 'Java OOP', difficulty: 'HARD', text: 'What does polymorphism allow?',
      options: ['One interface with many forms of behaviour', 'Hiding fields with private', 'Copying code between classes', 'Running code without compiling'], answer: 'A',
      explanation: 'Polymorphism lets code call the same method on different objects and get behaviour specific to each class. Hiding fields is encapsulation.' },
    { id: 'D6', type: 'FIB', topic: 'Java OOP', difficulty: 'MEDIUM', text: 'The keyword used to inherit from another class in Java is ______.',
      answers: ['extends'], explanation: 'class Dog extends Animal makes Dog a subclass of Animal. implements is used for interfaces.' },
    { id: 'B1', type: 'MCQ', topic: 'Database Management', difficulty: 'MEDIUM', text: 'Which SQL command retrieves data from a table?',
      options: ['SELECT', 'INSERT', 'UPDATE', 'DELETE'], answer: 'A',
      explanation: 'SELECT reads rows. INSERT adds rows, UPDATE changes rows and DELETE removes rows.' },
    { id: 'B2', type: 'FIB', topic: 'Database Management', difficulty: 'EASY', text: 'A ______ key uniquely identifies each row in a table.',
      answers: ['primary'], explanation: 'The primary key must be unique and not null for every row.' },
    { id: 'B3', type: 'ORDER', topic: 'Database Management', difficulty: 'MEDIUM', text: 'Arrange the parts of a basic SQL query in the order they must be written.',
      options: ['SELECT', 'FROM', 'WHERE', 'ORDER BY'],
      explanation: 'SQL requires SELECT first, then FROM, then the optional WHERE filter, and finally ORDER BY for sorting.' },
    { id: 'B4', type: 'MCQ', topic: 'Database Management', difficulty: 'HARD', text: 'Which normal form removes partial dependencies on a composite key?',
      options: ['First normal form', 'Second normal form', 'Third normal form', 'Boyce-Codd normal form'], answer: 'B',
      explanation: 'Second normal form requires every non-key column to depend on the whole key. Third normal form removes transitive dependencies.' }
  ];

  /* ---------- persistent demo state (history survives page changes) ---------- */
  function seedAttempts() {
    return [
      { timestamp: dateString(-3) + ' 18:20:00', topic: 'Java OOP', difficulty: 'EASY', mode: 'UNTIMED', correct: 7, total: 10, secondsTaken: 420, pointsEarned: 0, member: false },
      { timestamp: dateString(-2) + ' 20:05:00', topic: 'Database Management', difficulty: 'MEDIUM', mode: 'TIMED', correct: 5, total: 10, secondsTaken: 540, pointsEarned: 0, member: false },
      { timestamp: dateString(-1) + ' 19:40:00', topic: 'Java OOP', difficulty: 'MEDIUM', mode: 'UNTIMED', correct: 6, total: 8, secondsTaken: 380, pointsEarned: 0, member: false }
    ];
  }
  function loadState() {
    try {
      const saved = JSON.parse(localStorage.getItem(STATE_KEY));
      if (saved && saved.attempts && saved.bank) { return saved; }
    } catch (error) { /* ignore */ }
    return { attempts: seedAttempts(), bank: [] };
  }
  const state = loadState();
  function saveState() {
    try { localStorage.setItem(STATE_KEY, JSON.stringify(state)); } catch (error) { /* ignore */ }
  }

  const sessions = {}; // active quizzes live only in memory

  function allQuestions() { return POOL.concat(state.bank); }
  function topicMatches(q, topic) {
    const t = topic.toLowerCase();
    const qt = q.topic.toLowerCase();
    return t.indexOf(qt) !== -1 || qt.indexOf(t) !== -1 ||
      t.split(/\s+/).some(function (word) { return word.length > 3 && qt.indexOf(word) !== -1; });
  }

  /* ---------- statistics ---------- */
  function sum(list, field) { return list.reduce(function (total, item) { return total + item[field]; }, 0); }
  function percent(correct, total) { return total ? (correct * 100) / total : 0; }

  function topicStats() {
    const map = {};
    state.attempts.forEach(function (a) {
      map[a.topic] = map[a.topic] || { correct: 0, total: 0 };
      map[a.topic].correct += a.correct;
      map[a.topic].total += a.total;
    });
    return Object.keys(map).map(function (topic) {
      return { topic: topic, accuracy: percent(map[topic].correct, map[topic].total) };
    });
  }

  function memberPoints() {
    return sum(state.attempts.filter(function (a) { return a.member; }), 'pointsEarned');
  }
  function memberQuizzes() {
    return state.attempts.filter(function (a) { return a.member; }).length;
  }

  function todaysAttempts() {
    const today = dateString(0);
    return state.attempts.filter(function (a) { return a.timestamp.indexOf(today) === 0; });
  }

  /* ---------- request router ---------- */
  function handle(method, path, body) {
    const user = getCurrentUser();
    const member = !!user && user.role !== 'GUEST';
    const cleanPath = String(path || '').split('?')[0];
    const key = method + ' ' + cleanPath;

    switch (key) {
      case 'POST /api/guest/start':
        return { userId: 'G' + Math.floor(Math.random() * 900 + 100), role: 'GUEST', displayName: 'Guest' };

      case 'POST /api/auth/login': {
        if (!body.username || !body.password) { fail('Please enter your username and password.'); }
        const name = body.username.charAt(0).toUpperCase() + body.username.slice(1);
        return { userId: 'U001', role: 'MEMBER', displayName: name };
      }
      case 'POST /api/auth/register': {
        if (!/^[A-Za-z0-9]{3,20}$/.test(body.username || '')) { fail('Username must be 3-20 letters or digits.'); }
        if ((body.password || '').length < 6) { fail('Password must be at least 6 characters.'); }
        if (!(body.displayName || '').trim()) { fail('Please enter a display name.'); }
        return { userId: 'U001', role: 'MEMBER', displayName: body.displayName.trim() };
      }

      case 'GET /api/dashboard': {
        const today = todaysAttempts();
        const stats = {
          quizzesTaken: state.attempts.length,
          questionsAnswered: sum(state.attempts, 'total'),
          accuracy: percent(sum(state.attempts, 'correct'), sum(state.attempts, 'total')),
          studySeconds: sum(state.attempts, 'secondsTaken')
        };
        const recent = state.attempts.slice(-5).reverse().map(function (a) {
          return { topic: a.topic, difficulty: a.difficulty, correct: a.correct, total: a.total, timestamp: a.timestamp };
        });
        const weakest = topicStats().sort(function (a, b) { return a.accuracy - b.accuracy; }).slice(0, 3);
        const recommendations = weakest.map(function (t) {
          return { topic: t.topic, difficulty: t.accuracy < 60 ? 'EASY' : 'MEDIUM', reason: 'Your accuracy here is ' + Math.round(t.accuracy) + '%. A little more practice will help.' };
        });
        ['Cybersecurity Fundamentals', 'Trigonometric Identities', 'Java Object-Oriented Programming'].forEach(function (topic) {
          const already = recommendations.some(function (r) { return r.topic === topic; });
          if (recommendations.length < 3 && !already) {
            recommendations.push({ topic: topic, difficulty: 'MEDIUM', reason: 'Popular with students this week.' });
          }
        });
        const dailyGoals = [
          { label: 'Complete 1 quiz', current: Math.min(today.length, 1), target: 1 },
          { label: 'Answer 20 questions', current: Math.min(sum(today, 'total'), 20), target: 20 },
          { label: 'Study for 30 minutes', current: Math.min(Math.round(sum(today, 'secondsTaken') / 60), 30), target: 30 }
        ];
        dailyGoals.forEach(function (g) { g.done = g.current >= g.target; });
        const history = state.attempts.slice(-10).reverse().map(function (a) {
          return { timestamp: a.timestamp, topic: a.topic, difficulty: a.difficulty, correct: a.correct, total: a.total, accuracy: percent(a.correct, a.total), pointsEarned: a.pointsEarned };
        });
        const unresolvedMistakes = (state.mistakes || []).filter(function (m) { return m.status !== 'RESOLVED'; }).length;
        const exams = state.exams || [];
        let upcomingExam = null;
        if (exams.length > 0) {
          const ex = exams[0];
          const exTasks = (state.tasks || []).filter(function (t) { return t.examId === ex.examId; });
          upcomingExam = {
            examId: ex.examId, subject: ex.subject, examDate: ex.examDate, daysLeft: 7,
            dailyMinutes: ex.dailyMinutes,
            tasksDone: exTasks.filter(function (t) { return t.done; }).length,
            tasksTotal: exTasks.length
          };
        }
        return { streak: 3, unresolvedMistakes: unresolvedMistakes, upcomingExam: upcomingExam, history: history, stats: stats, recent: recent, recommendations: recommendations, dailyGoals: dailyGoals };
      }

      case 'GET /api/flags':
        return { flags: state.flags || [], count: (state.flags || []).length };

      case 'POST /api/flags/remove':
        state.flags = (state.flags || []).filter(function (f) { return f.flagId !== body.flagId; });
        saveState();
        return { removed: true };

      case 'POST /api/quiz/flag': {
        state.flags = state.flags || [];
        const s = sessions[body.sessionId];
        const q = s ? s.questions.filter(function (item) { return item.id === body.questionId; })[0] : null;
        if (!q) { fail('Question not found.'); }
        state.flags.unshift({
          flagId: 'F' + Date.now(), questionId: q.id, topic: q.topic, difficulty: q.difficulty,
          questionText: q.text, correctAnswer: q.answer || (q.answers ? q.answers[0] : ''), flaggedAt: nowStamp()
        });
        saveState();
        return { flagged: true, message: 'Question flagged. Review it on your progress page.' };
      }

      case 'GET /api/questions/topics': {
        const counts = {};
        allQuestions().forEach(function (q) { counts[q.topic] = (counts[q.topic] || 0) + 1; });
        return { topics: Object.keys(counts).map(function (name) { return { name: name, count: counts[name] }; }) };
      }

      case 'POST /api/quiz/start': {
        const topic = String(body.topic || '').trim() || (body.source === 'MATERIAL' ? 'My study material' : '');
        if (!topic) { fail('Please enter a topic.'); }
        if (body.source === 'MATERIAL' && !body.materialId) { fail('Upload a study file first.'); }
        if (body.source === 'AI' && /fail/i.test(topic)) {
          fail('The AI service is not available right now (this is the demo of the fallback message).', 'AI_UNAVAILABLE');
        }
        const count = Number(body.count);
        if (!(count >= 5 && count <= 20)) { fail('Choose between 5 and 20 questions.'); }

        let pool = allQuestions();
        const matches = pool.filter(function (q) { return topicMatches(q, topic); });
        if (body.source === 'BANK') {
          if (matches.length === 0) { fail('No saved questions match that topic. Try AI generation or upload your study materials.'); }
          pool = matches;
        } else if (matches.length > 0) {
          pool = matches; // demo "AI" reuses the closest demo questions
        }
        // Prefer the requested difficulty, but never return fewer questions than asked for.
        let chosen = shuffle(pool.slice());
        if (body.difficulty && body.difficulty !== 'ANY') {
          chosen.sort(function (a, b) {
            return (a.difficulty === body.difficulty ? 0 : 1) - (b.difficulty === body.difficulty ? 0 : 1);
          });
        }
        if (body.source !== 'BANK' && chosen.length < count) {
          // A real AI invents as many questions as requested; the demo tops up from its other questions.
          const others = shuffle(allQuestions().filter(function (q) { return chosen.indexOf(q) === -1; }));
          chosen = chosen.concat(others);
        }
        chosen = chosen.slice(0, count);

        const sessionId = 'S' + Date.now();
        sessions[sessionId] = { questions: chosen, answered: {}, correct: 0, points: 0, start: Date.now(), topic: topic, difficulty: body.difficulty, timed: !!body.timed, source: body.source };

        return {
          sessionId: sessionId, topic: topic, difficulty: body.difficulty, timed: !!body.timed,
          timeLimitSeconds: body.timed ? chosen.length * 60 : 0,
          questions: chosen.map(function (q) {
            let options = [];
            if (q.type === 'MCQ') {
              options = q.options.map(function (text, i) { return { id: 'ABCDE'.charAt(i), text: text }; });
            } else if (q.type === 'ORDER') {
              options = q.options.map(function (text, i) { return { id: String(i + 1), text: text }; });
              let tries = 0;
              do { shuffle(options); tries++; } while (tries < 10 && options.every(function (o, i) { return o.id === String(i + 1); }));
            }
            const instructions = q.type === 'FIB' ? 'Type the missing word, phrase or value.'
              : (q.type === 'ORDER' ? 'Drag the items (or use the arrow buttons) into the correct order.' : 'Choose the one correct answer.');
            return { id: q.id, type: q.type, text: q.text, instructions: instructions, difficulty: q.difficulty, topic: q.topic, options: options };
          })
        };
      }

      case 'POST /api/quiz/answer': {
        const s = sessions[body.sessionId];
        if (!s) { fail('This quiz session has expired. Please start a new quiz.'); }
        const q = s.questions.filter(function (item) { return item.id === body.questionId; })[0];
        if (!q) { fail('That question is not part of this quiz.'); }
        if (s.answered[q.id]) { fail('This question was already answered.'); }

        let correct = false;
        let correctAnswer = '';
        let correctOptionId = null;
        const given = String(body.answer || '').trim();

        if (q.type === 'MCQ') {
          correct = given === q.answer;
          correctOptionId = q.answer;
          correctAnswer = q.answer + '. ' + q.options['ABCDE'.indexOf(q.answer)];
        } else if (q.type === 'FIB') {
          correct = q.answers.some(function (a) { return a.toLowerCase() === given.toLowerCase(); });
          correctAnswer = q.answers.join(' / ');
        } else {
          const expected = q.options.map(function (t, i) { return String(i + 1); }).join(',');
          correct = given === expected;
          correctAnswer = q.options.map(function (t, i) { return (i + 1) + '. ' + t; }).join('  →  ');
        }

        const perLevel = { EASY: 10, MEDIUM: 15, HARD: 20 };
        const pointsEarned = correct && member ? perLevel[q.difficulty] : 0;
        s.answered[q.id] = true;
        if (correct) { s.correct++; }
        else {
          state.mistakes = state.mistakes || [];
          state.mistakes.unshift({
            mistakeId: 'MK' + Date.now(), topic: q.topic, difficulty: q.difficulty,
            questionText: q.text, studentAnswer: given || '(blank)', correctAnswer: correctAnswer,
            explanation: q.explanation, status: 'UNRESOLVED', recordedAt: nowStamp()
          });
          saveState();
        }
        s.points += pointsEarned;
        return { correct: correct, correctAnswer: correctAnswer, correctOptionId: correctOptionId, explanation: q.explanation, pointsEarned: pointsEarned };
      }

      case 'POST /api/quiz/finish': {
        const s = sessions[body.sessionId];
        if (!s) { fail('This quiz session has expired. Please start a new quiz.'); }
        const total = s.questions.length;
        const secondsTaken = Math.max(1, Math.round((Date.now() - s.start) / 1000));
        const bonus = member ? 5 : 0;
        const pointsEarned = s.points + bonus;
        state.attempts.push({
          timestamp: nowStamp(), topic: s.topic, difficulty: s.difficulty === 'ANY' ? 'MIXED' : s.difficulty,
          mode: s.timed ? 'TIMED' : 'UNTIMED', correct: s.correct, total: total,
          secondsTaken: secondsTaken, pointsEarned: pointsEarned, member: member
        });
        saveState();
        delete sessions[body.sessionId];
        return {
          topic: s.topic, difficulty: s.difficulty, total: total, correct: s.correct,
          accuracy: percent(s.correct, total), secondsTaken: secondsTaken, pointsEarned: pointsEarned,
          countsForLeaderboard: member,
          message: member ? 'Nice work! Your points were added to the leaderboard.' : 'Sign up to earn points and appear on the leaderboard.'
        };
      }

      case 'GET /api/progress': {
        const attempts = state.attempts;
        const stats = topicStats();
        const totalQuestions = sum(attempts, 'total');
        const totalCorrect = sum(attempts, 'correct');
        const studySeconds = sum(attempts, 'secondsTaken');
        const dailyActivity = [];
        for (let offset = -6; offset <= 0; offset++) {
          const day = dateString(offset);
          const dayAttempts = attempts.filter(function (a) { return a.timestamp.indexOf(day) === 0; });
          dailyActivity.push({ date: day, questions: sum(dayAttempts, 'total') });
        }
        return {
          totals: {
            quizzes: attempts.length, questionsAnswered: totalQuestions, correct: totalCorrect,
            incorrect: totalQuestions - totalCorrect, accuracy: percent(totalCorrect, totalQuestions),
            avgSecondsPerQuestion: totalQuestions ? studySeconds / totalQuestions : 0, studySeconds: studySeconds
          },
          strongestTopics: stats.slice().sort(function (a, b) { return b.accuracy - a.accuracy; }).slice(0, 3),
          weakestTopics: stats.slice().sort(function (a, b) { return a.accuracy - b.accuracy; }).slice(0, 3),
          topicMastery: stats.slice().sort(function (a, b) { return a.accuracy - b.accuracy; }).map(function (s) {
            const band = s.accuracy >= 80 ? 'Strong' : (s.accuracy >= 65 ? 'Good' : (s.accuracy >= 50 ? 'Average' : 'Needs improvement'));
            const openCount = (state.mistakes || []).filter(function (m) { return m.status !== 'RESOLVED' && m.topic === s.topic; }).length;
            return { topic: s.topic, accuracy: s.accuracy, band: band, totalQuestions: 10, unresolvedMistakes: openCount };
          }),
          unresolvedMistakes: (state.mistakes || []).filter(function (m) { return m.status !== 'RESOLVED'; }).length,
          dailyActivity: dailyActivity,
          history: attempts.slice().reverse().map(function (a) {
            return { timestamp: a.timestamp, topic: a.topic, difficulty: a.difficulty, mode: a.mode, correct: a.correct, total: a.total,
              accuracy: percent(a.correct, a.total), secondsTaken: a.secondsTaken, pointsEarned: a.pointsEarned };
          })
        };
      }

      case 'GET /api/leaderboard': {
        const rows = [
          { displayName: 'Aisyah', points: 540, quizzes: 12 },
          { displayName: 'Wei Jie', points: 480, quizzes: 10 },
          { displayName: 'Priya', points: 455, quizzes: 9 },
          { displayName: 'Hakim', points: 300, quizzes: 7 },
          { displayName: 'Mei Ling', points: 210, quizzes: 5 }
        ];
        if (member) { rows.push({ displayName: user.displayName, points: memberPoints(), quizzes: memberQuizzes(), you: true }); }
        rows.sort(function (a, b) { return b.points - a.points || b.quizzes - a.quizzes; });
        let you = null;
        const entries = rows.map(function (row, i) {
          if (row.you) { you = { rank: i + 1, points: row.points, quizzes: row.quizzes }; }
          return { rank: i + 1, displayName: row.displayName, points: row.points, quizzes: row.quizzes };
        });
        return { entries: entries, you: you };
      }

      case 'POST /api/materials/upload': {
        // The real Java server extracts the text from the PDF/PPTX/TXT. The demo only reads TXT.
        const name = body && body.name ? body.name : 'notes.txt';
        const kindMatch = /\.(pdf|pptx|txt)$/i.exec(name);
        if (!kindMatch) { fail('Unsupported file type. Upload a PDF, PPTX or TXT file.'); }
        if (body.size > 5 * 1024 * 1024) { fail('That file is larger than 5 MB.'); }
        const kind = kindMatch[1].toUpperCase();
        const material = {
          materialId: 'M' + Date.now(), fileName: name, kind: kind, characters: Math.max(1200, Math.round(body.size / 2)),
          uploadedAt: nowStamp(),
          preview: 'Demo mode: the Java server will read the real text of this ' + kind + ' file and send it to the AI. Here is a sample of what it would show...',
          suggestedTopic: name.replace(/\.[^.]+$/, '').replace(/[_-]+/g, ' ').slice(0, 60)
        };
        state.materials = state.materials || [];
        state.materials.unshift(material);
        saveState();
        return material;
      }

      case 'POST /api/materials/videos': {
        const m = (state.materials || []).filter(function (x) { return x.materialId === body.materialId; })[0];
        if (!m) { fail('Material not found. Upload it again.'); }
        const t = m.suggestedTopic;
        const concepts = [
          ['Core ideas of ' + t, 'A friendly overview before the details.', t + ' explained for beginners'],
          ['Worked examples: ' + t, 'Seeing problems solved step by step.', t + ' worked examples'],
          ['Common mistakes in ' + t, 'Avoid the traps most students fall into.', t + ' common mistakes'],
          ['Exam revision: ' + t, 'A quick recap close to the test.', t + ' revision summary']
        ];
        return { topic: t, suggestions: concepts.map(function (c) {
          const url = 'https://www.youtube.com/results?search_query=' + encodeURIComponent(c[2]);
          return { concept: c[0], title: c[0], channel: 'YouTube Study Search', why: c[1], query: c[2], watchUrl: url, searchUrl: url, thumbnailUrl: '' };
        }) };
      }

      case 'POST /api/videos/topic': {
        const t = String((body && body.topic) || 'Study topic').trim();
        const concepts = [
          [t + ' — Core Concepts Explained', 'Clear introduction covering the fundamentals.', t + ' explained for beginners'],
          [t + ' — Worked Examples', 'Step-by-step practice problems and solutions.', t + ' worked examples'],
          [t + ' — Common Mistakes to Avoid', 'Spot and fix the most frequent exam errors.', t + ' common mistakes'],
          [t + ' — Quick Revision Summary', 'Fast recap right before a quiz or exam.', t + ' revision summary']
        ];
        return { topic: t, suggestions: concepts.map(function (c) {
          const url = 'https://www.youtube.com/results?search_query=' + encodeURIComponent(c[2]);
          return { concept: c[0], title: c[0], channel: 'YouTube Study Search', why: c[1], query: c[2], watchUrl: url, searchUrl: url, thumbnailUrl: '' };
        }) };
      }

      case 'GET /api/materials':
        return { materials: state.materials || [] };

      case 'GET /api/report/progress': {
        const attempts = state.attempts;
        const lines = ['STUDYQUIZ PROGRESS REPORT (demo)', 'Generated: ' + nowStamp(), '',
          'Quizzes taken: ' + attempts.length, 'Questions answered: ' + sum(attempts, 'total'),
          'Accuracy: ' + Math.round(percent(sum(attempts, 'correct'), sum(attempts, 'total'))) + '%', '', 'History:'];
        attempts.forEach(function (a) { lines.push('  ' + a.timestamp + '  ' + a.topic + '  ' + a.correct + '/' + a.total); });
        return { fileName: 'progress_report_demo.txt', content: lines.join('\n') + '\n' };
      }

      case 'POST /api/tutor/ask': {
        if (!body.question || !String(body.question).trim()) { fail('Please enter a question for the AI tutor.'); }
        const hint = String(body.mode || '').toUpperCase() === 'HINT';
        const hasHistory = !!(body.history && String(body.history).trim());
        const topicName = (body.topic && String(body.topic).trim()) || 'Java Arrays';
        let reply;
        if (!hasHistory) {
          reply = hint
            ? 'Let us learn ' + topicName + ' one step at a time.\nIn Java, arrays start counting at index 0, so the first element is always at position 0.\nint[] scores = {80, 90, 95};\nSystem.out.println(scores[0]);\nQuick check: which index gives you 95 in scores?'
            : 'Let us walk through ' + topicName + ' step by step.\nAn array stores fixed-size values of the same type starting at index 0:\nint[] scores = {80, 90, 95};\nSystem.out.println(scores[0]);\nBecause 80 is at index 0 and 90 is at index 1, the last valid index is always length - 1.\nQuick check: what does scores[2] print?';
        } else {
          reply = 'Nice follow-up! You are thinking along the right lines.\nRemember the rule: for an array of length n, valid indexes are 0 <= i <= n - 1.\nint last = scores[scores.length - 1];\nSystem.out.println(last);\nQuick check: if an array has length 5, what happens if you access index 5?';
        }
        return {
          reply: reply,
          contextLabel: body.materialId ? 'Grounded in your uploaded file (demo)' : ('Interactive session · ' + topicName),
          mode: hint ? 'HINT' : 'EXPLAIN'
        };
      }

      case 'GET /api/mistakes': {
        state.mistakes = state.mistakes || [
          { mistakeId: 'MK1', topic: 'Database Management', difficulty: 'HARD', questionText: 'Which normal form removes partial dependencies on a composite key?', studentAnswer: 'First normal form', correctAnswer: 'Second normal form', explanation: 'Second normal form requires every non-key column to depend on the whole composite key.', status: 'UNRESOLVED', recordedAt: dateString(-1) + ' 20:10:00' }
        ];
        return { mistakes: state.mistakes, unresolvedCount: state.mistakes.filter(function (m) { return m.status !== 'RESOLVED'; }).length };
      }

      case 'POST /api/mistakes/status': {
        (state.mistakes || []).forEach(function (m) { if (m.mistakeId === body.mistakeId) { m.status = body.resolved ? 'RESOLVED' : 'UNRESOLVED'; } });
        saveState();
        return { updated: true };
      }

      case 'POST /api/mistakes/delete': {
        state.mistakes = (state.mistakes || []).filter(function (m) { return m.mistakeId !== body.mistakeId; });
        saveState();
        return { deleted: true };
      }

      case 'GET /api/planner': {
        state.exams = state.exams || [];
        state.tasks = state.tasks || [];
        return { exams: state.exams, tasks: state.tasks, unresolvedMistakes: (state.mistakes || []).filter(function (m) { return m.status !== 'RESOLVED'; }).length };
      }

      case 'POST /api/planner/exam': {
        const subjectName = (body.subject || 'Exam').trim();
        const exam = { examId: 'EX' + Date.now(), subject: subjectName, examDate: body.examDate || dateString(7), daysLeft: 7, dailyMinutes: Number(body.dailyMinutes) || 120, topics: body.topics || '', createdAt: nowStamp() };
        state.exams = state.exams || [];
        state.tasks = state.tasks || [];
        state.exams.unshift(exam);
        const list = body.topics && body.topics.trim()
          ? body.topics.split(',').map(function (t) { return t.trim(); }).filter(Boolean)
          : [subjectName + ' — Core concepts', subjectName + ' — Worked examples', subjectName + ' — Timed recap quiz'];
        const per = Math.max(15, Math.round(exam.dailyMinutes / Math.max(1, list.length)));
        const created = list.map(function (t, i) {
          return { taskId: 'RT' + Date.now() + '_' + i, examId: exam.examId, topic: t, minutes: per, priority: i === 0 ? 'HIGH' : (i === 1 ? 'MEDIUM' : 'LOW'), reason: i === 0 ? 'Highest-priority focus block for ' + subjectName : 'Scheduled study block', done: false, plannedDate: dateString(0) };
        });
        state.tasks = created.concat(state.tasks);
        saveState();
        return { exam: exam, tasks: created };
      }

      case 'POST /api/planner/task': {
        (state.tasks || []).forEach(function (t) { if (t.taskId === body.taskId) { t.done = !!body.done; } });
        saveState();
        return { updated: true };
      }

      case 'POST /api/planner/regenerate':
        return { tasks: (state.tasks || []).filter(function (t) { return t.examId === body.examId; }) };

      case 'POST /api/planner/exam/delete': {
        state.exams = (state.exams || []).filter(function (e) { return e.examId !== body.examId; });
        state.tasks = (state.tasks || []).filter(function (t) { return t.examId !== body.examId; });
        saveState();
        return { deleted: true };
      }

      case 'POST /api/planner/advice':
        return { advice: 'Start with your highest-priority weak block while your focus is sharpest, spend 15 minutes testing unresolved mistakes without notes, and finish with a 5-question recap quiz.' };

      default:
        fail('Demo mode: no fake data for ' + key);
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
