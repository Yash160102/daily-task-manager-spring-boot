package com.yash.dailytasks.service;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.entity.*;
import com.yash.dailytasks.exception.ApiExceptions.*;
import com.yash.dailytasks.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.util.*;

@Service
public class TrackerService {
    private final TrackerRepository trackers;
    private final TrackerEntryRepository entries;
    private final TaskService taskService;

    /** The prototype's example 14-day tracker, pre-filled in the form. */
    public static final String EXAMPLE_TITLE = "Your 14-day progress tracker";
    public static final String EXAMPLE_ITEMS = String.join("\n",
            "Slept 7–9 hours",
            "Got outdoor daylight",
            "Completed my walk",
            "Took movement breaks",
            "Ate regular balanced meals",
            "Practised gaming or coordination for 10 minutes");

    public TrackerService(TrackerRepository trackers, TrackerEntryRepository entries, TaskService taskService) {
        this.trackers = trackers; this.entries = entries; this.taskService = taskService;
    }

    public Tracker ownedTracker(Long id) {
        return trackers.findByIdAndUserId(id, taskService.currentUserId())
                .orElseThrow(() -> new NotFound("Tracker not found"));
    }

    @Transactional
    public TrackerResponse create(TrackerRequest req) {
        Tracker t = new Tracker();
        t.setUser(taskService.currentUser());
        t.setTitle(req.title());
        t.setDescription(req.description());
        t.setTotalDays(req.totalDays() == null ? 14 : req.totalDays());
        t.setStartDate(req.startDate());
        t.setItems(req.items());
        return toResponse(trackers.save(t));
    }

    public List<TrackerResponse> list() {
        return trackers.findByUserIdOrderByCreatedAtDesc(taskService.currentUserId())
                .stream().map(this::toResponse).toList();
    }

    public TrackerResponse get(Long id) { return toResponse(ownedTracker(id)); }

    @Transactional
    public void delete(Long id) { trackers.delete(ownedTracker(id)); }

    @Transactional
    public TrackerResponse setEntry(Long trackerId, int day, int itemIndex, boolean done) {
        Tracker t = ownedTracker(trackerId);
        if (day < 1 || day > t.getTotalDays()) throw new BadRequest("Day out of range");
        if (itemIndex < 0 || itemIndex >= t.itemList().size()) throw new BadRequest("Item out of range");
        TrackerEntry e = entries.findByTrackerIdAndDayNumberAndItemIndex(trackerId, day, itemIndex)
                .orElseGet(() -> {
                    TrackerEntry n = new TrackerEntry();
                    n.setTracker(t); n.setDayNumber(day); n.setItemIndex(itemIndex);
                    return n;
                });
        e.setDone(done);
        entries.save(e);
        return toResponse(t);
    }

    public TrackerResponse toResponse(Tracker t) {
        List<String> items = t.itemList();
        List<TrackerEntry> all = entries.findByTrackerId(t.getId());
        Map<String, Boolean> doneMap = new HashMap<>();
        for (TrackerEntry e : all) doneMap.put(e.getDayNumber() + ":" + e.getItemIndex(), e.isDone());
        List<TrackerDayResponse> days = new ArrayList<>();
        int totalDone = 0;
        for (int d = 1; d <= t.getTotalDays(); d++) {
            List<Boolean> done = new ArrayList<>();
            for (int i = 0; i < items.size(); i++) {
                boolean v = doneMap.getOrDefault(d + ":" + i, false);
                done.add(v);
                if (v) totalDone++;
            }
            int dc = (int) done.stream().filter(b -> b).count();
            days.add(new TrackerDayResponse(d, t.getStartDate().plusDays(d - 1), items, done, dc, items.size()));
        }
        return new TrackerResponse(t.getId(), t.getTitle(), t.getDescription(), t.getTotalDays(),
                t.getStartDate(), items, days, totalDone, t.getTotalDays() * items.size());
    }
}
