package com.migration.discovery.service;

import com.migration.discovery.client.VcenterClient;
import com.migration.discovery.dto.VmDiscoveryDto;
import lombok.RequiredArgsConstructor;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class VmService {

    private final VcenterClient client;

    public Flux<VmDiscoveryDto> listVMs() {
        return client.authenticated()
                .flatMapMany(webClient -> webClient.get()
                        .uri(client.getUrl() + "/api/vcenter/vm")
                        .retrieve()
                        .bodyToFlux(new ParameterizedTypeReference<Map<String, Object>>() {}))
                .flatMap(vmSummary -> {
                    String vmId = (String) vmSummary.get("vm");
                    return buildVmDto(vmId);
                });
    }

    public Mono<VmDiscoveryDto> getVm(String id) {
        return buildVmDto(id);
    }

    // ----------------------------------------------------------------
    // Core builder: fetches config + usage metrics in parallel
    // ----------------------------------------------------------------
    private Mono<VmDiscoveryDto> buildVmDto(String vmId) {
        Mono<Map<String, Object>> detailsMono = fetchVmDetails(vmId);
        Mono<VmUsage> usageMono = fetchVmUsage(vmId);

        return Mono.zip(detailsMono, usageMono)
                .map(tuple -> {
                    Map<String, Object> vmDetails = tuple.getT1();
                    VmUsage usage = tuple.getT2();

                    String name     = (String) vmDetails.get("name");
                    String os       = vmDetails.get("guest_OS") != null ? (String) vmDetails.get("guest_OS") : "Unknown OS";
                    String status   = vmDetails.get("power_state") != null ? (String) vmDetails.get("power_state") : "Unknown Status";

                    Map<String, Object> cpuMap    = (Map<String, Object>) vmDetails.get("cpu");
                    Map<String, Object> memoryMap = (Map<String, Object>) vmDetails.get("memory");


                    Integer cpu    = cpuMap    != null ? (Integer) cpuMap.get("count")           : 0;
                    Integer memory = memoryMap != null ? (Integer) memoryMap.get("size_MiB") / 1024 : 0;
                    double  disk   = calculateProvisionedDiskGB(vmDetails);




                    Object nicsObj = vmDetails.get("nics");

                    String networkName = "N/Aaa";

                    if (nicsObj instanceof List) {
                        // Case 1: nics is a List
                        List<Map<String, Object>> nics = (List<Map<String, Object>>) nicsObj;

                        if (!nics.isEmpty()) {
                            Map<String, Object> nic0 = nics.get(0);
                            networkName = extractNetworkName(nic0);
                        }

                    } else if (nicsObj instanceof Map) {
                        // Case 2: nics is a Map (your current error case)
                        Map<String, Object> nicsMap = (Map<String, Object>) nicsObj;

                        // get first NIC from map values
                        if (!nicsMap.isEmpty()) {
                            Map<String, Object> nic0 = (Map<String, Object>) nicsMap.values().iterator().next();
                            networkName = extractNetworkName(nic0);
                        }
                    }


                    return new VmDiscoveryDto(vmId, name, cpu, memory, disk, os, status,
                            usage.cpuUsagePercent(), usage.memoryUsagePercent(),networkName);
                });
    }

    // ----------------------------------------------------------------
    // Fetch VM config details
    // ----------------------------------------------------------------

    private String extractNetworkName(Map<String, Object> nic) {
        if (nic == null) return "N/A1";

        // Case 1: structure WITH "value"
        if (nic.containsKey("value")) {
            Map<String, Object> value = (Map<String, Object>) nic.get("value");
            if (value == null) return "N/A2";

            Map<String, Object> backing = (Map<String, Object>) value.get("backing");
            if (backing == null) return "N/A3";

            return (String) backing.getOrDefault("network_name", "N/A");
        }

        // Case 2: structure WITHOUT "value" (your real case)
        Map<String, Object> backing = (Map<String, Object>) nic.get("backing");
        if (backing == null) return "N/A4";

        return (String) backing.getOrDefault("network_name", "N/A");
    }

    private Mono<Map<String, Object>> fetchVmDetails(String vmId) {
        return client.authenticated()
                .flatMap(webClient -> webClient.get()
                        .uri(client.getUrl() + "/api/vcenter/vm/" + vmId)
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<Map<String, Object>>() {}));
    }

    // ----------------------------------------------------------------
    // Fetch real-time CPU & memory usage % via the metrics endpoint
    // vCenter 7.0: GET /api/vcenter/vm/{vm}/metrics?stat_ids=cpu.usage.average,mem.usage.average
    // Returns the last sample (most recent 20s interval)
    // ----------------------------------------------------------------
    private Mono<VmUsage> fetchVmUsage(String vmId) {
        return client.authenticated()
                .flatMap(webClient -> webClient.get()
                        .uri(uriBuilder -> uriBuilder
                                .scheme("https")
                                .host(extractHost(client.getUrl()))
                                .path("/api/vcenter/vm/" + vmId + "/metrics")
                                // cpu.usage.average  → % of total allocated CPU (0–100 * 100 in raw, divide by 100)
                                // mem.usage.average  → % of allocated memory (0–100 * 100 in raw, divide by 100)
                                .queryParam("stat_ids", "cpu.usage.average", "mem.usage.average")
                                .build())
                        .retrieve()
                        .bodyToMono(new ParameterizedTypeReference<List<Map<String, Object>>>() {})
                        .map(this::parseUsageMetrics)
                        .onErrorReturn(new VmUsage(0.0, 0.0))) // graceful fallback if metrics unavailable
                ;
    }

    // ----------------------------------------------------------------
    // Parse the metrics response
    // Response shape per counter:
    // { "stat_id": "cpu.usage.average", "data": [ { "values": [1234, ...] } ] }
    // Values are in units of 0.01% → divide by 100 to get %
    // ----------------------------------------------------------------
    private VmUsage parseUsageMetrics(List<Map<String, Object>> metrics) {
        double cpuPercent = 0.0;
        double memPercent = 0.0;

        if (metrics == null) return new VmUsage(cpuPercent, memPercent);

        for (Map<String, Object> metric : metrics) {
            String statId = (String) metric.get("stat_id");
            double lastValue = extractLastValue(metric);

            if ("cpu.usage.average".equals(statId)) {
                cpuPercent = lastValue / 100.0; // raw unit is 0.01%
            } else if ("mem.usage.average".equals(statId)) {
                memPercent = lastValue / 100.0;
            }
        }

        return new VmUsage(cpuPercent, memPercent);
    }

    @SuppressWarnings("unchecked")
    private double extractLastValue(Map<String, Object> metric) {
        try {
            List<Map<String, Object>> dataList = (List<Map<String, Object>>) metric.get("data");
            if (dataList == null || dataList.isEmpty()) return 0.0;

            // Take the first (and usually only) data series
            Map<String, Object> dataSeries = dataList.get(0);
            List<Number> values = (List<Number>) dataSeries.get("values");

            if (values == null || values.isEmpty()) return 0.0;

            // Return the most recent sample (last element)
            return values.get(values.size() - 1).doubleValue();
        } catch (Exception e) {
            return 0.0;
        }
    }

    // ----------------------------------------------------------------
    // Helpers
    // ----------------------------------------------------------------
    private double calculateProvisionedDiskGB(Map<String, Object> vmDetails) {
        Map<String, Object> disks = (Map<String, Object>) vmDetails.get("disks");
        if (disks == null) return 0;

        long totalBytes = 0;
        for (Object diskObj : disks.values()) {
            Map<String, Object> disk = (Map<String, Object>) diskObj;
            Number capacity = (Number) disk.get("capacity");
            if (capacity != null) {
                totalBytes += capacity.longValue();
            }
        }
        return totalBytes / (1024.0 * 1024 * 1024);
    }

    /** Extracts hostname from a full URL like "https://vcenter.example.com" */
    private String extractHost(String url) {
        return url.replaceFirst("https?://", "").replaceAll("/.*", "");
    }

    /** Lightweight record to carry usage stats between methods */
    private record VmUsage(double cpuUsagePercent, double memoryUsagePercent) {}
}