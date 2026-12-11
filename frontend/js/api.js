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
        -> {streak, history (NEWEST FIRST, up to 10):[{timestamp, topic, difficulty,
            correct, total, accuracy, pointsEarned}],
            recommendations:[{topic, difficulty, reason}]}
   GET  /api/leaderboard?period=all|daily|weekly
        -> {period, entries:[{rank, displayName, points, quizzes}],
            you:{rank, points, quizzes} | null}
   GET  /api/questions/topics
        -> {topics:[{name, count}]}               (topics available in the saved question bank)
   POST /api/materials/upload
        RAW FILE BYTES as the request body (Content-Type: application/octet-stream),
        header  X-File-Name  = the URI-encoded file name. Accepts .pdf  .pptx  .txt  (max 5 MB).
        Java extracts the text (PPTX: unzip the slides and read the <a:t> text; PDF: inflate the
        text streams; TXT: read as is), saves it, and replies
        -> {materialId, fileName, kind:"PDF"|"PPTX"|"TXT", characters, preview (first ~300 chars),
            suggestedTopic}
        Errors: unsupported type, too large, or "no readable text" (for example a scanned PDF).
   GET  /api/materials
        -> {materials:[{materialId, fileName, kind, characters, uploadedAt}]}   (this user's uploads, newest first)
   POST /api/materials/videos
        {materialId}
        -> {topic, suggestions:[{concept, why, query, searchUrl}]}   (4-6 items)
        Java asks the AI for the key concepts of the material and a good YouTube search phrase for each,
        then builds searchUrl = "https://www.youtube.com/results?search_query=" + URL-encoded query.
        The AI is NOT asked for video ids or links (it cannot browse, so it would invent them).
   POST /api/videos/topic
        {topic}
        -> {topic, suggestions:[{concept, why, query, searchUrl}]}   (4-6 items)
        Works for ANY topic without an upload and without an AI key: Java builds each
        searchUrl = "https://www.youtube.com/results?search_query=" + URL-encoded phrase
        from the topic itself. No AI-invented links.
   POST /api/quiz/start
        {source:"AI"|"BANK"|"MATERIAL", topic, materialId (only for MATERIAL),
         difficulty:"EASY"|"MEDIUM"|"HARD"|"ANY", count, timed}
        source MATERIAL: Java sends the saved material text to the AI and asks for questions about it.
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
   POST /api/quiz/flag
        {sessionId, questionId}   (while the quiz is running)
        -> {flagged, message}     (code ALREADY_FLAGGED when flagged twice)
        Saves this question in the student's review list (data/flagged.txt).
   GET  /api/flags
        -> {flags:[{flagId, questionId, topic, difficulty, questionText, correctAnswer, flaggedAt}], count}
   POST /api/flags/remove
        {flagId}
        -> {removed}
   GET  /api/progress
        -> {totals:{quizzes, questionsAnswered, correct, incorrect, accuracy,
                    avgSecondsPerQuestion, studySeconds},
            strongestTopics:[{topic, accuracy}], weakestTopics:[{topic, accuracy}],
            dailyActivity:[{date, questions}],
            history (NEWEST FIRST):[{timestamp, topic, difficulty, mode, correct, total, accuracy,
                      secondsTaken, pointsEarned}]}
   GET  /api/report/progress
        -> {fileName, content}

   Errors: a non-200 status with {"error": "message", "code": "OPTIONAL_CODE"}.
   ========================================================== */

// Same origin on localhost and Render; when hosted on Vercel, call the live Render Java backend.
const API_BASE = /\.vercel\.app$/i.test((window.location && window.location.hostname) || '')
  ? 'https://studyquizhackathons.onrender.com'
  : '';

/** Send one request and return parsed JSON, or throw an Error (with .code when the backend gives one). */
async function apiRequest(method, path, body) {
  // Demo mode (see mock.js) answers locally instead of calling the backend.
  if (window.MOCK_MODE) {
    return window.mockRequest(method, path, body);
  }

  const headers = { 'Content-Type': 'application/json' };
  const user = getCurrentUser();
  if (user) { headers['X-User-Id'] = user.userId; }

  // A File is sent as raw bytes (study material upload); everything else is JSON.
  const isFile = (typeof File !== 'undefined') && body instanceof File;
  if (isFile) {
    headers['Content-Type'] = 'application/octet-stream';
    headers['X-File-Name'] = encodeURIComponent(body.name);
  }

  let response;
  try {
    response = await fetch(API_BASE + path, {
      method: method,
      headers: headers,
      body: body === undefined ? undefined : (isFile ? body : JSON.stringify(body))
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
  flagQuestion: function (sessionId, questionId) {
    return apiRequest('POST', '/api/quiz/flag', { sessionId: sessionId, questionId: questionId });
  },
  flags: function () { return apiRequest('GET', '/api/flags'); },
  removeFlag: function (flagId) { return apiRequest('POST', '/api/flags/remove', { flagId: flagId }); },

  progress: function () { return apiRequest('GET', '/api/progress'); },
  leaderboard: function (period) {
    return apiRequest('GET', '/api/leaderboard' + (period ? '?period=' + encodeURIComponent(period) : ''));
  },
  uploadMaterial: function (file) { return apiRequest('POST', '/api/materials/upload', file); },
  videoSuggestions: function (materialId) { return apiRequest('POST', '/api/materials/videos', { materialId: materialId }); },
  topicVideos: function (topic) { return apiRequest('POST', '/api/videos/topic', { topic: topic }); },
  materials: function () { return apiRequest('GET', '/api/materials'); },
  progressReport: function () { return apiRequest('GET', '/api/report/progress'); },

  tutorAsk: function (payload) { return apiRequest('POST', '/api/tutor/ask', payload); },

  mistakes: function (includeResolved) {
    return apiRequest('GET', '/api/mistakes' + (includeResolved === false ? '?resolved=0' : ''));
  },
  setMistakeStatus: function (mistakeId, resolved) {
    return apiRequest('POST', '/api/mistakes/status', { mistakeId: mistakeId, resolved: !!resolved });
  },
  deleteMistake: function (mistakeId) {
    return apiRequest('POST', '/api/mistakes/delete', { mistakeId: mistakeId });
  },

  planner: function () { return apiRequest('GET', '/api/planner'); },
  createExam: function (payload) { return apiRequest('POST', '/api/planner/exam', payload); },
  regeneratePlan: function (examId) { return apiRequest('POST', '/api/planner/regenerate', { examId: examId }); },
  setTaskDone: function (taskId, done) { return apiRequest('POST', '/api/planner/task', { taskId: taskId, done: !!done }); },
  deleteExam: function (examId) { return apiRequest('POST', '/api/planner/exam/delete', { examId: examId }); },
  plannerAdvice: function (examId) { return apiRequest('POST', '/api/planner/advice', { examId: examId }); }
};
