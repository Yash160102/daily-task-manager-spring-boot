package com.yash.dailytasks.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "tracker_entries",
        uniqueConstraints = @UniqueConstraint(columnNames = {"tracker_id", "day_number", "item_index"}))
public class TrackerEntry {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "tracker_id", nullable = false)
    private Tracker tracker;

    @Column(nullable = false)
    private int dayNumber;   // 1-based
    @Column(nullable = false)
    private int itemIndex;   // 0-based index into the tracker's item list
    private boolean done = false;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Tracker getTracker() { return tracker; }
    public void setTracker(Tracker tracker) { this.tracker = tracker; }
    public int getDayNumber() { return dayNumber; }
    public void setDayNumber(int dayNumber) { this.dayNumber = dayNumber; }
    public int getItemIndex() { return itemIndex; }
    public void setItemIndex(int itemIndex) { this.itemIndex = itemIndex; }
    public boolean isDone() { return done; }
    public void setDone(boolean done) { this.done = done; }
}
