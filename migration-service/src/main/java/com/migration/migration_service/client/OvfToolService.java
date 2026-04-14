package com.migration.migration_service.client;

import com.migration.migration_service.config.MigrationProperties;
import com.migration.migration_service.config.VmwareProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

@Service
@Slf4j
@RequiredArgsConstructor
public class OvfToolService {

    private final MigrationProperties migrationProperties;
    private final VmwareProperties vmwareProperties;

    public Path exportVm(String vmName, String sourceHost) throws Exception {


        String resolvedHost = vmwareProperties.getHosts().get(sourceHost);
        if (resolvedHost == null) {
            throw new RuntimeException("Unknown source host: " + sourceHost);
        }

        // ✅ Encode everything safely
        String encodedUser = URLEncoder.encode(vmwareProperties.getUsername(), StandardCharsets.UTF_8);
        String encodedPass = URLEncoder.encode(vmwareProperties.getPassword(), StandardCharsets.UTF_8);
        String encodedVm = vmName.replace(" ", "%20");


        String safeVmName = vmName.replace(" ", "_");


// vi URI (keep %20 only for VMware path)
        String viUri = String.format(
                "vi://%s:%s@%s/Datacenter/vm/%s",
                encodedUser,
                encodedPass,
                resolvedHost,
                encodedVm
        );

// local + container paths
        Path outputDir = Path.of(migrationProperties.getLocalPath(), safeVmName);
        Files.createDirectories(outputDir);

        String containerDir = "/migrations/" + safeVmName;
        String containerOutputPath = containerDir + "/" + safeVmName + ".ova";

// CREATE DIRECTORY INSIDE CONTAINER
        new ProcessBuilder(
                "docker", "exec", "ovftool",
                "mkdir", "-p", containerDir
        ).start().waitFor();

// OVF TOOL COMMAND
        List<String> cmd = List.of(
                "docker", "exec", "ovftool",
                "/opt/ovftool/ovftool",
                "--noSSLVerify",
                "--diskMode=thin",
                viUri,
                containerOutputPath
        );

        log.info("Executing ovftool for VM: {}", vmName);
        log.info("Resolved host: {}", resolvedHost);
        log.info("VI URI: {}", viUri);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.redirectErrorStream(true);

        Process process = pb.start();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.info("[ovftool] {}", line);
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new RuntimeException("ovftool failed with exit code: " + exitCode);
        }

        Path result = outputDir.resolve(vmName + ".ova");
        log.info("Export complete: {}", result);

        return result;
    }
}