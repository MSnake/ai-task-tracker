package com.tgu.tasktracker;

import com.tgu.tasktracker.config.properties.AppProperties;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

/**
 * Точка входа приложения «Трекер задач для ИИ-агентов».
 */
@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class TaskTrackerApplication {

    public static void main(String[] args) {
        SpringApplication.run(TaskTrackerApplication.class, args);
    }
}
