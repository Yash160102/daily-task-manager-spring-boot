import { useEffect, useMemo, useState } from 'react'
import { api } from './api'

const STATUSES = ['TODO', 'STARTED', 'ON_HOLD', 'COMPLETED', 'CANCELLED']
const STATUS_LABEL = { TODO: 'To Do', STARTED: 'Started', ON_HOLD: 'On Hold', COMPLETED: 'Completed', CANCELLED: 'Cancelled' }
const PRIORITIES = ['LOW', 'MEDIUM', 'HIGH', 'URGENT']
const todayStr = () => new Date().toISOString().slice(0, 10)

function AuthPage({ onAuth }) {
  const [mode, setMode] = useState('login')
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  async function submit(e) {
    e.preventDefault()
    setError('')
    try {
      const data = mode === 'login'
        ? await api.login({ email, password })
        : await api.register({ name, email, password })
      onAuth(data)
    } catch (err) { setError(err.message) }
  }
  return (
    <div className="auth-wrap">
      <div className="card auth-card">
        <h1>Daily Task Manager</h1>
        <p className="muted">Your tasks, your day — only you can see them.</p>
        <div className="tabs">
          <button className={mode === 'login' ? 'active' : ''} onClick={() => setMode('login')}>Log in</button>
          <button className={mode === 'register' ? 'active' : ''} onClick={() => setMode('register')}>Register</button>
        </div>
        <form onSubmit={submit}>
          {mode === 'register' && <input placeholder="Your name" value={name} onChange={e => setName(e.target.value)} required />}
          <input type="email" placeholder="Email" value={email} onChange={e => setEmail(e.target.value)} required />
          <input type="password" placeholder="Password (min 6 characters)" value={password} onChange={e => setPassword(e.target.value)} required />
          {error && <p className="error">{error}</p>}
          <button className="primary" type="submit">{mode === 'login' ? 'Log in' : 'Create account'}</button>
        </form>
      </div>
    </div>
  )
}

function TaskCard({ task, token, refresh }) {
  const [subTitle, setSubTitle] = useState('')
  const [confirmDelete, setConfirmDelete] = useState(false)
  const [pickDate, setPickDate] = useState('')
  async function run(fn) { try { await fn(); refresh() } catch (e) { alert(e.message) } }
  const pct = task.subTasksTotal ? Math.round(100 * task.subTasksDone / task.subTasksTotal) : null
  return (
    <div className={`card task-card ${task.overdue ? 'overdue-card' : ''}`}>
      <div className="task-head">
        <button className="done-toggle" title="Mark completed" onClick={() => run(() => api.setStatus(token, task.id, task.status === 'COMPLETED' ? 'TODO' : 'COMPLETED'))}>
          {task.status === 'COMPLETED' ? '✓' : '○'}
        </button>
        <div className="task-main">
          <strong className={task.status === 'COMPLETED' ? 'struck' : ''}>{task.title}</strong>
          <div className="task-meta">
            <span className="badge">{task.priority}</span>
            <span className="badge">{task.category}</span>
            {task.dueTime && <span>⏰ {task.dueTime}</span>}
            {task.estimateMinutes && <span>~{task.estimateMinutes} min</span>}
            {task.recurring && <span>🔁 daily</span>}
          </div>
          {task.notes && <p className="muted">{task.notes}</p>}
          {task.overdue && <p className="overdue-label">⏰ {task.overdueLabel}{task.originalDueDate ? ` · originally due ${task.originalDueDate}` : ''}</p>}
          {task.needsReview && <p className="review">Still relevant? <button onClick={() => run(() => api.reschedule(token, task.id, 'still_relevant'))}>Keep it</button> <button onClick={() => run(() => api.reschedule(token, task.id, 'drop'))}>Drop it</button></p>}
        </div>
      </div>
      <div className="task-actions">
        <select value={task.status} onChange={e => run(() => api.setStatus(token, task.id, e.target.value))}>
          {STATUSES.map(s => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}
        </select>
        {confirmDelete
          ? <button className="danger" onClick={() => run(() => api.deleteTask(token, task.id))}>Tap again to delete</button>
          : <button onClick={() => setConfirmDelete(true)}>Delete</button>}
      </div>
      {task.overdue && (
        <div className="reschedule">
          <button onClick={() => run(() => api.reschedule(token, task.id, 'do_today'))}>Do today</button>
          <button onClick={() => run(() => api.reschedule(token, task.id, 'tomorrow'))}>Move to tomorrow</button>
          <button onClick={() => run(() => api.reschedule(token, task.id, 'done_late'))}>Mark done late</button>
          <input type="date" value={pickDate} onChange={e => setPickDate(e.target.value)} />
          <button disabled={!pickDate} onClick={() => run(() => api.reschedule(token, task.id, 'pick_date', pickDate))}>Pick a date</button>
        </div>
      )}
      <div className="subtasks">
        {task.subTasksTotal > 0 && <div className="sub-progress">☑ {task.subTasksDone}/{task.subTasksTotal} sub-tasks <div className="bar"><div style={{ width: pct + '%' }} /></div></div>}
        {task.subTasks.map(s => (
          <label key={s.id} className="subtask">
            <input type="checkbox" checked={s.done} onChange={() => run(() => api.toggleSubTask(token, task.id, s.id))} />
            <span className={s.done ? 'struck' : ''}>{s.title}</span>
            <button className="sub-x" onClick={() => run(() => api.deleteSubTask(token, task.id, s.id))} title="Remove sub-task">✕</button>
          </label>
        ))}
        <form onSubmit={e => { e.preventDefault(); if (!subTitle.trim()) return; run(() => api.addSubTask(token, task.id, subTitle.trim())); setSubTitle('') }}>
          <input placeholder="+ Add a small step…" value={subTitle} onChange={e => setSubTitle(e.target.value)} />
          <button type="submit">+ Sub-task</button>
        </form>
      </div>
    </div>
  )
}

function TaskForm({ token, date, onClose, refresh }) {
  const [title, setTitle] = useState('')
  const [notes, setNotes] = useState('')
  const [priority, setPriority] = useState('MEDIUM')
  const [category, setCategory] = useState('General')
  const [dueTime, setDueTime] = useState('')
  const [estimate, setEstimate] = useState('')
  const [recurring, setRecurring] = useState(false)
  const [lead, setLead] = useState(30)
  const [error, setError] = useState('')
  async function submit(e) {
    e.preventDefault()
    try {
      await api.createTask(token, { title, notes, priority, category, date, dueTime: dueTime || null,
        estimateMinutes: estimate ? Number(estimate) : null, recurring, reminderLeadMinutes: lead })
      refresh(); onClose()
    } catch (err) { setError(err.message) }
  }
  return (
    <div className="sheet">
      <div className="card sheet-card">
        <div className="sheet-head"><h2>New task</h2><button className="close" onClick={onClose}>✕</button></div>
        <form onSubmit={submit}>
          <input placeholder="Task title" value={title} onChange={e => setTitle(e.target.value)} required />
          <textarea placeholder="Notes (optional)" value={notes} onChange={e => setNotes(e.target.value)} />
          <div className="row">
            <label>Priority <select value={priority} onChange={e => setPriority(e.target.value)}>{PRIORITIES.map(p => <option key={p}>{p}</option>)}</select></label>
            <label>Category <input value={category} onChange={e => setCategory(e.target.value)} /></label>
          </div>
          <div className="row">
            <label>Due time <input type="time" value={dueTime} onChange={e => setDueTime(e.target.value)} /></label>
            <label>Estimate (min) <input type="number" min="0" value={estimate} onChange={e => setEstimate(e.target.value)} /></label>
          </div>
          <div className="row">
            <label>Remind me <select value={lead} onChange={e => setLead(Number(e.target.value))}>
              <option value={-1}>Off</option><option value={0}>At due time</option>
              <option value={15}>15 min before</option><option value={30}>30 min before</option><option value={60}>1 hour before</option>
            </select></label>
            <label className="check"><input type="checkbox" checked={recurring} onChange={e => setRecurring(e.target.checked)} /> Repeat daily</label>
          </div>
          {error && <p className="error">{error}</p>}
          <button className="primary" type="submit">Add task</button>
        </form>
      </div>
    </div>
  )
}

function TrackerView({ token }) {
  const [trackers, setTrackers] = useState([])
  const [selected, setSelected] = useState(null)
  const [day, setDay] = useState(1)
  const [form, setForm] = useState(null)
  const [error, setError] = useState('')
  const load = () => api.trackers(token).then(d => setTrackers(Array.isArray(d) ? d : [])).catch(e => setError(e.message))
  // Do NOT pass load directly to useEffect: it returns a Promise, and React
  // treats the return value as a cleanup function -> "destroy is not a function"
  // in StrictMode, which unmounts the whole page (blank screen on Trackers tab).
  useEffect(() => { load() }, [])
  const list = Array.isArray(trackers) ? trackers : []
  const current = list.find(t => t.id === selected) || list[0]
  const dayData = current?.days?.[day - 1]
  async function newTracker() {
    const ex = await api.trackerExample(token)
    setForm({ title: ex.title, items: ex.items, totalDays: 14, startDate: todayStr() })
  }
  async function createTracker(e) {
    e.preventDefault()
    try { await api.createTracker(token, form); setForm(null); load() } catch (err) { setError(err.message) }
  }
  return (
    <div>
      <div className="section-head"><h2>📈 Progress Trackers</h2><button className="primary" onClick={newTracker}>+ New Tracker</button></div>
      <p className="muted">A tracker is one daily checklist repeated over a set number of days. Each day starts blank and is filled in by hand — this is a daily checklist, not a medical test or automatic history.</p>
      {error && <p className="error">{error}</p>}
      {form && (
        <form className="card" onSubmit={createTracker}>
          <input value={form.title} onChange={e => setForm({ ...form, title: e.target.value })} required />
          <textarea rows="6" value={form.items} onChange={e => setForm({ ...form, items: e.target.value })} />
          <div className="row">
            <label>Days <input type="number" min="1" max="365" value={form.totalDays} onChange={e => setForm({ ...form, totalDays: Number(e.target.value) })} /></label>
            <label>Day 1 date <input type="date" value={form.startDate} onChange={e => setForm({ ...form, startDate: e.target.value })} /></label>
          </div>
          <button className="primary" type="submit">Create tracker</button>
          <button type="button" onClick={() => setForm(null)}>Cancel</button>
        </form>
      )}
      <div className="chips">{list.map(t => (
        <button key={t.id} className={current?.id === t.id ? 'chip active' : 'chip'} onClick={() => { setSelected(t.id); setDay(1) }}>{t.title}</button>
      ))}</div>
      {current && (
        <div className="card">
          <div className="section-head"><h3>{current.title}</h3>
            <button onClick={async () => { if (confirm('Delete this tracker?')) { await api.deleteTracker(token, current.id); load() } }}>Delete tracker</button>
          </div>
          <p className="muted">{current.totalDone}/{current.totalPossible} completed overall</p>
          <div className="day-strip">{current.days.map(d => (
            <button key={d.day} className={d.day === day ? 'day-btn active' : 'day-btn'} onClick={() => setDay(d.day)}>
              {d.day}<small>{d.doneCount}/{d.total}</small>
            </button>
          ))}</div>
          {dayData && (
            <div>
              <h4>Day {day} — {dayData.date} · {dayData.doneCount}/{dayData.total} completed</h4>
              <div className="bar big"><div style={{ width: (100 * dayData.doneCount / Math.max(1, dayData.total)) + '%' }} /></div>
              {dayData.items.map((item, i) => (
                <label key={i} className="subtask">
                  <input type="checkbox" checked={dayData.done[i]} onChange={() => api.setTrackerEntry(token, current.id, day, i, !dayData.done[i]).then(load)} />
                  <span className={dayData.done[i] ? 'struck' : ''}>{item}</span>
                </label>
              ))}
            </div>
          )}
        </div>
      )}
      {list.length === 0 && !form && <p className="muted">No trackers yet — tap “+ New Tracker”. The form comes pre-filled with the 14-day example.</p>}
    </div>
  )
}

function RemindersPanel({ token }) {
  const [settings, setSettings] = useState({ email: '', emailEnabled: false })
  const [log, setLog] = useState([])
  const [msg, setMsg] = useState('')
  const load = () => {
    api.reminderSettings(token).then(setSettings).catch(() => {})
    api.reminderLog(token).then(setLog).catch(() => {})
  }
  useEffect(() => { load() }, [])
  async function save(e) {
    e.preventDefault()
    try { await api.saveReminderSettings(token, { email: settings.email, emailEnabled: settings.emailEnabled }); setMsg('Saved.'); load() }
    catch (err) { setMsg(err.message) }
  }
  return (
    <div className="card">
      <h2>🔔 Reminders</h2>
      <p className="muted">Reminders are sent by email by the server every 5 minutes, so they work even when the app is closed. Email needs SMTP settings. See README.</p>
      <form onSubmit={save}>
        <input type="email" placeholder="Email for reminders" value={settings.email || ''} onChange={e => setSettings({ ...settings, email: e.target.value })} />
        <label className="check"><input type="checkbox" checked={settings.emailEnabled} onChange={e => setSettings({ ...settings, emailEnabled: e.target.checked })} /> Email reminders on</label>
        <button className="primary" type="submit">Save reminder settings</button>
      </form>
      {msg && <p>{msg}</p>}
      <h3>Recent reminder activity</h3>
      {log.length === 0 ? <p className="muted">No reminders sent yet.</p> : log.map(l => (
        <p key={l.id} className="muted">{l.createdAt} · {l.channel} · {l.status}{l.detail ? ` — ${l.detail}` : ''}</p>
      ))}
    </div>
  )
}

export default function App() {
  const [auth, setAuth] = useState(() => {
    try { return JSON.parse(localStorage.getItem('dtm-auth')) } catch { return null }
  })
  const token = auth?.token
  const [tab, setTab] = useState('day')
  const [date, setDate] = useState(todayStr())
  const [dayData, setDayData] = useState(null)
  const [week, setWeek] = useState(null)
  const [view, setView] = useState('list')
  const [filter, setFilter] = useState('')
  const [showForm, setShowForm] = useState(false)
  const [showReminders, setShowReminders] = useState(false)
  const [morning, setMorning] = useState(true)
  const [error, setError] = useState('')

  const refresh = () => {
    if (!token) return
    api.day(token, date).then(setDayData).catch(e => {
      // 401/403 means the saved login no longer matches the server —
      // e.g. the backend was restarted and the in-memory user is gone,
      // or the token expired. Don't stay stuck on an empty page:
      // log out so the login screen shows again.
      if (e.status === 401 || e.status === 403) logout()
      else setError(e.message)
    })
    api.week(token).then(setWeek).catch(() => {})
  }
  useEffect(() => { refresh() }, [token, date])

  function login(data) { setAuth(data); localStorage.setItem('dtm-auth', JSON.stringify(data)) }
  function logout() { setAuth(null); localStorage.removeItem('dtm-auth') }

  const tasks = useMemo(() => {
    let list = dayData?.tasks || []
    if (filter) list = list.filter(t => t.status === filter)
    return list
  }, [dayData, filter])

  if (!auth) return <AuthPage onAuth={login} />
  const pct = dayData?.todayTotal ? Math.round(100 * dayData.todayCompleted / dayData.todayTotal) : 0

  return (
    <div className="app">
      <header>
        <div><h1>Daily Task Manager</h1><span className="muted">Hi, {auth.name} · {date}</span></div>
        <div className="header-actions">
          <button className="primary" onClick={() => setShowForm(true)}>+ Add Task</button>
          <button onClick={() => setShowReminders(s => !s)}>🔔 Reminders</button>
          <button onClick={logout}>Log out</button>
        </div>
      </header>

      <nav className="tabs">
        <button className={tab === 'day' ? 'active' : ''} onClick={() => setTab('day')}>My Day</button>
        <button className={tab === 'trackers' ? 'active' : ''} onClick={() => setTab('trackers')}>📈 Trackers</button>
      </nav>

      {error && <p className="error">{error}</p>}
      {showReminders && <RemindersPanel token={token} />}

      {tab === 'trackers' ? <TrackerView token={token} /> : (
        <main>
          <div className="date-strip">
            <button onClick={() => setDate(d => new Date(new Date(d).getTime() - 86400000).toISOString().slice(0, 10))}>‹ Prev</button>
            <input type="date" value={date} onChange={e => setDate(e.target.value)} />
            <button onClick={() => setDate(todayStr())}>Today</button>
            <button onClick={() => setDate(d => new Date(new Date(d).getTime() + 86400000).toISOString().slice(0, 10))}>Next ›</button>
            <button onClick={async () => { await api.rollover(token); refresh() }}>Run Daily</button>
          </div>

          {dayData?.missedYesterday > 0 && morning && (
            <div className="card morning">
              <span>You missed {dayData.missedYesterday} task(s) yesterday — move them or drop them?</span>
              <button className="dismiss" onClick={() => setMorning(false)}>✕</button>
            </div>
          )}

          <div className="stats">
            <div className="stat"><strong>{pct}%</strong><span>today's progress</span><div className="bar"><div style={{ width: pct + '%' }} /></div></div>
            <div className="stat"><strong>{dayData?.todayCompleted || 0}/{dayData?.todayTotal || 0}</strong><span>today's tasks done</span></div>
            <div className="stat"><strong>{dayData?.overdueCount || 0}</strong><span>overdue (not counted in today's score)</span></div>
            <div className="stat"><strong>{week ? `${week.completed}/${week.total}` : '—'}</strong><span>this week done</span></div>
          </div>

          {dayData?.overdue?.length > 0 && (
            <section>
              <h2>⏰ Overdue ({dayData.overdue.length})</h2>
              <p className="muted">Not counted in today's score — give each one a decision.</p>
              {dayData.overdue.map(t => <TaskCard key={t.id} task={t} token={token} refresh={refresh} />)}
            </section>
          )}

          {dayData?.trackerItems?.length > 0 && (
            <section className="card">
              <h2>📈 From your trackers — Day {dayData.trackerItems[0].day}</h2>
              <p className="muted">
                {dayData.trackerItems.filter(i => i.done).length}/{dayData.trackerItems.length} done for this date.
                These are your tracker checklist items for this date only — ticking one here ticks it in the Trackers tab too. They are not counted in today's task score.
              </p>
              {dayData.trackerItems.map(item => (
                <label key={`${item.trackerId}-${item.itemIndex}`} className="subtask">
                  <input type="checkbox" checked={item.done} onChange={async () => { await api.setTrackerEntry(token, item.trackerId, item.day, item.itemIndex, !item.done); refresh() }} />
                  <span className={item.done ? 'struck' : ''}>{item.item} <small className="muted">· {item.trackerTitle}</small></span>
                </label>
              ))}
            </section>
          )}

          <div className="section-head">
            <h2>Today's tasks</h2>
            <div>
              <select value={filter} onChange={e => setFilter(e.target.value)}>
                <option value="">All statuses</option>
                {STATUSES.map(s => <option key={s} value={s}>{STATUS_LABEL[s]}</option>)}
              </select>
              <button className={view === 'list' ? 'active' : ''} onClick={() => setView('list')}>List</button>
              <button className={view === 'board' ? 'active' : ''} onClick={() => setView('board')}>Board</button>
            </div>
          </div>

          {tasks.length === 0 && <p className="muted">Nothing planned for this day. Add a task to get started.</p>}
          {view === 'list'
            ? tasks.map(t => <TaskCard key={t.id} task={t} token={token} refresh={refresh} />)
            : <div className="board">{STATUSES.filter(s => s !== 'CANCELLED').map(s => (
              <div key={s} className="board-col"><h3>{STATUS_LABEL[s]}</h3>
                {tasks.filter(t => t.status === s).map(t => <TaskCard key={t.id} task={t} token={token} refresh={refresh} />)}
              </div>
            ))}</div>}
        </main>
      )}
      {showForm && <TaskForm token={token} date={date} onClose={() => setShowForm(false)} refresh={refresh} />}
    </div>
  )
}
