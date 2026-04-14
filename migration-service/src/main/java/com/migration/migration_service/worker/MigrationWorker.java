package com.migration.migration_service.worker;

import com.migration.migration_service.Services.MigrationService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class MigrationWorker {

    private final MigrationService migrationService;

    @Scheduled(fixedDelay = 50000)
    public void poll() {
        log.info("Worker polling for PENDING tasks...");
        migrationService.processPendingTasks();
    }
}