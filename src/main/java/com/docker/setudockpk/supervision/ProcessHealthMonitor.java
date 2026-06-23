package com.docker.setudockpk.supervision;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Process health monitoring service for SetuDockPK
 * Monitors process health, resource usage, and triggers restarts
 */
@Component
@Slf4j
public class ProcessHealthMonitor {
    
    private final Map<String, ProcessInfo> processes = new ConcurrentHashMap<>();
    private final ScheduledExecutorService healthCheckExecutor = Executors.newScheduledThreadPool(2);
    private LogManager logManager;
    
    // Resource limits
    private static final long MAX_MEMORY_USAGE = 2L * 1024 * 1024 * 1024; // 2GB
    private static final double MAX_CPU_USAGE = 80.0; // 80%
    
    @Autowired
    public void setLogManager(LogManager logManager) {
        this.logManager = logManager;
    }
    
    @PostConstruct
    public void startHealthMonitoring() {
        log.info("Starting process health monitoring...");
        
        // Start health checks every 5 seconds
        healthCheckExecutor.scheduleAtFixedRate(
            this::performHealthChecks, 
            5, 5, TimeUnit.SECONDS
        );
        
        // Start resource monitoring every 30 seconds
        healthCheckExecutor.scheduleAtFixedRate(
            this::monitorResources, 
            30, 30, TimeUnit.SECONDS
        );
        
        log.info("Health monitoring started");
    }
    
    @PreDestroy
    public void stopHealthMonitoring() {
        log.info("Stopping health monitoring...");
        
        healthCheckExecutor.shutdown();
        try {
            if (!healthCheckExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                healthCheckExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            healthCheckExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        log.info("Health monitoring stopped");
    }
    
    public void registerProcess(ProcessInfo processInfo) {
        processes.put(processInfo.getName(), processInfo);
        log.info("Registered process for monitoring: {}", processInfo.getName());
    }
    
    public void unregisterProcess(String processName) {
        processes.remove(processName);
        log.info("Unregistered process from monitoring: {}", processName);
    }
    
    public ProcessInfo getProcessInfo(String processName) {
        return processes.get(processName);
    }
    
    private void performHealthChecks() {
        processes.forEach((processName, processInfo) -> {
            try {
                if (!isProcessHealthy(processInfo)) {
                    log.warn("Process {} is unhealthy, marking for restart", processName);
                    processInfo.setHealthStatus(ProcessInfo.HealthStatus.UNHEALTHY);
                    processInfo.setConsecutiveFailures(processInfo.getConsecutiveFailures() + 1);
                } else {
                    updateProcessHealth(processInfo);
                }
            } catch (Exception e) {
                log.error("Error checking health for process {}", processName, e);
            }
        });
    }
    
    private boolean isProcessHealthy(ProcessInfo processInfo) {
        // Check if process is still running
        if (!processInfo.getProcess().isAlive()) {
            log.warn("Process {} is not alive", processInfo.getName());
            return false;
        }
        
        // Give new processes time to initialize (30 seconds grace period)
        long timeSinceStart = System.currentTimeMillis() - processInfo.getStartTime();
        if (timeSinceStart < 30000) { // 30 seconds
            log.debug("Process {} is still initializing ({}ms since start)", processInfo.getName(), timeSinceStart);
            return true;
        }
        
        // Check socket connectivity
        if (!isSocketAccessible(processInfo.getSocketPath())) {
            log.warn("Socket {} is not accessible", processInfo.getSocketPath());
            return false;
        }
        
        // Check API responsiveness (only after grace period)
        if (!isAPIResponsive(processInfo)) {
            log.warn("API for process {} is not responsive", processInfo.getName());
            return false;
        }
        
        return true;
    }
    
    private boolean isSocketAccessible(String socketPath) {
        try {
            if (socketPath.startsWith("unix://")) {
                String path = socketPath.substring(7);
                Path socketFile = Paths.get(path);
                return Files.exists(socketFile) && Files.isReadable(socketFile) && Files.isWritable(socketFile);
            } else if (socketPath.startsWith("tcp://")) {
                // For TCP sockets, test the connection
                String[] parts = socketPath.substring(6).split(":");
                if (parts.length == 2) {
                    String host = parts[0];
                    int port = Integer.parseInt(parts[1]);
                    java.net.Socket socket = new java.net.Socket();
                    socket.connect(new java.net.InetSocketAddress(host, port), 5000);
                    socket.close();
                    return true;
                }
                return false;
            }
            return false;
        } catch (Exception e) {
            log.debug("Socket accessibility test failed for {}", socketPath, e);
            return false;
        }
    }
    
    private boolean isAPIResponsive(ProcessInfo processInfo) {
        try {
            switch (processInfo.getName()) {
                case "containerd":
                    return testContainerdAPI();
                case "dockerd":
                    return testDockerAPI();
                default:
                    return true;
            }
        } catch (Exception e) {
            log.debug("API test failed for {}", processInfo.getName(), e);
            return false;
        }
    }
    
    private boolean testContainerdAPI() {
        try {
            // For WSL2, test containerd via TCP
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // Test TCP connection to containerd
                java.net.Socket socket = new java.net.Socket();
                socket.connect(new java.net.InetSocketAddress("localhost", 2376), 5000);
                socket.close();
                return true;
            } else {
                // For native Linux, test with ctr command
                ProcessBuilder pb = new ProcessBuilder("ctr", "version");
                Process process = pb.start();
                boolean finished = process.waitFor(5, TimeUnit.SECONDS);
                int exitCode = finished ? process.exitValue() : -1;
                return exitCode == 0;
            }
        } catch (Exception e) {
            log.debug("Containerd API test failed", e);
            return false;
        }
    }
    
    private boolean testDockerAPI() {
        try {
            // For WSL2, test Docker via TCP
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // Test TCP connection to Docker daemon
                java.net.Socket socket = new java.net.Socket();
                socket.connect(new java.net.InetSocketAddress("localhost", 2375), 5000);
                socket.close();
                return true;
            } else {
                // For native Linux, test with docker command
                ProcessBuilder pb = new ProcessBuilder("docker", "version");
                Process process = pb.start();
                boolean finished = process.waitFor(5, TimeUnit.SECONDS);
                int exitCode = finished ? process.exitValue() : -1;
                return exitCode == 0;
            }
        } catch (Exception e) {
            log.debug("Docker API test failed", e);
            return false;
        }
    }
    
    private void updateProcessHealth(ProcessInfo processInfo) {
        processInfo.setLastHealthCheck(System.currentTimeMillis());
        processInfo.setHealthStatus(ProcessInfo.HealthStatus.HEALTHY);
        processInfo.setConsecutiveFailures(0);
    }
    
    private void monitorResources() {
        processes.forEach((processName, processInfo) -> {
            try {
                ProcessInfo.ResourceUsage usage = getProcessResourceUsage(processInfo.getProcess());
                processInfo.setResourceUsage(usage);
                
                // Check for resource limits
                if (usage.getMemoryUsage() > MAX_MEMORY_USAGE) {
                    log.warn("Process {} using excessive memory: {}MB", 
                            processName, usage.getMemoryUsage() / (1024 * 1024));
                }
                
                if (usage.getCpuUsage() > MAX_CPU_USAGE) {
                    log.warn("Process {} using excessive CPU: {}%", 
                            processName, usage.getCpuUsage());
                }
                
            } catch (Exception e) {
                log.error("Error monitoring resources for process {}", processName, e);
            }
        });
    }
    
    private ProcessInfo.ResourceUsage getProcessResourceUsage(Process process) {
        // Simplified resource usage calculation
        // In a real implementation, this would use platform-specific APIs
        return ProcessInfo.ResourceUsage.builder()
            .cpuUsage(0.0) // Placeholder
            .memoryUsage(0L) // Placeholder
            .fileDescriptors(0) // Placeholder
            .networkConnections(0L) // Placeholder
            .diskIO(0L) // Placeholder
            .build();
    }
}
