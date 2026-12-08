package com.yash.dailytasks.dto;

import com.yash.dailytasks.entity.Priority;
import com.yash.dailytasks.entity.TaskStatus;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public class Dtos {
    public record RegisterRequest(@NotBlank String name, @Email @NotBlank String email,
                                  @Size(min = 6, message = "Password must be at least 6 characters") String password) {}
    public record LoginRequest(@Email @NotBlank String email, @NotBlank String password) {}
    public record AuthResponse(String token, String email, String name) {}

    public record TaskRequest(
            @NotBlank String title,
            String notes,
            TaskStatus status,
            Priority priority,
            String category,
            @NotNull LocalDate date,
            LocalTime dueTime,
            Integer estimateMinutes,
            Boolean recurring,
            Integer reminderLeadMinutes) {}

    public record SubTaskRequest(@NotBlank String title) {}

    public record SubTaskResponse(Long id, String title, boolean done) {}
    public record TaskResponse(Long id, String title, String notes, TaskStatus status, Priority priority,
                               String category, LocalDate date, LocalTime dueTime, Integer estimateMinutes,
                               boolean recurring, int reminderLeadMinutes, LocalDate originalDueDate,
                               boolean overdue, String overdueLabel, boolean needsReview,
                               List<SubTaskResponse> subTasks, int subTasksDone, int subTasksTotal) {}

    public record DayResponse(LocalDate date, List<TaskResponse> tasks, List<TaskResponse> overdue,
                              int total, int completed, int todayCompleted, int todayTotal,
                              int overdueCount, int missedYesterday,
                              List<TrackerDayItemResponse> trackerItems) {}
    // One tracker checklist item as it appears on a My Day date: only the
    // items whose tracker day falls on that date are included.
    public record TrackerDayItemResponse(Long trackerId, String trackerTitle, int day,
                                         int itemIndex, String item, boolean done) {}

    public record WeekDaySummary(LocalDate date, int total, int completed) {}
    public record WeekSummaryResponse(List<WeekDaySummary> days, int total, int completed) {}

    public record TrackerRequest(@NotBlank String title, String description,
                                 @Min(1) @Max(365) Integer totalDays,
                                 @NotNull LocalDate startDate,
                                 @NotBlank String items) {}
    // items: newline-separated checklist items, e.g. the 14-day example's 6 items.
    public record TrackerDayResponse(int day, LocalDate date, List<String> items, List<Boolean> done,
                                     int doneCount, int total) {}
    public record TrackerResponse(Long id, String title, String description, int totalDays,
                                  LocalDate startDate, List<String> items,
                                  List<TrackerDayResponse> days, int totalDone, int totalPossible) {}

    public record ReminderSettingsRequest(String email, Boolean emailEnabled) {}
    public record ReminderSettingsResponse(String email, boolean emailEnabled) {}
    public record ReminderLogResponse(Long id, Long taskId, String channel, String status, String detail,
                                      String createdAt) {}

    public record RescheduleRequest(@NotBlank String action, LocalDate date) {}
    // action: do_today | tomorrow | pick_date | done_late | drop | still_relevant
}
