/* ==========================================================
   api.js - the ONLY file that talks to the Java backend.
   Every function sends one HTTP request to a Java HttpServer
   endpoint and returns the parsed JSON.

   Every request sends the header  X-User-Id  (the guest or
   member id) so the backend knows who is asking.

   ENDPOINT CONTRACT (the Java handlers must match this)
   ------------------------------------------------------
   POST /api/guest/start
        {} -> {userId, role:"GUEST", displayName}
   POST /api/auth/register
        {username, displayName, password, guestId} -> {userId, role:"MEMBER", displayName}
   POST /api/auth/login
        {username, password, guestId}              -> {userId, role, displayName}
        (guestId is optional: the guest's earlier history is attached to the account)
   GET  /api/dashboard
        -> {stats:{quizzesTaken, questionsAnswered, accuracy, studySeconds},
            recent:[{topic, difficulty, correct, total, timestamp}],
            recommendations:[{topic, difficulty, reason}],
            dailyGoals:[{label, current, target, done}]}      (dailyGoals is optional)
   GET  /api/questions/topics
        -> {topics:[{name, count}]}               (topics available in the saved question bank)
   POST /api/quiz/start
        {source:"AI"|"BANK", topic, difficulty:"EASY"|"MEDIUM"|"HARD"|"ANY", count, timed}
        -> {sessionId, topic, difficulty, timed,
            timeLimitSeconds (whole quiz; 0 when untimed; the browser only DISPLAYS the countdown,
                              Java measures the real time),
            questions:[{id, type:"MCQ"|"FIB"|"ORDER", text, instructions, difficulty, topic,
                        options:[{id, text}]}]}
           MCQ options have ids "A".."E". ORDER options are already shuffled and have ids "1".."n"
           (their original position). FIB has no options.
        Errors: {error, code:"AI_UNAVAILABLE"} when the AI service cannot be used.
   POST /api/quiz/answer
        {sessionId, questionId, answer}
           answer = option id for MCQ, typed text for FIB, ids in the student's order joined
           by commas for ORDER (for example "1,3,2")
        -> {correct, correctAnswer, correctOptionId, explanation, pointsEarned}
           (correctAnswer is readable text; correctOptionId only for MCQ)
   POST /api/quiz/finish
        {sessionId}
        -> {topic, difficulty, total, correct, accuracy, secondsTaken, pointsEarned,
            countsForLeaderboard, message}
   GET  /api/progress
        -> {totals:{quizzes, questionsAnswered, correct, incorrect, accuracy,
                    avgSecondsPerQuestion, studySeconds},
            strongestTopics:[{topic, accuracy}], weakestTopics:[{topic, accuracy}],
            dailyActivity:[{date, questions}],
            history (NEWEST FIRST):[{timestamp, topic, difficulty, mode, correct, total, accuracy,
                      secondsTaken, pointsEarned}]}
   GET  /api/leaderboard
        -> {entries:[{rank, displayName, points, quizzes}], you:{rank, points, quizzes} | null}
   POST /api/questions/import
        {fileName, content}  (content = the text of the JSON file)
        -> {imported, skipped, messages:[...]}
   GET  /api/report/progress
        -> {fileName, content}

   Errors: a non-200 status with {"error": "message", "code": "OPTIONAL_CODE"}.
   ========================================================== */

const API_BASE = ''; // same origin as the page (the Java server serves both)

/** Send one request and return parsed JSON, or throw an Error (with .code when the backend gives one). */
async function apiRequest(method, path, body) {
  // Demo mode (see mock.js) answers locally instead of calling the backend.
  if (window.MOCK_MODE) {
    return window.mockRequest(method, path, body);
  }

  const headers = { 'Content-Type': 'application/json' };
  const user = getCurrentUser();
  if (user) { headers['X-User-Id'] = user.userId; }

  let response;
  try {
    response = await fetch(API_BASE + path, {
      method: method,
      headers: headers,
      body: body === undefined ? undefined : JSON.stringify(body)
    });
  } catch (networkError) {
    throw new Error('Cannot reach the server. Is the Java backend running?');
  }

  let data = null;
  const text = await response.text();
  if (text) {
    try { data = JSON.parse(text); } catch (parseError) { data = null; }
  }
  if (!response.ok) {
    const error = new Error((data && data.error) || 'Request failed (status ' + response.status + ').');
    error.code = data && data.code;
    throw error;
  }
  return data;
}

/** One small function per backend feature, so pages never build URLs themselves. */
const api = {
  guestStart: function () { return apiRequest('POST', '/api/guest/start', {}); },
  register: function (details) { return apiRequest('POST', '/api/auth/register', details); },
  login: function (details) { return apiRequest('POST', '/api/auth/login', details); },

  dashboard: function () { return apiRequest('GET', '/api/dashboard'); },
  topics: function () { return apiRequest('GET', '/api/questions/topics'); },

  startQuiz: function (config) { return apiRequest('POST', '/api/quiz/start', config); },
  answer: function (sessionId, questionId, answer) {
    return apiRequest('POST', '/api/quiz/answer', { sessionId: sessionId, questionId: questionId, answer: answer });
  },
  finishQuiz: function (sessionId) { return apiRequest('POST', '/api/quiz/finish', { sessionId: sessionId }); },

  progress: function () { return apiRequest('GET', '/api/progress'); },
  leaderboard: function () { return apiRequest('GET', '/api/leaderboard'); },
  importQuestions: function (fileName, content) {
    return apiRequest('POST', '/api/questions/import', { fileName: fileName, content: content });
  },
  progressReport: function () { return apiRequest('GET', '/api/report/progress'); }
};
