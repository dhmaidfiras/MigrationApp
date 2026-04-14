package com.migration.migrationrequest.Services;

import com.migration.migrationrequest.DTO.CreateJobRequest;
import com.migration.migrationrequest.DTO.JobDTO;
import com.migration.migrationrequest.DTO.VmRequest;
import com.migration.migrationrequest.Repositories.JobRepository;
import com.migration.migrationrequest.Repositories.TaskLogRepository;
import com.migration.migrationrequest.Repositories.TaskRepository;
import com.migration.migrationrequest.entities.*;
import jakarta.persistence.EntityNotFoundException;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class OrchestratorService {

    private final JobRepository jobRepository;
    private final TaskRepository taskRepository;
    private final TaskLogRepository taskLogRepository;

    /**
     * Entry point — called by JobController.
     * Creates the Job + all Tasks in a single transaction.
     */
    public JobDTO createJob(CreateJobRequest request) {
        // 1. Build and persist the Job
        Job job = new Job();
        job.setName(request.jobName());
        job.setStatus(JobStatus.PENDING);
        job.setTotalTasks(request.vms().size());
        jobRepository.save(job);

        log.info("Job created: id={} name={} totalTasks={}",
                job.getId(), job.getName(), job.getTotalTasks());

        // 2. Split the job into one Task per VM
        splitJobIntoTasks(job, request.vms());

        return toDTO(job);
    }

    /**
     * Creates one Task per VM and persists them all at once.
     */
    private void splitJobIntoTasks(Job job, List<VmRequest> vms) {
        List<Task> tasks = vms.stream().map(vm -> {
            Task task = new Task();
            task.setJob(job);
            task.setVmId(vm.vmId());
            task.setVmName(vm.vmName());
            task.setSourceHost(vm.sourceHost());
            task.setTargetHost(vm.targetHost());
            task.setStatus(TaskStatus.PENDING);
            return task;
        }).toList();

        taskRepository.saveAll(tasks);

        // log each task creation
        tasks.forEach(t -> appendLog(
                t.getId(), job.getId(), t.getVmName(),
                TaskStatus.PENDING, "Task created — waiting to be processed"
        ));

        log.info("Split job {} into {} tasks", job.getId(), tasks.size());
    }

    /**
     * Called by MigrationWorker after each task finishes.
     * Recalculates job counters and flips status if complete.
     */
    public void updateJobStatus(UUID jobId) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job not found: " + jobId));

        long done   = taskRepository.countByJobAndStatus(job, TaskStatus.DONE);
        long failed = taskRepository.countByJobAndStatus(job, TaskStatus.FAILED);

        job.setCompletedTasks((int) done);
        job.setFailedTasks((int) failed);

        if (job.isCompleted()) {
            job.setStatus(failed > 0 ? JobStatus.FAILED : JobStatus.DONE);
        } else {
            job.setStatus(JobStatus.IN_PROGRESS);
        }

        jobRepository.save(job);
        log.info("Job {} status updated → {} (progress: {}%)",
                jobId, job.getStatus(), job.calculateProgress());
    }

    @Transactional()
    public JobDTO getJobProgress(UUID jobId) {
        Job job = jobRepository.findById(jobId)
                .orElseThrow(() -> new EntityNotFoundException("Job not found: " + jobId));
        return toDTO(job);
    }

    // ── helpers ──────────────────────────────────────────

    private void appendLog(UUID taskId, UUID jobId, String vmName,
                           TaskStatus status, String message) {
        TaskLog log = new TaskLog();
        log.setTaskId(taskId);
        log.setJobId(jobId);
        log.setVmName(vmName);
        log.setStatusSnapshot(status);
        log.setMessage(message);
        taskLogRepository.save(log);
    }

    private JobDTO toDTO(Job job) {
        return new JobDTO(
                job.getId(),
                job.getName(),
                job.getStatus(),
                job.getTotalTasks(),
                job.getCompletedTasks(),
                job.getFailedTasks(),
                job.calculateProgress(),
                job.getCreatedAt(),
                job.getUpdatedAt()
        );
    }
}
