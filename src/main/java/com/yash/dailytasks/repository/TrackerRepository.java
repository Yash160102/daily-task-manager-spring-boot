package com.yash.dailytasks.repository;

import com.yash.dailytasks.entity.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TrackerRepository extends JpaRepository<Tracker, Long> {
    List<Tracker> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<Tracker> findByIdAndUserId(Long id, Long userId);
}
