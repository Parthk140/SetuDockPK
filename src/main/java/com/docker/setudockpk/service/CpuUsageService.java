package com.docker.setudockpk.service;

import com.docker.setudockpk.model.CpuUsageDto;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallbackTemplate;
import com.github.dockerjava.api.model.Statistics;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.io.Closeable;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.stream.Collectors;
import com.sun.management.OperatingSystemMXBean;
import java.lang.management.ManagementFactory;

@Service
@Slf4j
public class CpuUsageService {
    
    @Autowired
    private DockerClientFactory dockerClientFactory;
    
    private DockerClient dockerClient;
    private final Map<String, ConcurrentLinkedQueue<CpuUsageDto>> cpuHistory = new ConcurrentHashMap<>();
    private static final long POLL_INTERVAL_MS = 5000;  // 5 seconds
    private static final int MAX_HISTORY = 60;          // 5 minutes of data
    private final int numCpuCores = Runtime.getRuntime().availableProcessors();
    private boolean dockerAvailable = false;
    
    // For system CPU monitoring (like Docker Desktop)
    private final OperatingSystemMXBean osBean = (OperatingSystemMXBean) ManagementFactory.getOperatingSystemMXBean();

    public CpuUsageService() {
        // Don't initialize Docker client in constructor - will be initialized later when needed
        log.info("CpuUsageService initialized - Docker client will be initialized when needed");
        
        // Start background polling
        new Timer().scheduleAtFixedRate(new TimerTask() {
            @Override
            public void run() {
                try {
                    refreshCpuMetrics();
                } catch (Exception e) {
                    log.error("Failed to refresh CPU stats", e);
                }
            }
        }, 0, POLL_INTERVAL_MS);
    }
    
    
    public void initializeDockerAfterSetup() {
        log.info("Initializing Docker client after setup for CPU usage service");
        try {
            // Use the factory to create Docker client with Apache HTTP client transport
            this.dockerClient = dockerClientFactory.createDockerClient();
            this.dockerAvailable = dockerClientFactory.testConnection(this.dockerClient);
            
            if (this.dockerAvailable) {
                log.info("Docker client initialized successfully for CPU usage service");
            } else {
                log.warn("Docker client created but connection test failed");
            }
        } catch (Exception e) {
            log.warn("Failed to initialize Docker client for CPU usage service: " + e.getMessage());
            this.dockerAvailable = false;
        }
    }

    // Get latest host CPU stats (with lookback window)
    public CpuUsageDto getHostCpuUsage(int lookbackSeconds) {
        ConcurrentLinkedQueue<CpuUsageDto> history = cpuHistory.get("host");
        if (history == null || history.isEmpty()) return null;
        long threshold = Instant.now().toEpochMilli() - (lookbackSeconds * 1000L);
        return history.stream()
                .filter(dto -> dto.getTimestamp() >= threshold)
                .findFirst()
                .orElse(history.peek());
    }

    // Get latest container CPU stats (with lookback window)
    public CpuUsageDto getContainerCpuUsage(String containerId, int lookbackSeconds) {
        ConcurrentLinkedQueue<CpuUsageDto> history = cpuHistory.get(containerId);
        if (history == null || history.isEmpty()) return null;
        long threshold = Instant.now().toEpochMilli() - (lookbackSeconds * 1000L);
        return history.stream()
                .filter(dto -> dto.getTimestamp() >= threshold)
                .findFirst()
                .orElse(history.peek());
    }

    // Background refresh task for host and containers
    private void refreshCpuMetrics() throws IOException {
        // Only update if Docker is available
        if (!dockerAvailable || dockerClient == null) {
            log.debug("Docker not available for CPU metrics refresh - skipping");
            return;
        }
        
        updateHostCpu();
        refreshContainersStats();
    }

    // Update host CPU stats (system-wide like Docker Desktop)
    private void updateHostCpu() throws IOException {
        try {
            // Get system-wide CPU usage using Java's built-in monitoring
            double totalCpuUsage = getSystemCpuUsage();
            double[] perCoreUsage = getPerCoreCpuUsage();

            CpuUsageDto dto = new CpuUsageDto();
            dto.setTimestamp(Instant.now().toEpochMilli());
            dto.setTotalUsage(totalCpuUsage);
            dto.setPerCoreUsage(perCoreUsage);

            ConcurrentLinkedQueue<CpuUsageDto> history = cpuHistory.computeIfAbsent("host", k -> new ConcurrentLinkedQueue<>());
            history.add(dto);
            if (history.size() > MAX_HISTORY) history.poll();
        } catch (Exception e) {
            log.warn("Failed to update host CPU stats: " + e.getMessage());
        }
    }

    // Get system-wide CPU usage (like Docker Desktop)
    private double getSystemCpuUsage() {
        try {
            // Use OperatingSystemMXBean to get system CPU load
            // Note: getSystemCpuLoad() is deprecated but still functional
            @SuppressWarnings("deprecation")
            double systemCpuLoad = osBean.getSystemCpuLoad();
            
            // If systemCpuLoad is negative, it means it's not available, try process CPU load
            if (systemCpuLoad < 0) {
                double processCpuLoad = osBean.getProcessCpuLoad();
                if (processCpuLoad >= 0) {
                    // Use process CPU load as approximation
                    return Math.max(0.0, Math.min(1.0, processCpuLoad));
                }
                return 0.0;
            }
            
            // Return system CPU load (0.0 to 1.0)
            return Math.max(0.0, Math.min(1.0, systemCpuLoad));
            
        } catch (Exception e) {
            log.warn("Failed to get system CPU usage: " + e.getMessage());
            return 0.0;
        }
    }
    
    // Get per-core CPU usage (simplified - returns same value for all cores)
    private double[] getPerCoreCpuUsage() {
        double totalUsage = getSystemCpuUsage();
        double[] perCoreUsage = new double[numCpuCores];
        
        // For simplicity, distribute total usage across cores
        // In a real implementation, you'd need platform-specific code to get per-core stats
        Arrays.fill(perCoreUsage, totalUsage / numCpuCores);
        
        return perCoreUsage;
    }

    // Update CPU stats for each running container
    private void refreshContainersStats() {
        if (!dockerAvailable || dockerClient == null) {
            log.debug("Docker not available for container stats refresh");
            return;
        }
        
        try {
            List<String> containerIds = dockerClient.listContainersCmd().exec().stream()
                    .map(container -> container.getId())
                    .collect(Collectors.toList());
            
            for (String id : containerIds) {
                try {
                    StatsCallback callback = new StatsCallback();
                    try (Closeable ignore = dockerClient.statsCmd(id).withNoStream(true).exec(callback)) {
                        boolean statsReceived = callback.awaitStats(5, TimeUnit.SECONDS);
                        if (statsReceived) {
                            Statistics stats = callback.getStats();
                            CpuUsageDto dto = new CpuUsageDto();
                            dto.setTimestamp(Instant.now().toEpochMilli());
                            if (stats.getCpuStats() != null && stats.getPreCpuStats() != null) {
                                dto.setTotalUsage(calculateContainerCpuUsage(stats));
                                // per-core usage is not available per-container in Docker stats
                                dto.setPerCoreUsage(null);
                            }
                            ConcurrentLinkedQueue<CpuUsageDto> history =
                                    cpuHistory.computeIfAbsent(id, k -> new ConcurrentLinkedQueue<>());
                            history.add(dto);
                            if (history.size() > MAX_HISTORY) history.poll();
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        continue;
                    }
                } catch (Exception e) {
                    log.error("Failed to update container stats: " + id, e);
                }
            }
        } catch (Exception e) {
            log.warn("Failed to refresh container stats: " + e.getMessage());
        }
    }

    // Calculate container CPU usage %
    private double calculateContainerCpuUsage(Statistics stats) {
        long cpuDelta = stats.getCpuStats().getCpuUsage().getTotalUsage() -
                stats.getPreCpuStats().getCpuUsage().getTotalUsage();
        long systemDelta = stats.getCpuStats().getSystemCpuUsage() -
                stats.getPreCpuStats().getSystemCpuUsage();
        return systemDelta > 0 ? (double) cpuDelta / systemDelta : 0.0;
    }

    // Helper: Callback for Docker stats (single snapshot)
    private static class StatsCallback extends ResultCallbackTemplate<StatsCallback, Statistics> {
        private Statistics stats;
        private final CountDownLatch latch = new CountDownLatch(1);

        @Override
        public void onNext(Statistics stats) {
            this.stats = stats;
            latch.countDown();
            try {
                this.close();
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        }

        public boolean awaitStats(long timeout, TimeUnit unit) throws InterruptedException {
            return latch.await(timeout, unit);
        }


        public Statistics getStats() {
            return stats;
        }
    }

}
