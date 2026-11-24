/* ==========================================================
   api.js - the ONLY file that talks to the Java backend.
   Every function below sends one HTTP request to a Java
   HttpServer endpoint and returns the parsed JSON.

   Logged-in requests send the header  X-User-Id  so the Java
   backend knows who is asking and can check their role.

   Endpoint contract (the Java handlers must match this):
     POST   /api/auth/register       {fullName, username, className, password} -> {userId, role, fullName}
     POST   /api/auth/login          {username, password}                     -> {userId, role, fullName}
     GET    /api/quiz/subjects                                                -> {subjects:[{name, topics:[...]}]}
     POST   /api/quiz/start          {subject, topic, count}                  -> {questions:[{id, type, subject, topic, difficulty, text, options:[]}]}
     POST   /api/quiz/submit         {subject, topic, answers:[{questionId, answer}]}
                                       -> {attemptId, total, correct, scorePercent, passed,
                                           review:[{questionId, type, text, options, yourAnswer, correctAnswer, isCorrect}]}
     GET    /api/quiz/history                                                 -> {attempts:[{attemptId, studentName, subject, topic, total, correct, scorePercent, passed, timestamp}]}
     GET    /api/quiz/summary        student -> {attemptsTaken, averageScore, bestScore, weakTopics:[{subject, topic, scorePercent}]}
                                     teacher -> {totalStudents, totalAttempts, classAverage, weakTopics:[...]}
     GET    /api/questions?subject=&topic=   (teacher)                        -> {questions:[{id, type, subject, topic, difficulty, text, options, correctAnswer}]}
     POST   /api/questions           (teacher) {type, subject, topic, difficulty, text, options, correctAnswer}
     PUT    /api/questions?id=Q001   (teacher) same body as POST
     DELETE /api/questions?id=Q001   (teacher)
     POST   /api/ai/explain          {questionId, yourAnswer}                 -> {available, reply}
     POST   /api/ai/study-plan       {}                                       -> {available, reply}
     GET    /api/report/student                                               -> {fileName, content}
     GET    /api/report/class        (teacher)                                -> {fileName, content}

   Errors: the backend answers with a non-200 status and {"error": "message"}.
   ========================================================== */

const API_BASE = ''; // same origin as the page (the Java server serves both)

/** Send one request and return parsed JSON, or throw an Error with a readable message. */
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
    throw new Error((data && data.error) || 'Request failed (status ' + response.status + ').');
  }
  return data;
}

/** One small function per backend feature, so pages never build URLs themselves. */
const api = {
  login: function (username, password) {
    return apiRequest('POST', '/api/auth/login', { username: username, password: password });
  },
  register: function (details) {
    return apiRequest('POST', '/api/auth/register', details);
  },

  subjects: function () { return apiRequest('GET', '/api/quiz/subjects'); },
  startQuiz: function (subject, topic, count) {
    return apiRequest('POST', '/api/quiz/start', { subject: subject, topic: topic, count: count });
  },
  submitQuiz: function (subject, topic, answers) {
    return apiRequest('POST', '/api/quiz/submit', { subject: subject, topic: topic, answers: answers });
  },
  history: function () { return apiRequest('GET', '/api/quiz/history'); },
  summary: function () { return apiRequest('GET', '/api/quiz/summary'); },

  listQuestions: function (subject, topic) {
    const query = '?subject=' + encodeURIComponent(subject || '') + '&topic=' + encodeURIComponent(topic || '');
    return apiRequest('GET', '/api/questions' + query);
  },
  addQuestion: function (question) { return apiRequest('POST', '/api/questions', question); },
  updateQuestion: function (id, question) {
    return apiRequest('PUT', '/api/questions?id=' + encodeURIComponent(id), question);
  },
  deleteQuestion: function (id) {
    return apiRequest('DELETE', '/api/questions?id=' + encodeURIComponent(id));
  },

  explain: function (questionId, yourAnswer) {
    return apiRequest('POST', '/api/ai/explain', { questionId: questionId, yourAnswer: yourAnswer });
  },
  studyPlan: function () { return apiRequest('POST', '/api/ai/study-plan', {}); },

  studentReport: function () { return apiRequest('GET', '/api/report/student'); },
  classReport: function () { return apiRequest('GET', '/api/report/class'); }
};
