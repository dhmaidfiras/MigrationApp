package com.migration.migrationrequest.Repositories;

import com.migration.migrationrequest.entities.TaskLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface TaskLogRepository extends JpaRepository<TaskLog, UUID> {
    List<TaskLog> findByTaskIdOrderByCreatedAtAsc(UUID taskId);
    List<TaskLog> findByJobIdOrderByCreatedAtAsc(UUID jobId);
}
