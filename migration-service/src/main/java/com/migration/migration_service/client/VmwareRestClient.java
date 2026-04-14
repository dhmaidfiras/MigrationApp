package com.migration.migration_service.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.migration.migration_service.Services.MigrationService;
import com.migration.migration_service.config.VmwareProperties;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.net.ssl.*;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.List;
import java.util.ArrayList;

@Slf4j
@Component
@RequiredArgsConstructor
public class VmwareRestClient {

    private final VmwareProperties props;
    private final ObjectMapper objectMapper = new ObjectMapper();

    private HttpClient httpClient;
    private MigrationService migrationService;

    @PostConstruct
    public void init() throws Exception {
        if (props.isIgnoreSSL()) {
            SSLContext sslContext = SSLContext.getInstance("TLS");
            sslContext.init(null, new TrustManager[]{new X509TrustManager() {
                public void checkClientTrusted(X509Certificate[] c, String a) {}
                public void checkServerTrusted(X509Certificate[] c, String a) {}
                public X509Certificate[] getAcceptedIssuers() { return new X509Certificate[0]; }
            }}, null);

            httpClient = HttpClient.newBuilder()
                    .sslContext(sslContext)
                    .sslParameters(disabledHostnameVerification()) // <-- add this
                    .build();
        } else {
            httpClient = HttpClient.newHttpClient();
        }
    }

    private SSLParameters disabledHostnameVerification() {
        SSLParameters params = new SSLParameters();
        params.setEndpointIdentificationAlgorithm(""); // disables hostname check
        return params;
    }

    // ── Auth ──────────────────────────────────────────────────────────────────

    public String createSession() throws IOException, InterruptedException {
        String credentials = Base64.getEncoder()
                .encodeToString((props.getUsername() + ":" + props.getPassword()).getBytes());

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getHost() + "/api/session"))
                .POST(HttpRequest.BodyPublishers.noBody())
                .header("Authorization", "Basic " + credentials)
                .header("Content-Type", "application/json")
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 201) {
            throw new RuntimeException("vSphere auth failed: HTTP " + response.statusCode());
        }
        // Response body is the session token wrapped in quotes: "abc123..."
        return response.body().replace("\"", "").trim();
    }

    public void deleteSession(String sessionId) {
        try {
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(props.getHost() + "/api/session"))
                    .DELETE()
                    .header("vmware-api-session-id", sessionId)
                    .build();
            httpClient.send(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            log.warn("Failed to delete vSphere session: {}", e.getMessage());
        }
    }

    // ── VM lookup ─────────────────────────────────────────────────────────────

    public String findVmId(String sessionId, String vmName) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getHost() + "/api/vcenter/vm?filter.names=" + vmName))
                .GET()
                .header("vmware-api-session-id", sessionId)
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new RuntimeException("VM lookup failed: HTTP " + response.statusCode());
        }

        JsonNode vms = objectMapper.readTree(response.body());
        if (!vms.isArray() || vms.isEmpty()) {
            throw new RuntimeException("VM not found: " + vmName);
        }
        return vms.get(0).get("vm").asText(); // e.g. "vm-42"
    }

    // ── Disk listing ──────────────────────────────────────────────────────────

    public List<DiskInfo> listVmdks(String sessionId, String vmId) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getHost() + "/api/vcenter/vm/" + vmId + "/hardware/disk"))
                .GET()
                .header("vmware-api-session-id", sessionId)
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new RuntimeException("Disk listing failed: HTTP " + response.statusCode());
        }

        List<DiskInfo> disks = new ArrayList<>();
        JsonNode items = objectMapper.readTree(response.body());
        for (JsonNode item : items) {
            String diskKey  = item.get("disk").asText();
            JsonNode detail = getDiskDetail(sessionId, vmId, diskKey);
            JsonNode backing = detail.path("backing");
            String vmdkPath = backing.path("vmdk_file").asText(null);
            if (vmdkPath != null) {
                disks.add(new DiskInfo(diskKey, vmdkPath));
            }
        }
        return disks;
    }

    private JsonNode getDiskDetail(String sessionId, String vmId, String diskKey)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getHost() + "/api/vcenter/vm/" + vmId + "/hardware/disk/" + diskKey))
                .GET()
                .header("vmware-api-session-id", sessionId)
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        return objectMapper.readTree(response.body());
    }

    // ────────────────────────── VMDK download ─────────────────────────────────

    /**
     * Downloads a VMDK from the datastore using the vSphere datastore file API.
     * vmdkPath format: "[datastore-name] folder/disk.vmdk"
     */
    public Path downloadVmdk(String sessionId, String vmdkPath, Path targetFile)
            throws IOException, InterruptedException {

        // Parse "[DatastoreName] path/to/disk.vmdk"
        int bracket = vmdkPath.indexOf(']');
        String datastoreName = vmdkPath.substring(1, bracket).trim();
        String filePath      = vmdkPath.substring(bracket + 1).trim();

        String datastoreId = resolveDatastoreId(sessionId, datastoreName);

        String downloadUrl = props.getHost()
                + "/api/vcenter/datastore/" + datastoreId
                + "/file?path=" + encodePathSegment(filePath);

        log.info("Downloading VMDK from: {}", downloadUrl);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(downloadUrl))
                .GET()
                .header("vmware-api-session-id", sessionId)
                .build();

        HttpResponse<InputStream> response = httpClient.send(
                request, HttpResponse.BodyHandlers.ofInputStream());

        if (response.statusCode() != 200) {
            throw new RuntimeException("VMDK download failed: HTTP " + response.statusCode());
        }

        Files.createDirectories(targetFile.getParent());
        try (InputStream in = response.body()) {
            long bytes = Files.copy(in, targetFile, StandardCopyOption.REPLACE_EXISTING);
            log.info("Downloaded {} bytes -> {}", bytes, targetFile);

        }
        //hnéé lezmni nziid el log mtaa el ajout mtaa el download mtaa el vmdk (logs mellekher)
        return targetFile;
    }

    private String resolveDatastoreId(String sessionId, String datastoreName)
            throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(props.getHost() + "/api/vcenter/datastore?filter.names=" + datastoreName))
                .GET()
                .header("vmware-api-session-id", sessionId)
                .build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        JsonNode stores = objectMapper.readTree(response.body());
        if (!stores.isArray() || stores.isEmpty()) {
            throw new RuntimeException("Datastore not found: " + datastoreName);
        }
        return stores.get(0).get("datastore").asText();
    }

    private String encodePathSegment(String path) {
        return path.replace(" ", "%20").replace("[", "%5B").replace("]", "%5D");
    }

    // ── Inner DTO ─────────────────────────────────────────────────────────────

    public record DiskInfo(String diskKey, String vmdkPath) {}
}