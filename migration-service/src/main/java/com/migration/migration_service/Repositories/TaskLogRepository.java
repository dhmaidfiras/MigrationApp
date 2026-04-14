package com.migration.migration_service.Repositories;

import com.migration.migration_service.entities.TaskLog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TaskLogRepository extends JpaRepository<TaskLog, UUID> {
    List<TaskLog> findByTaskIdOrderByCreatedAtAsc(UUID taskId);
    List<TaskLog> findByJobIdOrderByCreatedAtAsc(UUID jobId);
}
