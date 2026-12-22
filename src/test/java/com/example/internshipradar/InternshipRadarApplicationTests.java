package com.example.internshipradar;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "RUN_SPRING_CONTEXT_TESTS", matches = "true")
class InternshipRadarApplicationTests {

    @Test
    void contextLoads() {
    }

}
