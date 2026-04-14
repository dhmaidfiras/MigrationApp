package com.migration.migrationrequest.Repositories;

import com.migration.migrationrequest.entities.Job;
import com.migration.migrationrequest.entities.Task;
import com.migration.migrationrequest.entities.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.awt.print.Pageable;
import java.util.List;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {

    List<Task> findByJob(Job job);

    List<Task> findByStatus(TaskStatus status);
    @Query("SELECT t FROM Task t WHERE t.status = :status ORDER BY t.createdAt ASC")
    List<Task> findPendingBatch(
            @Param("status") TaskStatus status,
            Pageable pageable
    );

    long countByJobAndStatus(Job job, TaskStatus status);
}
