package com.yash.dailytasks.repository;

import com.yash.dailytasks.entity.SubTask;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface SubTaskRepository extends JpaRepository<SubTask, Long> {
    List<SubTask> findByTaskIdOrderByIdAsc(Long taskId);
    Optional<SubTask> findByIdAndTaskId(Long id, Long taskId);
}
