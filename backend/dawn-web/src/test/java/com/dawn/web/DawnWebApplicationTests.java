package com.dawn.web;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

// Boots the whole app: needs MySQL, Redis and RabbitMQ. Run with `mvnw test -Pintegration`.
@Tag("integration")
@SpringBootTest
class DawnWebApplicationTests {

    @Test
    void contextLoads() {
    }

}
