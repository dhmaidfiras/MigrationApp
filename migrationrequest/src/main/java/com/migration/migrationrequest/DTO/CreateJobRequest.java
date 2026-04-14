package com.migration.migrationrequest.DTO;

import java.util.List;

public record CreateJobRequest(
        String jobName,
        List<VmRequest> vms   // one VM = one Task
) {}