package com.transport.scheduler;

import com.transport.config.AppProperties;
import com.transport.repository.LocationHistoryRepository;
import com.transport.repository.RefreshSessionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Component
@RequiredArgsConstructor
@Slf4j
public class DataRetentionScheduler {

    private final LocationHistoryRepository locationHistoryRepository;
    private final RefreshSessionRepository refreshSessionRepository;
    private final AppProperties appProperties;

    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void cleanupOldRecords() {
        int retentionDays = Math.max(1, appProperties.getTracking().getHistoryRetentionDays());
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        int deletedLocations = locationHistoryRepository.deleteByRecordedAtBefore(cutoff);
        int deletedSessions = refreshSessionRepository.deleteExpiredOrRevokedBefore(cutoff);
        log.info("Data retention cleanup removed {} GPS history rows and {} expired/revoked refresh sessions",
                deletedLocations, deletedSessions);
    }
}
