package com.migration.migration_service.Services;

import com.migration.migration_service.Repositories.TaskLogRepository;
import com.migration.migration_service.entities.Task;
import com.migration.migration_service.entities.TaskLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TaskLogService {

    private final TaskLogRepository taskLogRepository;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void appendLog(Task task, String message) {
        TaskLog entry = new TaskLog();
        entry.setTaskId(task.getId());
        entry.setJobId(task.getJob().getId());
        entry.setVmName(task.getVmName());
        entry.setStatusSnapshot(task.getStatus());
        entry.setMessage(message);
        taskLogRepository.save(entry);
    }
}