package com.yash.dailytasks;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class DailyTaskManagerApplication {
    public static void main(String[] args) {
        SpringApplication.run(DailyTaskManagerApplication.class, args);
    }
}
