package com.migration.discovery.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class VmDiscoveryDto {

    private String id;
    private String name;
    private Integer cpu;
    private Integer memory;
    private Double disk;
    private String os;
    private String status;
    private double cpuUsagePercent;
    private double memoryUsagePercent;
    private String networkName;
}