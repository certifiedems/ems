import apiClient from './apiClient'

/**
 * The free demo exam. Mirrors the session calls in examAPI, keyed by the demo's
 * session token; nothing here touches applications, payments or results.
 */
export const demoExamAPI = {
  // Per level: whether a demo is available, its size and duration, starts left today.
  getLevels: () => apiClient.get('/demo-exam/levels'),

  // The proctoring rules a demo rehearses (the default rules); nothing is recorded.
  getPolicy: () => apiClient.get('/demo-exam/policy'),

  // Starts a demo at a level, or rejoins the one already running there.
  start: (level) => apiClient.post('/demo-exam/start', { level }),

  getSessionQuestion: (sessionToken, questionNumber) =>
    apiClient.get(`/demo-exam/sessions/${sessionToken}/questions/${questionNumber}`),

  // Same short timeout as the real autosave: a background call must give way.
  saveProgress: (sessionToken, data) =>
    apiClient.post(`/demo-exam/sessions/${sessionToken}/progress`, data, { timeout: 8000 }),

  getProgress: (sessionToken) => apiClient.get(`/demo-exam/sessions/${sessionToken}/progress`),

  submit: (sessionToken, data) => apiClient.post(`/demo-exam/sessions/${sessionToken}/submit`, data),

  getResult: (sessionToken) => apiClient.get(`/demo-exam/sessions/${sessionToken}/result`),

  getHistory: () => apiClient.get('/demo-exam/me')
}

export default demoExamAPI
