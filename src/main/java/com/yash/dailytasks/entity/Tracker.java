package com.yash.dailytasks.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A multi-day progress tracker: one daily checklist repeated over N days
 * (e.g. the 14-day tracker with 6 items a day). Kept separate from daily
 * tasks and daily stats. The checklist items are stored as plain text,
 * one per line; per-day ticks live in TrackerEntry.
 */
@Entity
@Table(name = "trackers")
public class Tracker {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String title;
    private String description;
    @Column(nullable = false)
    private int totalDays = 14;
    @Column(nullable = false)
    private LocalDate startDate;
    /** Checklist items, one per line. */
    @Column(length = 4000)
    private String items;
    private LocalDateTime createdAt = LocalDateTime.now();

    @OneToMany(mappedBy = "tracker", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<TrackerEntry> entries = new ArrayList<>();

    public List<String> itemList() {
        if (items == null || items.isBlank()) return List.of();
        return List.of(items.split("\\r?\\n"));
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public int getTotalDays() { return totalDays; }
    public void setTotalDays(int totalDays) { this.totalDays = totalDays; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public String getItems() { return items; }
    public void setItems(String items) { this.items = items; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public List<TrackerEntry> getEntries() { return entries; }
    public void setEntries(List<TrackerEntry> entries) { this.entries = entries; }
}
