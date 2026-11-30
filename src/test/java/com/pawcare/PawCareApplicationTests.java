package com.pawcare;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class PawCareApplicationTests {

    @Test
    void contextLoads() {
        // Verifies Spring Boot application context initializes cleanly
    }
}
