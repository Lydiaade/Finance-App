package com.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(StartingSegmentsSeeder.class);

    // Starting segments are a convenience, so a failure here is logged rather than stopping the app.
    @Override
    public void run(ApplicationArguments args) {
        try {
            segmentService.ensureStartingSegments();
        } catch (RuntimeException e) {
            log.error("Couldn't create the starting segments", e);
        }
        try {
            segmentService.assignMissingRoles();
        } catch (RuntimeException e) {
            log.error("Couldn't give existing segments a role", e);
        }
    }
}
