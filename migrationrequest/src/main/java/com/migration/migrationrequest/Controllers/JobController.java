package com.migration.migrationrequest.Controllers;

import com.migration.migrationrequest.DTO.CreateJobRequest;
import com.migration.migrationrequest.DTO.JobDTO;
import com.migration.migrationrequest.Repositories.JobRepository;
import com.migration.migrationrequest.Repositories.TaskRepository;
import com.migration.migrationrequest.Services.OrchestratorService;
import com.migration.migrationrequest.entities.Job;
import com.migration.migrationrequest.entities.Task;
import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
@Validated
public class JobController {

    private final OrchestratorService orchestratorService;
    private final TaskRepository taskRepository;
    private final JobRepository jobRepository;

    /** POST /jobs — create a job with all its tasks */
    @PostMapping
    public ResponseEntity<JobDTO> createJob(
            @RequestBody @Valid CreateJobRequest request) {
        JobDTO job = orchestratorService.createJob(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(job);
    }

    /** GET /jobs/{id} — get job with live progress */
    @GetMapping("/{id}")
    public ResponseEntity<JobDTO> getJob(@PathVariable UUID id) {
        return ResponseEntity.ok(orchestratorService.getJobProgress(id));
    }

    /** GET /jobs/{id}/tasks — list all tasks for a job */
    @GetMapping("/{id}/tasks")
    public ResponseEntity<List<Task>> getTasks(@PathVariable UUID id) {
        Job job = jobRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Job not found: " + id));
        return ResponseEntity.ok(taskRepository.findByJob(job));
    }
}
