package com.yash.dailytasks.service;

import com.yash.dailytasks.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import java.time.LocalDate;

/** Daily rollover, run automatically after midnight (00:05) for every user.
 *  The same logic is available manually via POST /api/tasks/rollover. */
@Service
public class RolloverScheduler {
    private static final Logger log = LoggerFactory.getLogger(RolloverScheduler.class);
    private final TaskService taskService;
    private final UserRepository users;

    public RolloverScheduler(TaskService taskService, UserRepository users) {
        this.taskService = taskService; this.users = users;
    }

    @Scheduled(cron = "0 5 0 * * *") // 00:05 every day
    public void runDailyRollover() {
        LocalDate today = LocalDate.now();
        for (var user : users.findAll()) {
            try {
                int n = taskService.rolloverForUser(user.getId(), today);
                if (n > 0) log.info("Rollover for user {}: {} task(s) carried/cloned", user.getId(), n);
            } catch (Exception e) {
                log.warn("Rollover failed for user {}: {}", user.getId(), e.getMessage());
            }
        }
    }
}
