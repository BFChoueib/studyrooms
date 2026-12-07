package com.studyrooms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Entry point of the StudyRooms backend.
 *
 * @SpringBootApplication enables component scanning (all packages under com.studyrooms),
 * auto-configuration (Tomcat, JPA, Flyway, ...) and configuration properties.
 */
@SpringBootApplication
public class StudyRoomsApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudyRoomsApplication.class, args);
    }
}
