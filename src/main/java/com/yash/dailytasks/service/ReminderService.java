package com.yash.dailytasks.service;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.entity.*;
import com.yash.dailytasks.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.util.List;

/**
 * Reminders, Email only.
 *
 * How it works for a deployed web app (the user closes the site after adding
 * a task, so the frontend cannot remind them): the server runs a scheduled
 * check every 5 minutes. For each task whose reminder time has arrived and
 * whose reminder has not been sent yet, it sends an email and marks
 * reminder_sent_at, so it never fires twice.
 *
 * Email needs SMTP env vars (SPRING_MAIL_*). Without them, dispatch is
 * logged as NOT_CONFIGURED and no mail is sent.
 */
@Service
public class ReminderService {
    private static final Logger log = LoggerFactory.getLogger(ReminderService.class);

    private final TaskRepository tasks;
    private final ReminderSettingsRepository settingsRepo;
    private final ReminderLogRepository logRepo;
    private final UserRepository users;
    private final JavaMailSender mailSender; // may be null if mail starter is not configured
    private final String mailFrom;

    public ReminderService(TaskRepository tasks, ReminderSettingsRepository settingsRepo,
                           ReminderLogRepository logRepo, UserRepository users,
                           @Value("${spring.mail.username:}") String mailFrom,
                           org.springframework.beans.factory.ObjectProvider<JavaMailSender> mailSenderProvider) {
        this.tasks = tasks; this.settingsRepo = settingsRepo; this.logRepo = logRepo;
        this.users = users;
        this.mailFrom = mailFrom;
        this.mailSender = mailSenderProvider.getIfAvailable();
    }

    public ReminderSettingsResponse getSettings(Long userId) {
        var s = settingsRepo.findByUserId(userId).orElse(null);
        return new ReminderSettingsResponse(s == null ? null : s.getEmail(),
                s != null && s.isEmailEnabled());
    }

    @Transactional
    public ReminderSettingsResponse saveSettings(Long userId, ReminderSettingsRequest req) {
        var s = settingsRepo.findByUserId(userId).orElseGet(() -> {
            ReminderSettings n = new ReminderSettings();
            n.setUser(users.findById(userId).orElseThrow());
            return n;
        });
        if (req.email() != null) s.setEmail(req.email());
        if (req.emailEnabled() != null) s.setEmailEnabled(req.emailEnabled());
        settingsRepo.save(s);
        return getSettings(userId);
    }

    public List<ReminderLogResponse> recentLog(Long userId) {
        return logRepo.findByUserIdOrderByCreatedAtDesc(userId).stream().limit(50)
                .map(l -> new ReminderLogResponse(l.getId(), l.getTask() == null ? null : l.getTask().getId(),
                        l.getChannel(), l.getStatus(), l.getDetail(), l.getCreatedAt().toString()))
                .toList();
    }

    private void logDispatch(User user, Task task, String channel, String status, String detail) {
        ReminderLog l = new ReminderLog();
        l.setUser(user); l.setTask(task); l.setChannel(channel); l.setStatus(status); l.setDetail(detail);
        logRepo.save(l);
    }

    /** One check run: returns how many tasks were due. Called by the scheduler and by tests. */
    @Transactional
    public int checkReminders() {
        int due = 0;
        LocalDate today = LocalDate.now();
        LocalTime now = LocalTime.now();
        for (User user : users.findAll()) {
            List<Task> candidates = tasks.findReminderCandidates(user.getId(),
                    List.of(TaskStatus.COMPLETED, TaskStatus.CANCELLED), today);
            for (Task t : candidates) {
                if (t.getDueTime() == null) continue;
                LocalTime reminderTime = t.getDueTime().minusMinutes(t.getReminderLeadMinutes());
                if (now.isBefore(reminderTime)) continue;
                due++;
                dispatch(user, t);
                t.setReminderSentAt(LocalDateTime.now());
                tasks.save(t);
            }
        }
        return due;
    }

    private void dispatch(User user, Task task) {
        String text = "Reminder: " + task.getTitle()
                + (task.getDueTime() == null ? "" : " is due at " + task.getDueTime());
        // --- Email ---
        var settings = settingsRepo.findByUserId(user.getId()).orElse(null);
        if (settings != null && settings.isEmailEnabled() && settings.getEmail() != null && !settings.getEmail().isBlank()) {
            if (mailSender == null) {
                logDispatch(user, task, "EMAIL", "NOT_CONFIGURED", "No mail sender configured (set SPRING_MAIL_* env vars)");
            } else {
                try {
                    SimpleMailMessage msg = new SimpleMailMessage();
                    msg.setTo(settings.getEmail());
                    msg.setSubject("Task reminder: " + task.getTitle());
                    msg.setText(text + "\n\nOpen Daily Task Manager to start it, snooze it, or move it.");
                    if (mailFrom != null && !mailFrom.isBlank()) msg.setFrom(mailFrom);
                    mailSender.send(msg);
                    logDispatch(user, task, "EMAIL", "SENT", "Sent to " + settings.getEmail());
                } catch (Exception e) {
                    logDispatch(user, task, "EMAIL", "FAILED", e.getMessage());
                    log.warn("Email reminder failed for task {}: {}", task.getId(), e.getMessage());
                }
            }
        }
    }

    @Scheduled(fixedRate = 300_000) // every 5 minutes
    public void scheduledReminderCheck() {
        try { checkReminders(); } catch (Exception e) { log.warn("Reminder check failed: {}", e.getMessage()); }
    }
}
