package com.yash.dailytasks.controller;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.service.ReminderService;
import com.yash.dailytasks.service.TaskService;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/reminders")
public class ReminderController {
    private final ReminderService reminders;
    private final TaskService taskService;

    public ReminderController(ReminderService reminders, TaskService taskService) {
        this.reminders = reminders; this.taskService = taskService;
    }

    @GetMapping("/settings")
    public ReminderSettingsResponse getSettings() {
        return reminders.getSettings(taskService.currentUserId());
    }

    @PutMapping("/settings")
    public ReminderSettingsResponse saveSettings(@RequestBody ReminderSettingsRequest req) {
        return reminders.saveSettings(taskService.currentUserId(), req);
    }

    @GetMapping("/log")
    public List<ReminderLogResponse> log() {
        return reminders.recentLog(taskService.currentUserId());
    }

    /** Manual reminder check (normally the @Scheduled job runs every 5 min). */
    @PostMapping("/check")
    public Map<String, Object> check() {
        return Map.of("due", reminders.checkReminders());
    }
}
