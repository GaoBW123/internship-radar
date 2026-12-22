package com.example.internshipradar;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@MapperScan("com.example.internshipradar.mapper")
public class InternshipRadarApplication {

    public static void main(String[] args) {
        SpringApplication.run(InternshipRadarApplication.class, args);
    }

}
