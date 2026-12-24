package com.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "finance.starting-segments.enabled", havingValue = "true", matchIfMissing = true)
public class StartingSegmentsSeeder implements ApplicationRunner {

    @Autowired
    private SegmentService segmentService;

    @Override
    public void run(ApplicationArguments args) {
        segmentService.ensureStartingSegments();
    }
}
