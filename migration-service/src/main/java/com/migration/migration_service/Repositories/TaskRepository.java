package com.migration.migration_service.Repositories;

import com.migration.migration_service.entities.Job;
import com.migration.migration_service.entities.Task;
import com.migration.migration_service.entities.TaskStatus;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;


import java.util.List;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {

    List<Task> findByJob(Job job);

    List<Task> findByStatus(TaskStatus status);

    // used by the worker — grab a batch of PENDING tasks safely
    @Query("SELECT t FROM Task t WHERE t.status = :status ORDER BY t.createdAt ASC")
    List<Task> findPendingBatch(
            @Param("status") TaskStatus status,
            Pageable pageable
    );

    long countByJobAndStatus(Job job, TaskStatus status);


}
