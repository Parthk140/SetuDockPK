package com.docker.setudockpk.supervision;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import lombok.Data;
import lombok.Builder;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * Process restart management service for SetuDockPK
 * Handles intelligent restart logic with failure limits and backoff
 */
@Component
@Slf4j
public class RestartManager {
    
    private final Map<String, RestartPolicy> restartPolicies = new ConcurrentHashMap<>();
    private final Map<String, Integer> restartCounts = new ConcurrentHashMap<>();
    private final Map<String, Long> lastRestartTimes = new ConcurrentHashMap<>();
    private LogManager logManager;
    
    // Restart limits
    private static final int MAX_RESTARTS_PER_HOUR = 5;
    private static final int MAX_RESTARTS_PER_DAY = 20;
    private static final long RESTART_COOLDOWN_MS = 5000; // 5 seconds
    private static final long RESTART_BACKOFF_MS = 30000; // 30 seconds
    
    public RestartManager() {
        initializeRestartPolicies();
    }
    
    @Autowired
    public void setLogManager(LogManager logManager) {
        this.logManager = logManager;
    }
    
    private void initializeRestartPolicies() {
        // Configure restart policies for each process
        restartPolicies.put("containerd", RestartPolicy.builder()
            .maxRestartsPerHour(5)
            .maxRestartsPerDay(20)
            .restartCooldownMs(5000)
            .restartBackoffMs(30000)
            .build());
            
        restartPolicies.put("dockerd", RestartPolicy.builder()
            .maxRestartsPerHour(5)
            .maxRestartsPerDay(20)
            .restartCooldownMs(5000)
            .restartBackoffMs(30000)
            .build());
    }
    
    public boolean canRestart(String processName) {
        log.info("Checking if process can be restarted: {}", processName);
        
        // Check restart limits
        if (!shouldAllowRestart(processName)) {
            log.error("Restart limit exceeded for process {}", processName);
            return false;
        }
        
        // Check cooldown period
        if (isInCooldownPeriod(processName)) {
            log.warn("Process {} is in cooldown period, restart not allowed", processName);
            return false;
        }
        
        return true;
    }
    
    public void recordRestart(String processName) {
        updateRestartTracking(processName);
        log.info("Recorded restart for process: {}", processName);
    }
    
    private boolean shouldAllowRestart(String processName) {
        RestartPolicy policy = restartPolicies.get(processName);
        if (policy == null) {
            log.warn("No restart policy found for process: {}", processName);
            return false;
        }
        
        int currentCount = restartCounts.getOrDefault(processName, 0);
        long lastRestart = lastRestartTimes.getOrDefault(processName, 0L);
        long now = System.currentTimeMillis();
        
        // Reset count if more than 1 hour since last restart
        if (now - lastRestart > 3600000) { // 1 hour
            restartCounts.put(processName, 0);
            currentCount = 0;
        }
        
        // Check hourly limit
        if (currentCount >= policy.getMaxRestartsPerHour()) {
            log.error("Hourly restart limit exceeded for process: {}", processName);
            return false;
        }
        
        // Check daily limit (simplified - would need more sophisticated tracking)
        if (currentCount >= policy.getMaxRestartsPerDay()) {
            log.error("Daily restart limit exceeded for process: {}", processName);
            return false;
        }
        
        return true;
    }
    
    private boolean isInCooldownPeriod(String processName) {
        long lastRestart = lastRestartTimes.getOrDefault(processName, 0L);
        long cooldown = getRestartCooldown(processName);
        return (System.currentTimeMillis() - lastRestart) < cooldown;
    }
    
    private long getRestartCooldown(String processName) {
        RestartPolicy policy = restartPolicies.get(processName);
        if (policy == null) {
            return RESTART_COOLDOWN_MS;
        }
        
        int restartCount = restartCounts.getOrDefault(processName, 0);
        // Exponential backoff
        return policy.getRestartCooldownMs() * (1L << Math.min(restartCount, 5));
    }
    
    
    private void updateRestartTracking(String processName) {
        restartCounts.merge(processName, 1, Integer::sum);
        lastRestartTimes.put(processName, System.currentTimeMillis());
    }
    
    
    @Data
    @Builder
    public static class RestartPolicy {
        private int maxRestartsPerHour;
        private int maxRestartsPerDay;
        private long restartCooldownMs;
        private long restartBackoffMs;
        private boolean exponentialBackoff;
    }
}
