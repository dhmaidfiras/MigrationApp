package com.migration.migrationrequest.DTO;

public record VmRequest(
        String vmId,
        String vmName,
        String sourceHost,
        String targetHost
) {}
