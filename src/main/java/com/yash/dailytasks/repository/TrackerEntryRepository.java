package com.yash.dailytasks.repository;

import com.yash.dailytasks.entity.TrackerEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface TrackerEntryRepository extends JpaRepository<TrackerEntry, Long> {
    List<TrackerEntry> findByTrackerId(Long trackerId);
    Optional<TrackerEntry> findByTrackerIdAndDayNumberAndItemIndex(Long trackerId, int dayNumber, int itemIndex);
}
