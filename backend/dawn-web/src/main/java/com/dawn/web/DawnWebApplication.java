package com.dawn.web;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.TimeZone;

@SpringBootApplication(scanBasePackages = "com.dawn")
@EntityScan(basePackages = "com.dawn")
@EnableJpaRepositories(basePackages = "com.dawn")
@EnableCaching
@EnableScheduling
@EnableJpaAuditing(dateTimeProviderRef = "auditingDateTimeProvider")
public class DawnWebApplication {

    public static void main(String[] args) {
        // Keep JVM default TZ at UTC to match hibernate.jdbc.time_zone=UTC and MySQL session TZ (+00:00),
        // preventing 1970-01-01 java.sql.Time offset shifts on Windows/non-UTC hosts.
        // Business clocks (ClockConfig) and @Scheduled jobs explicitly use Asia/Ho_Chi_Minh.
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
        SpringApplication.run(DawnWebApplication.class, args);
    }

}