// Live deployments: set VITE_API_URL in Vercel to the Render API URL,
// e.g. https://daily-task-manager-api.onrender.com. Local dev: leave it
// empty and Vite proxies /api to localhost:8080 (see vite.config.js).
const API_BASE = import.meta.env.VITE_API_URL || ''

async function request(path, { token, method = 'GET', body } = {}) {
  const res = await fetch(`${API_BASE}${path}`, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    ...(body ? { body: JSON.stringify(body) } : {})
  })
  // Do NOT swallow a failed JSON parse as {}: a 200 HTML page (e.g. index.html
  // when the built frontend is served statically without an /api proxy) would
  // then be treated as valid data, and TrackerView's trackers.find() would
  // crash the whole app to a blank screen. Fail loudly instead.
  let data
  try { data = await res.json() } catch {
    const err = new Error('API did not return JSON — is the backend running and is /api reaching it?')
    err.status = res.status
    throw err
  }
  if (!res.ok) {
    // Attach the HTTP status so the app can tell "log in again" (401/403)
    // apart from a real error like a 404 or 500.
    const err = new Error(data.error || data.message || `Request failed (${res.status})`)
    err.status = res.status
    throw err
  }
  return data
}

export const api = {
  register: (body) => request('/api/auth/register', { method: 'POST', body }),
  login: (body) => request('/api/auth/login', { method: 'POST', body }),
  day: (token, date) => request(`/api/tasks/day?date=${date}`, { token }),
  week: (token) => request('/api/tasks/week', { token }),
  overdue: (token) => request('/api/tasks/overdue', { token }),
  search: (token, q) => request(`/api/tasks/search?q=${encodeURIComponent(q)}`, { token }),
  createTask: (token, body) => request('/api/tasks', { token, method: 'POST', body }),
  updateTask: (token, id, body) => request(`/api/tasks/${id}`, { token, method: 'PUT', body }),
  setStatus: (token, id, status) => request(`/api/tasks/${id}/status`, { token, method: 'PATCH', body: { status } }),
  deleteTask: (token, id) => request(`/api/tasks/${id}`, { token, method: 'DELETE' }),
  addSubTask: (token, id, title) => request(`/api/tasks/${id}/subtasks`, { token, method: 'POST', body: { title } }),
  toggleSubTask: (token, id, subId) => request(`/api/tasks/${id}/subtasks/${subId}/toggle`, { token, method: 'PATCH' }),
  deleteSubTask: (token, id, subId) => request(`/api/tasks/${id}/subtasks/${subId}`, { token, method: 'DELETE' }),
  reschedule: (token, id, action, date) => request(`/api/tasks/${id}/reschedule`, { token, method: 'POST', body: { action, date } }),
  rollover: (token) => request('/api/tasks/rollover', { token, method: 'POST' }),
  trackers: (token) => request('/api/trackers', { token }),
  trackerExample: (token) => request('/api/trackers/example', { token }),
  createTracker: (token, body) => request('/api/trackers', { token, method: 'POST', body }),
  deleteTracker: (token, id) => request(`/api/trackers/${id}`, { token, method: 'DELETE' }),
  setTrackerEntry: (token, id, day, itemIndex, done) =>
    request(`/api/trackers/${id}/days/${day}/items/${itemIndex}`, { token, method: 'PATCH', body: { done } }),
  reminderSettings: (token) => request('/api/reminders/settings', { token }),
  saveReminderSettings: (token, body) => request('/api/reminders/settings', { token, method: 'PUT', body }),
  reminderLog: (token) => request('/api/reminders/log', { token }),
}
