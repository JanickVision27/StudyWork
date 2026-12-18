package com.studywork;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

/**
 * StudyWork — AI-Powered Student and Teacher Assignment Management Platform.
 *
 * <p>Entry point of the Spring Boot application.</p>
 *
 * <p>Architecture: Controller → Service → Repository → Database. Public registration
 * supports {@code STUDENT} and {@code TEACHER}; a configuration-provisioned
 * {@code ADMIN} manages account approval. The API surface uses DTOs only — JPA
 * entities are never exposed.</p>
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class StudyWorkApplication {

    public static void main(String[] args) {
        // Assumption (documented): the whole application operates in UTC — timestamps stored
        // and returned by the API are UTC, regardless of the host machine's zone.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(StudyWorkApplication.class, args);
    }
}
