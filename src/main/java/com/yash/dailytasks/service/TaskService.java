package com.yash.dailytasks.service;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.entity.*;
import com.yash.dailytasks.exception.ApiExceptions.*;
import com.yash.dailytasks.repository.*;
import com.yash.dailytasks.security.CustomUserDetailsService;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class TaskService {
    private final TaskRepository tasks;
    private final SubTaskRepository subTasks;
    private final UserRepository users;
    private final CustomUserDetailsService userDetails;
    private final TrackerRepository trackerRepo;
    private final TrackerEntryRepository trackerEntryRepo;
    private final ReminderLogRepository reminderLogs;

    public TaskService(TaskRepository tasks, SubTaskRepository subTasks, UserRepository users,
                       CustomUserDetailsService userDetails,
                       TrackerRepository trackerRepo, TrackerEntryRepository trackerEntryRepo,
                       ReminderLogRepository reminderLogs) {
        this.tasks = tasks; this.subTasks = subTasks; this.users = users; this.userDetails = userDetails;
        this.trackerRepo = trackerRepo; this.trackerEntryRepo = trackerEntryRepo;
        this.reminderLogs = reminderLogs;
    }

    /** The logged-in user's id, from the JWT — never from the request body. */
    public Long currentUserId() {
        String email = SecurityContextHolder.getContext().getAuthentication().getName();
        return userDetails.userIdFor(email);
    }

    public User currentUser() {
        return users.findById(currentUserId()).orElseThrow(() -> new NotFound("User not found"));
    }

    /** Owner-checked lookup: another user's task is reported as 404, not 403. */
    public Task ownedTask(Long id) {
        return tasks.findByIdAndUserId(id, currentUserId())
                .orElseThrow(() -> new NotFound("Task not found"));
    }

    public TaskResponse toResponse(Task t) {
        LocalDate today = LocalDate.now();
        boolean overdue = t.isOverdue(today);
        String label = null;
        if (overdue) {
            LocalDate overdueFrom = t.getOriginalDueDate() != null && t.getOriginalDueDate().isBefore(today)
                    ? t.getOriginalDueDate() : t.getDate();
            if (overdueFrom.isBefore(today)) {
                long days = ChronoUnit.DAYS.between(overdueFrom, today);
                label = "overdue by " + days + (days == 1 ? " day" : " days");
            } else if (t.getDueTime() != null) {
                long mins = ChronoUnit.MINUTES.between(t.getDueTime(), LocalTime.now());
                label = mins < 60 ? "overdue by " + mins + " min" : "overdue by " + (mins / 60) + "h " + (mins % 60) + "m";
            }
        }
        boolean needsReview = t.getOriginalDueDate() != null
                && ChronoUnit.DAYS.between(t.getOriginalDueDate(), today) >= 3
                && t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED;
        List<SubTaskResponse> subs = t.getSubTasks().stream()
                .map(s -> new SubTaskResponse(s.getId(), s.getTitle(), s.isDone())).toList();
        long done = subs.stream().filter(SubTaskResponse::done).count();
        return new TaskResponse(t.getId(), t.getTitle(), t.getNotes(), t.getStatus(), t.getPriority(),
                t.getCategory(), t.getDate(), t.getDueTime(), t.getEstimateMinutes(), t.isRecurring(),
                t.getReminderLeadMinutes(), t.getOriginalDueDate(), overdue, label, needsReview,
                subs, (int) done, subs.size());
    }

    @Transactional
    public TaskResponse create(TaskRequest req) {
        Task t = new Task();
        t.setUser(currentUser());
        apply(t, req);
        if (t.getStatus() == null) t.setStatus(TaskStatus.TODO);
        if (t.getPriority() == null) t.setPriority(Priority.MEDIUM);
        t.setOriginalDueDate(t.getDate());
        return toResponse(tasks.save(t));
    }

    private void apply(Task t, TaskRequest req) {
        t.setTitle(req.title());
        t.setNotes(req.notes());
        if (req.status() != null) t.setStatus(req.status());
        if (req.priority() != null) t.setPriority(req.priority());
        if (req.category() != null && !req.category().isBlank()) t.setCategory(req.category());
        t.setDate(req.date());
        t.setDueTime(req.dueTime());
        t.setEstimateMinutes(req.estimateMinutes());
        if (req.recurring() != null) t.setRecurring(req.recurring());
        if (req.reminderLeadMinutes() != null) t.setReminderLeadMinutes(req.reminderLeadMinutes());
        t.setUpdatedAt(LocalDateTime.now());
    }

    @Transactional
    public TaskResponse update(Long id, TaskRequest req) {
        Task t = ownedTask(id);
        // Changing the date resets the reminder so it can fire for the new day.
        if (!Objects.equals(t.getDate(), req.date())) t.setReminderSentAt(null);
        apply(t, req);
        return toResponse(tasks.save(t));
    }

    @Transactional
    public TaskResponse updateStatus(Long id, TaskStatus status) {
        Task t = ownedTask(id);
        t.setStatus(status);
        t.setUpdatedAt(LocalDateTime.now());
        return toResponse(tasks.save(t));
    }

    @Transactional
    public void delete(Long id) {
        Task t = ownedTask(id); // 404 first, so another user's log rows are never touched
        // Reminder log rows reference the task with no cascade: without this,
        // deleting a task whose reminder ever fired fails with a foreign-key
        // 500 (Internal Server Error). Log history for a deleted task is meaningless.
        reminderLogs.deleteByTaskId(t.getId());
        tasks.delete(t); // subtasks cascade-deleted with the task
    }

    public DayResponse getDay(LocalDate date) {
        Long userId = currentUserId();
        List<Task> list = tasks.findByUserIdAndDateOrderByDueTimeAscCreatedAtAsc(userId, date);
        List<TaskResponse> all = list.stream().map(this::toResponse).toList();
        List<Task> overdueList = getOverdueEntities(userId, date);
        int todayTotal = all.size();
        int todayCompleted = (int) all.stream().filter(r -> r.status() == TaskStatus.COMPLETED).count();
        LocalDate yesterday = date.minusDays(1);
        int missedYesterday = (int) tasks.findByUserIdAndDateOrderByDueTimeAscCreatedAtAsc(userId, yesterday)
                .stream().filter(t -> t.getStatus() != TaskStatus.COMPLETED && t.getStatus() != TaskStatus.CANCELLED).count();
        return new DayResponse(date, all, overdueList.stream().map(this::toResponse).toList(),
                todayTotal, todayCompleted, todayCompleted, todayTotal,
                overdueList.size(), missedYesterday, trackerItemsForDate(userId, date));
    }

    /**
     * Tracker checklist items for one date only: a tracker day N belongs to
     * startDate + (N-1), so its items appear on My Day only on that date —
     * never on other dates, and never as copied Task rows. Ticking them in
     * My Day updates the same TrackerEntry as ticking them in the Trackers
     * tab. They are deliberately NOT counted in todayTotal/todayCompleted.
     */
    public List<TrackerDayItemResponse> trackerItemsForDate(Long userId, LocalDate date) {
        List<TrackerDayItemResponse> out = new ArrayList<>();
        for (Tracker tr : trackerRepo.findByUserIdOrderByCreatedAtDesc(userId)) {
            if (tr.getStartDate() == null) continue;
            long dayNum = ChronoUnit.DAYS.between(tr.getStartDate(), date) + 1;
            if (dayNum < 1 || dayNum > tr.getTotalDays()) continue;
            List<String> items = tr.itemList();
            for (int i = 0; i < items.size(); i++) {
                boolean done = trackerEntryRepo
                        .findByTrackerIdAndDayNumberAndItemIndex(tr.getId(), (int) dayNum, i)
                        .map(TrackerEntry::isDone).orElse(false);
                out.add(new TrackerDayItemResponse(tr.getId(), tr.getTitle(), (int) dayNum, i, items.get(i), done));
            }
        }
        return out;
    }

    public List<Task> getOverdueEntities(Long userId, LocalDate today) {
        // Past-due, not completed/cancelled, oldest first — including tasks
        // carried forward to today whose original due date is still in the past.
        List<Task> recent = tasks.findByUserIdAndDateBetweenOrderByDateAscDueTimeAsc(
                userId, today.minusDays(30), today);
        List<Task> all = recent.stream().filter(t -> t.isOverdue(today)).toList();
        List<Task> sorted = new ArrayList<>(all);
        sorted.sort(Comparator.comparing(t -> t.getOriginalDueDate() == null ? t.getDate() : t.getOriginalDueDate()));
        return sorted;
    }

    public List<TaskResponse> getOverdue() {
        return getOverdueEntities(currentUserId(), LocalDate.now()).stream().map(this::toResponse).toList();
    }

    public WeekSummaryResponse getWeekSummary(LocalDate end) {
        Long userId = currentUserId();
        LocalDate start = end.minusDays(6);
        List<Task> list = tasks.findByUserIdAndDateBetweenOrderByDateAscDueTimeAsc(userId, start, end);
        List<WeekDaySummary> days = new ArrayList<>();
        int total = 0, completed = 0;
        for (int i = 0; i < 7; i++) {
            LocalDate d = start.plusDays(i);
            List<Task> day = list.stream().filter(t -> t.getDate().equals(d)).toList();
            int done = (int) day.stream().filter(t -> t.getStatus() == TaskStatus.COMPLETED).count();
            days.add(new WeekDaySummary(d, day.size(), done));
            total += day.size(); completed += done;
        }
        return new WeekSummaryResponse(days, total, completed);
    }

    public List<TaskResponse> search(String q, String status) {
        Long userId = currentUserId();
        List<Task> list = (q == null || q.isBlank())
                ? tasks.findByUserIdAndDateBetweenOrderByDateAscDueTimeAsc(userId, LocalDate.now().minusDays(30), LocalDate.now().plusDays(30))
                : tasks.searchByTitle(userId, q);
        if (status != null && !status.isBlank()) {
            TaskStatus s = TaskStatus.valueOf(status.toUpperCase());
            list = list.stream().filter(t -> t.getStatus() == s).toList();
        }
        return list.stream().map(this::toResponse).toList();
    }

    // ---- Sub-tasks ----
    @Transactional
    public TaskResponse addSubTask(Long taskId, SubTaskRequest req) {
        Task t = ownedTask(taskId);
        SubTask s = new SubTask();
        s.setTask(t); s.setTitle(req.title());
        t.getSubTasks().add(s);
        return toResponse(tasks.save(t));
    }

    @Transactional
    public TaskResponse toggleSubTask(Long taskId, Long subId) {
        Task t = ownedTask(taskId);
        SubTask s = subTasks.findByIdAndTaskId(subId, taskId)
                .orElseThrow(() -> new NotFound("Sub-task not found"));
        s.setDone(!s.isDone());
        subTasks.save(s);
        return toResponse(tasks.findById(taskId).orElseThrow());
    }

    @Transactional
    public TaskResponse deleteSubTask(Long taskId, Long subId) {
        Task t = ownedTask(taskId);
        SubTask s = subTasks.findByIdAndTaskId(subId, taskId)
                .orElseThrow(() -> new NotFound("Sub-task not found"));
        t.getSubTasks().remove(s);
        subTasks.delete(s);
        return toResponse(t);
    }

    // ---- Overdue one-tap decisions ----
    @Transactional
    public TaskResponse reschedule(Long id, RescheduleRequest req) {
        Task t = ownedTask(id);
        LocalDate today = LocalDate.now();
        switch (req.action()) {
            // A reschedule is a decision: the new date becomes the due date,
            // so the task stops being overdue.
            case "do_today" -> { t.setDate(today); t.setOriginalDueDate(today); t.setReminderSentAt(null); }
            case "tomorrow" -> { t.setDate(today.plusDays(1)); t.setOriginalDueDate(today.plusDays(1)); t.setReminderSentAt(null); }
            case "pick_date" -> {
                if (req.date() == null) throw new BadRequest("date is required for pick_date");
                t.setDate(req.date()); t.setOriginalDueDate(req.date()); t.setReminderSentAt(null);
            }
            case "done_late" -> t.setStatus(TaskStatus.COMPLETED);
            case "drop" -> t.setStatus(TaskStatus.CANCELLED);
            case "still_relevant" -> { /* keep it: clear the review flag by refreshing the original date */ t.setOriginalDueDate(t.getDate()); }
            default -> throw new BadRequest("Unknown reschedule action: " + req.action());
        }
        t.setUpdatedAt(LocalDateTime.now());
        return toResponse(tasks.save(t));
    }

    // ---- Daily rollover (also called by the @Scheduled job) ----
    @Transactional
    public int rolloverForUser(Long userId, LocalDate target) {
        int changed = 0;
        // 1. Carry unfinished tasks from any earlier date to today.
        List<Task> unfinished = tasks.findByUserIdAndStatusNotInAndDateBefore(userId,
                List.of(TaskStatus.COMPLETED, TaskStatus.CANCELLED), target);
        for (Task t : unfinished) {
            if (t.getOriginalDueDate() == null) t.setOriginalDueDate(t.getDate());
            t.setDate(target);
            t.setReminderSentAt(null); // reminder may fire again for the new day
            t.setUpdatedAt(LocalDateTime.now());
            tasks.save(t);
            changed++;
        }
        // 2. Clone daily recurring tasks that finished yesterday (or earlier):
        //    a fresh TODO copy for today. Unfinished recurring tasks were
        //    already carried above, so they are not cloned again.
        List<Task> recurring = tasks.findByUserIdAndRecurringTrue(userId);
        for (Task src : recurring) {
            if (src.getDate() == null || !src.getDate().isBefore(target)) continue;
            if (src.getStatus() == TaskStatus.COMPLETED || src.getStatus() == TaskStatus.CANCELLED) {
                boolean alreadyThere = tasks.findByUserIdAndDateOrderByDueTimeAscCreatedAtAsc(userId, target)
                        .stream().anyMatch(t -> t.isRecurring() && t.getTitle().equals(src.getTitle()));
                if (alreadyThere) continue; // idempotent: never clone twice
                Task copy = new Task();
                copy.setUser(src.getUser());
                copy.setTitle(src.getTitle()); copy.setNotes(src.getNotes());
                copy.setStatus(TaskStatus.TODO); copy.setPriority(src.getPriority());
                copy.setCategory(src.getCategory()); copy.setDate(target);
                copy.setDueTime(src.getDueTime()); copy.setEstimateMinutes(src.getEstimateMinutes());
                copy.setRecurring(true); copy.setReminderLeadMinutes(src.getReminderLeadMinutes());
                copy.setOriginalDueDate(target);
                tasks.save(copy);
                for (SubTask s : src.getSubTasks()) {
                    SubTask c = new SubTask();
                    c.setTask(copy); c.setTitle(s.getTitle()); c.setDone(false);
                    copy.getSubTasks().add(c);
                }
                tasks.save(copy);
                changed++;
            }
        }
        return changed;
    }

    /** Rollover for the current user, for today. Safe to call twice. */
    public int rolloverToday() {
        return rolloverForUser(currentUserId(), LocalDate.now());
    }
}
