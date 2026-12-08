package com.yash.dailytasks.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// Tests override ONLY the datasource via properties here. Do NOT add a
// src/test/resources/application.properties with just the datasource keys:
// Spring Boot loads only one application.properties, so a partial test file
// would shadow the main one and hide app.jwt.secret etc., failing startup.
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
@Transactional
class DailyTaskManagerIsolationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;

    private String token(String email) throws Exception {
        String body = "{\"name\":\"" + email.split("@")[0] + "\",\"email\":\"" + email + "\",\"password\":\"secret123\"}";
        MvcResult r = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(r.getResponse().getContentAsString()).get("token").asText();
    }

    private String createTask(String token, String title, String date) throws Exception {
        String body = "{\"title\":\"" + title + "\",\"date\":\"" + date + "\",\"priority\":\"MEDIUM\"}";
        MvcResult r = mvc.perform(post("/api/tasks").header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        return mapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
    }

    @Test
    void authRegisterAndLogin() throws Exception {
        String t = token("alice@test.com");
        assertNotNull(t);
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@test.com\",\"password\":\"secret123\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").exists());
        // Wrong password -> 4xx (Spring Security answers 403 for bad credentials)
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"alice@test.com\",\"password\":\"wrong\"}"))
                .andExpect(status().is4xxClientError());
        // No token at all -> 4xx
        mvc.perform(get("/api/tasks/today")).andExpect(status().is4xxClientError());
    }

    @Test
    void taskCrudAndStatus() throws Exception {
        String t = token("bob@test.com");
        String today = LocalDate.now().toString();
        String id = createTask(t, "Study Spring Boot", today);
        mvc.perform(get("/api/tasks/day?date=" + today).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tasks[0].title").value("Study Spring Boot"));
        mvc.perform(patch("/api/tasks/" + id + "/status").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"STARTED\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("STARTED"));
        mvc.perform(delete("/api/tasks/" + id).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + t))
                .andExpect(status().isNotFound());
    }

    @Test
    void subTaskProgress() throws Exception {
        String t = token("carol@test.com");
        String id = createTask(t, "Big project", LocalDate.now().toString());
        for (String s : new String[]{"Step one", "Step two", "Step three", "Step four"}) {
            mvc.perform(post("/api/tasks/" + id + "/subtasks").header("Authorization", "Bearer " + t)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"" + s + "\"}"))
                    .andExpect(status().isOk());
        }
        MvcResult r = mvc.perform(get("/api/tasks/day?date=" + LocalDate.now()).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andReturn();
        JsonNode task = mapper.readTree(r.getResponse().getContentAsString()).get("tasks").get(0);
        assertEquals(4, task.get("subTasksTotal").asInt());
        assertEquals(0, task.get("subTasksDone").asInt());
        long subId = task.get("subTasks").get(0).get("id").asLong();
        mvc.perform(patch("/api/tasks/" + id + "/subtasks/" + subId + "/toggle").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.subTasksDone").value(1));
    }

    @Test
    void trackerDayIndependence() throws Exception {
        String t = token("dave@test.com");
        String body = "{\"title\":\"Your 14-day progress tracker\",\"totalDays\":14,\"startDate\":\"" + LocalDate.now() + "\","
                + "\"items\":\"Slept 7–9 hours\\nGot outdoor daylight\\nCompleted my walk\"}";
        MvcResult r = mvc.perform(post("/api/trackers").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        String trackerId = mapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
        // Tick item 0 on Day 1 only.
        mvc.perform(patch("/api/trackers/" + trackerId + "/days/1/items/0").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].doneCount").value(1))
                .andExpect(jsonPath("$.days[1].doneCount").value(0));
    }

    @Test
    void rolloverIsIdempotent() throws Exception {
        String t = token("erin@test.com");
        String yesterday = LocalDate.now().minusDays(1).toString();
        createTask(t, "Unfinished yesterday", yesterday);
        createTask(t, "Done yesterday", yesterday);
        // Mark the second one completed via the day list.
        MvcResult r = mvc.perform(get("/api/tasks/day?date=" + yesterday).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andReturn();
        JsonNode tasks = mapper.readTree(r.getResponse().getContentAsString()).get("tasks");
        for (JsonNode task : tasks) {
            if (task.get("title").asText().equals("Done yesterday")) {
                mvc.perform(patch("/api/tasks/" + task.get("id").asText() + "/status")
                                .header("Authorization", "Bearer " + t)
                                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                        .andExpect(status().isOk());
            }
        }
        mvc.perform(post("/api/tasks/rollover").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.carriedOrCloned").value(1));
        // Second run must not duplicate anything.
        mvc.perform(post("/api/tasks/rollover").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.carriedOrCloned").value(0));
        mvc.perform(get("/api/tasks/day?date=" + LocalDate.now()).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tasks", hasSize(1)))
                .andExpect(jsonPath("$.tasks[0].title").value("Unfinished yesterday"))
                .andExpect(jsonPath("$.tasks[0].overdue").value(true));
    }

    @Test
    void ownerIsolation() throws Exception {
        String alice = token("alice2@test.com");
        String bob = token("bob2@test.com");
        String id = createTask(alice, "Alice secret task", LocalDate.now().toString());
        // Bob's day list must be empty — he cannot list Alice's tasks.
        mvc.perform(get("/api/tasks/day?date=" + LocalDate.now()).header("Authorization", "Bearer " + bob))
                .andExpect(status().isOk()).andExpect(jsonPath("$.tasks", hasSize(0)));
        // Bob cannot get, update, or delete Alice's task: 404, not 403.
        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
        mvc.perform(patch("/api/tasks/" + id + "/status").header("Authorization", "Bearer " + bob)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"COMPLETED\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/tasks/" + id).header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
        // Alice's task is untouched.
        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + alice))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("TODO"));
        // Same for trackers.
        String body = "{\"title\":\"Alice tracker\",\"totalDays\":7,\"startDate\":\"" + LocalDate.now() + "\",\"items\":\"A\\nB\"}";
        MvcResult r = mvc.perform(post("/api/trackers").header("Authorization", "Bearer " + alice)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        String trackerId = mapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(get("/api/trackers").header("Authorization", "Bearer " + bob))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        mvc.perform(get("/api/trackers/" + trackerId).header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/trackers/" + trackerId).header("Authorization", "Bearer " + bob))
                .andExpect(status().isNotFound());
    }

    @Test
    void overdueAndReschedule() throws Exception {
        String t = token("frank@test.com");
        String id = createTask(t, "Late report", LocalDate.now().minusDays(2).toString());
        mvc.perform(get("/api/tasks/overdue").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].overdueLabel").value("overdue by 2 days"));
        mvc.perform(post("/api/tasks/" + id + "/reschedule").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"action\":\"tomorrow\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.date").value(LocalDate.now().plusDays(1).toString()))
                .andExpect(jsonPath("$.overdue").value(false));
    }

    @Test
    void trackerItemsAppearOnMyDayOnlyOnMatchingDate() throws Exception {
        String t = token("grace@test.com");
        LocalDate today = LocalDate.now();
        String body = "{\"title\":\"Your 14-day progress tracker\",\"totalDays\":14,\"startDate\":\"" + today + "\","
                + "\"items\":\"Slept 7-9 hours\\nGot outdoor daylight\\nCompleted my walk\"}";
        MvcResult r = mvc.perform(post("/api/trackers").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        String trackerId = mapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
        // Day 1 items on today, Day 2 items tomorrow, nothing before the start date
        // and nothing after Day 14 — and they are not counted as tasks.
        mvc.perform(get("/api/tasks/day?date=" + today).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackerItems", hasSize(3)))
                .andExpect(jsonPath("$.trackerItems[0].day").value(1))
                .andExpect(jsonPath("$.trackerItems[0].item").value("Slept 7-9 hours"))
                .andExpect(jsonPath("$.tasks", hasSize(0)))
                .andExpect(jsonPath("$.todayTotal").value(0));
        mvc.perform(get("/api/tasks/day?date=" + today.plusDays(1)).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.trackerItems", hasSize(3)))
                .andExpect(jsonPath("$.trackerItems[0].day").value(2));
        mvc.perform(get("/api/tasks/day?date=" + today.minusDays(1)).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackerItems", hasSize(0)));
        mvc.perform(get("/api/tasks/day?date=" + today.plusDays(14)).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackerItems", hasSize(0)));
        // Ticking Day 1 in My Day ticks the tracker, but not Day 2.
        mvc.perform(patch("/api/trackers/" + trackerId + "/days/1/items/0").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"done\":true}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks/day?date=" + today).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackerItems[0].done").value(true));
        mvc.perform(get("/api/tasks/day?date=" + today.plusDays(1)).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.trackerItems[0].done").value(false));
    }

    @Test
    void deleteTaskWithReminderLog() throws Exception {
        String t = token("heidi@test.com");
        // A task whose reminder has already fired has a reminder_log row
        // pointing at it; deleting it used to fail with a 500 FK violation.
        // Time-independent: due time 1 hour ago (lead 30), so its reminder
        // time is already past at any time of day. A fixed 00:01 due time
        // fails during the day because 00:01 minus 30 min wraps to 23:31.
        LocalTime now = LocalTime.now();
        String dueTime;
        int lead;
        if (now.isAfter(LocalTime.of(2, 0))) {
            dueTime = now.minusHours(1).format(DateTimeFormatter.ofPattern("HH:mm"));
            lead = 30;
        } else {
            dueTime = "00:00";
            lead = 0;
        }
        String body = "{\"title\":\"Reminded task\",\"date\":\"" + LocalDate.now() + "\","
                + "\"dueTime\":\"" + dueTime + "\",\"reminderLeadMinutes\":" + lead + ",\"priority\":\"MEDIUM\"}";
        MvcResult r = mvc.perform(post("/api/tasks").header("Authorization", "Bearer " + t)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk()).andReturn();
        String id = mapper.readTree(r.getResponse().getContentAsString()).get("id").asText();
        mvc.perform(post("/api/reminders/check").header("Authorization", "Bearer " + t))
                .andExpect(status().isOk()).andExpect(jsonPath("$.due").value(1));
        mvc.perform(delete("/api/tasks/" + id).header("Authorization", "Bearer " + t))
                .andExpect(status().isOk());
        mvc.perform(get("/api/tasks/" + id).header("Authorization", "Bearer " + t))
                .andExpect(status().isNotFound());
    }
}
