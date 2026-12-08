package com.yash.dailytasks.controller;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.service.TrackerService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/trackers")
public class TrackerController {
    private final TrackerService service;

    public TrackerController(TrackerService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<TrackerResponse> create(@Valid @RequestBody TrackerRequest req) {
        return ResponseEntity.ok(service.create(req));
    }

    /** The prototype's example tracker, pre-filled in the frontend form. */
    @GetMapping("/example")
    public Map<String, String> example() {
        return Map.of("title", TrackerService.EXAMPLE_TITLE, "items", TrackerService.EXAMPLE_ITEMS);
    }

    @GetMapping
    public List<TrackerResponse> list() { return service.list(); }

    @GetMapping("/{id}")
    public TrackerResponse get(@PathVariable("id") Long id) { return service.get(id); }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.ok(Map.of("message", "Tracker deleted"));
    }

    @PatchMapping("/{id}/days/{day}/items/{itemIndex}")
    public TrackerResponse setEntry(@PathVariable("id") Long id,
                                    @PathVariable("day") int day,
                                    @PathVariable("itemIndex") int itemIndex,
                                    @RequestBody Map<String, Boolean> body) {
        return service.setEntry(id, day, itemIndex, Boolean.TRUE.equals(body.get("done")));
    }
}
