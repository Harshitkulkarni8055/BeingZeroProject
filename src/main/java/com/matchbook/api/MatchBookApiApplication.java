package com.matchbook.api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.matchbook")
public class MatchBookApiApplication {

    public static void main(String[] args) {
        SpringApplication.run(MatchBookApiApplication.class, args);
    }
}