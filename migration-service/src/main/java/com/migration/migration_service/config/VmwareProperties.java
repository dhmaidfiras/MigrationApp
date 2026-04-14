package com.migration.migration_service.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Map;

@Data
@Component
@ConfigurationProperties(prefix = "vmware")
public class VmwareProperties {

    private String username;
    private String password;
    private String host;

    // cleaner naming
    private boolean ignoreSSL;

    private Map<String, String> hosts;
}