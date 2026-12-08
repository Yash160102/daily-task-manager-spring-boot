package com.yash.dailytasks.controller;

import com.yash.dailytasks.dto.Dtos.*;
import com.yash.dailytasks.entity.TaskStatus;
import com.yash.dailytasks.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {
    private final TaskService service;

    public TaskController(TaskService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<TaskResponse> create(@Valid @RequestBody TaskRequest req) {
        return ResponseEntity.ok(service.create(req));
    }

    @GetMapping("/day")
    public DayResponse getDay(@RequestParam("date") String date) {
        return service.getDay(LocalDate.parse(date));
    }

    @GetMapping("/today")
    public DayResponse getToday() {
        return service.getDay(LocalDate.now());
    }

    @GetMapping("/week")
    public WeekSummaryResponse getWeek(@RequestParam(value = "end", required = false) String end) {
        return service.getWeekSummary(end == null ? LocalDate.now() : LocalDate.parse(end));
    }

    @GetMapping("/search")
    public List<TaskResponse> search(@RequestParam(value = "q", required = false) String q,
                                     @RequestParam(value = "status", required = false) String status) {
        return service.search(q, status);
    }

    @GetMapping("/overdue")
    public List<TaskResponse> overdue() { return service.getOverdue(); }

    @GetMapping("/{id}")
    public TaskResponse get(@PathVariable("id") Long id) {
        return service.toResponse(service.ownedTask(id));
    }

    @PutMapping("/{id}")
    public TaskResponse update(@PathVariable("id") Long id, @Valid @RequestBody TaskRequest req) {
        return service.update(id, req);
    }

    @PatchMapping("/{id}/status")
    public TaskResponse updateStatus(@PathVariable("id") Long id, @RequestBody Map<String, String> body) {
        return service.updateStatus(id, TaskStatus.valueOf(body.get("status").toUpperCase()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, String>> delete(@PathVariable("id") Long id) {
        service.delete(id);
        return ResponseEntity.ok(Map.of("message", "Task deleted"));
    }

    @PostMapping("/{id}/subtasks")
    public TaskResponse addSubTask(@PathVariable("id") Long taskId, @Valid @RequestBody SubTaskRequest req) {
        return service.addSubTask(taskId, req);
    }

    @PatchMapping("/{id}/subtasks/{subId}/toggle")
    public TaskResponse toggleSubTask(@PathVariable("id") Long taskId, @PathVariable("subId") Long subId) {
        return service.toggleSubTask(taskId, subId);
    }

    @DeleteMapping("/{id}/subtasks/{subId}")
    public TaskResponse deleteSubTask(@PathVariable("id") Long taskId, @PathVariable("subId") Long subId) {
        return service.deleteSubTask(taskId, subId);
    }

    @PostMapping("/{id}/reschedule")
    public TaskResponse reschedule(@PathVariable("id") Long id, @Valid @RequestBody RescheduleRequest req) {
        return service.reschedule(id, req);
    }

    /** Manual daily rollover: carry unfinished tasks to today + clone recurring tasks. Idempotent. */
    @PostMapping("/rollover")
    public Map<String, Object> rollover() {
        int n = service.rolloverToday();
        return Map.of("carriedOrCloned", n, "date", LocalDate.now().toString());
    }
}
