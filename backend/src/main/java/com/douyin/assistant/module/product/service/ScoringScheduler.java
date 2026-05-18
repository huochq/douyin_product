package com.douyin.assistant.module.product.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@EnableScheduling
@RequiredArgsConstructor
public class ScoringScheduler {

    private final ScoringService scoringService;

    @Scheduled(cron = "0 30 */6 * * ?")
    public void scheduledScoring() {
        log.info("Scheduled scoring calculation triggered");
        scoringService.calculateAll();
    }
}
