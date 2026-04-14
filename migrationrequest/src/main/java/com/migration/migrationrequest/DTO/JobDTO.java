package com.migration.migrationrequest.DTO;

import com.migration.migrationrequest.entities.JobStatus;

import java.time.LocalDateTime;
import java.util.UUID;

public record JobDTO(
        UUID   id,
        String name,
        JobStatus status,
        int    totalTasks,
        int    completedTasks,
        int    failedTasks,
        int    progress,          // calculateProgress()
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {}