package com.matchbook.api.config;

import com.matchbook.engine.MatchingEngine;
import com.matchbook.engine.naive.NaiveMatchingEngine;
import com.matchbook.engine.optimized.OptimizedMatchingEngine;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class EngineConfig {

    @Bean
    public MatchingEngine matchingEngine(
            @Value("${matchbook.engine:optimized}") String engineType) {

        return switch (engineType.toLowerCase()) {
            case "naive" -> new NaiveMatchingEngine();
            case "optimized" -> new OptimizedMatchingEngine();
            default -> throw new IllegalArgumentException(
                    "Unknown engine type: " + engineType
                            + ". Use 'naive' or 'optimized'.");
        };
    }
}