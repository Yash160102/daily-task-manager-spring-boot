package com.yash.dailytasks.repository;

import com.yash.dailytasks.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<Task, Long> {
    // Every query is scoped by user — this is the per-user isolation.
    List<Task> findByUserIdAndDateOrderByDueTimeAscCreatedAtAsc(Long userId, LocalDate date);
    List<Task> findByUserIdAndDateBetweenOrderByDateAscDueTimeAsc(Long userId, LocalDate from, LocalDate to);
    Optional<Task> findByIdAndUserId(Long id, Long userId);
    List<Task> findByUserIdAndStatusNotInAndDateBefore(Long userId, List<TaskStatus> excluded, LocalDate before);
    List<Task> findByUserIdAndRecurringTrue(Long userId);
    @Query("select t from Task t where t.user.id = :userId and t.status not in :excluded " +
           "and t.dueTime is not null and t.reminderSentAt is null and t.reminderLeadMinutes >= 0 " +
           "and t.date = :today")
    List<Task> findReminderCandidates(@Param("userId") Long userId,
                                      @Param("excluded") List<TaskStatus> excluded,
                                      @Param("today") LocalDate today);
    @Query("select t from Task t where t.user.id = :userId and lower(t.title) like lower(concat('%', :q, '%')) order by t.date desc")
    List<Task> searchByTitle(@Param("userId") Long userId, @Param("q") String q);
    long countByUserIdAndDateAndStatus(Long userId, LocalDate date, TaskStatus status);
}
