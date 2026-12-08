package com.yash.dailytasks.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * One daily task. Every row belongs to exactly one user (owner) — the
 * owner is always taken from the JWT, never from the request body.
 */
@Entity
@Table(name = "tasks")
public class Task {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String title;
    @Column(length = 2000)
    private String notes;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TaskStatus status = TaskStatus.TODO;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Priority priority = Priority.MEDIUM;
    private String category = "General";
    @Column(nullable = false)
    private LocalDate date;                 // the day this task belongs to
    private LocalTime dueTime;              // null = no due time
    private Integer estimateMinutes;
    private boolean recurring = false;      // daily recurring task
    /** Reminder lead time in minutes before dueTime: -1 = off, 0 = at due time, else 15/30/60. Default 30. */
    private int reminderLeadMinutes = 30;
    /** The date the task was originally due, kept when it is carried forward. */
    private LocalDate originalDueDate;
    private LocalDateTime reminderSentAt;
    private LocalDateTime createdAt = LocalDateTime.now();
    private LocalDateTime updatedAt = LocalDateTime.now();

    @OneToMany(mappedBy = "task", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SubTask> subTasks = new ArrayList<>();

    public boolean isOverdue(LocalDate today) {
        if (status == TaskStatus.COMPLETED || status == TaskStatus.CANCELLED) return false;
        if (date == null) return false;
        // A carried-forward task keeps its original due date: it is still overdue
        // even though its working date is today.
        if (originalDueDate != null && originalDueDate.isBefore(today)) return true;
        if (date.isBefore(today)) return true;
        return date.equals(today) && dueTime != null && dueTime.isBefore(LocalTime.now());
    }

    // getters / setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getNotes() { return notes; }
    public void setNotes(String notes) { this.notes = notes; }
    public TaskStatus getStatus() { return status; }
    public void setStatus(TaskStatus status) { this.status = status; }
    public Priority getPriority() { return priority; }
    public void setPriority(Priority priority) { this.priority = priority; }
    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category; }
    public LocalDate getDate() { return date; }
    public void setDate(LocalDate date) { this.date = date; }
    public LocalTime getDueTime() { return dueTime; }
    public void setDueTime(LocalTime dueTime) { this.dueTime = dueTime; }
    public Integer getEstimateMinutes() { return estimateMinutes; }
    public void setEstimateMinutes(Integer estimateMinutes) { this.estimateMinutes = estimateMinutes; }
    public boolean isRecurring() { return recurring; }
    public void setRecurring(boolean recurring) { this.recurring = recurring; }
    public int getReminderLeadMinutes() { return reminderLeadMinutes; }
    public void setReminderLeadMinutes(int reminderLeadMinutes) { this.reminderLeadMinutes = reminderLeadMinutes; }
    public LocalDate getOriginalDueDate() { return originalDueDate; }
    public void setOriginalDueDate(LocalDate originalDueDate) { this.originalDueDate = originalDueDate; }
    public LocalDateTime getReminderSentAt() { return reminderSentAt; }
    public void setReminderSentAt(LocalDateTime reminderSentAt) { this.reminderSentAt = reminderSentAt; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
    public List<SubTask> getSubTasks() { return subTasks; }
    public void setSubTasks(List<SubTask> subTasks) { this.subTasks = subTasks; }
}
