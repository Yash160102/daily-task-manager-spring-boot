package com.yash.dailytasks.repository;

import com.yash.dailytasks.entity.ReminderLog;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface ReminderLogRepository extends JpaRepository<ReminderLog, Long> {
    List<ReminderLog> findByUserIdOrderByCreatedAtDesc(Long userId);
    // Needed before deleting a task: reminder_log.task_id is a foreign key
    // with no cascade, so a task with any reminder log row could not be deleted.
    void deleteByTaskId(Long taskId);
}
