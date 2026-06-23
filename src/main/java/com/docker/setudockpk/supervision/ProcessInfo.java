package com.docker.setudockpk.supervision;

import lombok.Builder;
import lombok.Data;


/**
 * Process information model for SetuDockPK process supervision
 */
@Data
@Builder
public class ProcessInfo {
    private String name;
    private Process process;
    private long pid;
    private String socketPath;
    private String configPath;
    private String logPath;
    private HealthStatus healthStatus;
    private long lastHealthCheck;
    private int consecutiveFailures;
    private ResourceUsage resourceUsage;
    private long startTime;
    private long lastRestartTime;
    private int restartCount;
    
    public enum HealthStatus {
        HEALTHY, UNHEALTHY, STARTING, STOPPING, FAILED
    }
    
    @Data
    @Builder
    public static class ResourceUsage {
        private double cpuUsage;        // Percentage
        private long memoryUsage;       // MB
        private int fileDescriptors;    // Count
        private long networkConnections; // Count
        private long diskIO;            // Bytes/sec
    }
}
