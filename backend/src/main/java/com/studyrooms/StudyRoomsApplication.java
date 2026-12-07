package com.studyrooms;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;

/**
 * Entry point of the StudyRooms backend.
 *
 * @SpringBootApplication enables component scanning (all packages under com.studyrooms),
 * auto-configuration (Tomcat, JPA, Flyway, ...) and configuration properties.
 * @ConfigurationPropertiesScan registers classes like JwtProperties.
 */
@SpringBootApplication
@ConfigurationPropertiesScan
public class StudyRoomsApplication {

    public static void main(String[] args) {
        SpringApplication.run(StudyRoomsApplication.class, args);
    }
}
