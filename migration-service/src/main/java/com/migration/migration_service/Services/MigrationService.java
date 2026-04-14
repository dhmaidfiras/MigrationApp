package com.migration.migration_service.Services;

import com.migration.migration_service.Repositories.JobRepository;
import com.migration.migration_service.Repositories.TaskLogRepository;
import com.migration.migration_service.Repositories.TaskRepository;
import com.migration.migration_service.client.OvfToolService;
import com.migration.migration_service.client.VmwareRestClient;
import com.migration.migration_service.config.MigrationProperties;
import com.migration.migration_service.entities.*;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class MigrationService {

    private final TaskRepository taskRepository;
    private final JobRepository jobRepository;
    private final TaskLogRepository taskLogRepository;
    private final VmwareRestClient vmwareRestClient;
    private final MigrationProperties migrationProperties;
    private final OvfToolService ovfToolService;
    private final TaskLogService taskLogService;

    private static final int MAX_RETRIES = 3;
    private static final int BATCH_SIZE  = 5;

    @Transactional
    public void processPendingTasks() {
        List<Task> pending = taskRepository.findPendingBatch(
                TaskStatus.PENDING, PageRequest.of(0, BATCH_SIZE)
        );
        for (Task task : pending) {
            executeTask(task);
        }
    }

    private void executeTask(Task task) {
        task.setStatus(TaskStatus.PROCESSING);
        taskRepository.save(task);
        taskLogService.appendLog(task, "Migration started");

        try {
            runMigration(task);
            task.setStatus(TaskStatus.DONE);
            taskRepository.save(task);
            taskLogService.appendLog(task, "Migration completed successfully");
        } catch (Exception e) {
            handleFailure(task, e);
        }

        updateJobStatus(task.getJob().getId());
    }

    private void handleFailure(Task task, Exception e) {
        task.setRetryCount(task.getRetryCount() + 1);
        task.setErrorMessage(e.getMessage());

        if (task.canRetry(MAX_RETRIES)) {
            task.setStatus(TaskStatus.PENDING);
            taskLogService.appendLog(task, "Failed — retry " + task.getRetryCount() + "/" + MAX_RETRIES);
        } else {
            task.setStatus(TaskStatus.FAILED);
            taskLogService.appendLog(task, "Permanently failed: " + e.getMessage());
        }
        taskRepository.save(task);
    }

    private void runMigration(Task task) throws Exception {
        log.info("Migrating VM [{}] from {} to {}",
                task.getVmName(), task.getSourceHost(), task.getTargetHost());

        taskLogService.appendLog(task, "Starting OVF export via ovftool...");

        Path ovaFile = ovfToolService.exportVm(
                task.getVmName(),
                task.getSourceHost()
        );

        taskLogService.appendLog(task, "Export complete: " + ovaFile);
    }

    private void updateJobStatus(UUID jobId) {
        Job job = jobRepository.findById(jobId).orElseThrow();
        long done   = taskRepository.countByJobAndStatus(job, TaskStatus.DONE);
        long failed = taskRepository.countByJobAndStatus(job, TaskStatus.FAILED);

        job.setCompletedTasks((int) done);
        job.setFailedTasks((int) failed);
        job.setStatus(job.isCompleted()
                ? (failed > 0 ? JobStatus.FAILED : JobStatus.DONE)
                : JobStatus.IN_PROGRESS);

        jobRepository.save(job);
    }
}