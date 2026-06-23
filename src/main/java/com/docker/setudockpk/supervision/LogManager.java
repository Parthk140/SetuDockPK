package com.docker.setudockpk.supervision;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Log management service for SetuDockPK
 * Handles centralized logging, rotation, and monitoring
 */
@Component
@Slf4j
public class LogManager {
    
    private final Map<String, LogTailer> logTailers = new ConcurrentHashMap<>();
    private final Map<String, LogRotationPolicy> rotationPolicies = new ConcurrentHashMap<>();
    private final ScheduledExecutorService logExecutor = Executors.newScheduledThreadPool(2);
    
    // Log configuration
    private static final long MAX_LOG_SIZE = 100 * 1024 * 1024; // 100MB
    private static final int MAX_LOG_FILES = 5;
    private static final String LOG_DIR = "/var/log/setudockpk";
    
    @PostConstruct
    public void initializeLogManagement() {
        log.info("Initializing log management system...");
        
        // Setup log rotation policies
        setupLogRotationPolicies();
        
        // Start log tailers
        startLogTailers();
        
        // Start log rotation monitoring
        startLogRotationMonitoring();
        
        log.info("Log management system initialized");
    }
    
    @PreDestroy
    public void stopLogManagement() {
        log.info("Stopping log management system...");
        
        // Stop log tailers
        logTailers.values().forEach(LogTailer::stop);
        
        // Shutdown executor
        logExecutor.shutdown();
        try {
            if (!logExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                logExecutor.shutdownNow();
            }
        } catch (InterruptedException e) {
            logExecutor.shutdownNow();
            Thread.currentThread().interrupt();
        }
        
        log.info("Log management system stopped");
    }
    
    private void setupLogRotationPolicies() {
        rotationPolicies.put("containerd", LogRotationPolicy.builder()
            .maxSize(MAX_LOG_SIZE)
            .maxFiles(MAX_LOG_FILES)
            .compressOldFiles(true)
            .build());
            
        rotationPolicies.put("dockerd", LogRotationPolicy.builder()
            .maxSize(MAX_LOG_SIZE)
            .maxFiles(MAX_LOG_FILES)
            .compressOldFiles(true)
            .build());
            
        rotationPolicies.put("supervisor", LogRotationPolicy.builder()
            .maxSize(MAX_LOG_SIZE)
            .maxFiles(MAX_LOG_FILES)
            .compressOldFiles(true)
            .build());
    }
    
    private void startLogTailers() {
        // Start tailer for containerd logs
        LogTailer containerdTailer = new LogTailer(
            LOG_DIR + "/containerd.log",
            this::processContainerdLog
        );
        containerdTailer.start();
        logTailers.put("containerd", containerdTailer);
        
        // Start tailer for dockerd logs
        LogTailer dockerdTailer = new LogTailer(
            LOG_DIR + "/dockerd.log",
            this::processDockerdLog
        );
        dockerdTailer.start();
        logTailers.put("dockerd", dockerdTailer);
        
        // Start tailer for supervisor logs
        LogTailer supervisorTailer = new LogTailer(
            LOG_DIR + "/supervisor.log",
            this::processSupervisorLog
        );
        supervisorTailer.start();
        logTailers.put("supervisor", supervisorTailer);
    }
    
    private void startLogRotationMonitoring() {
        // Check for log rotation every hour
        logExecutor.scheduleAtFixedRate(
            this::checkLogRotation,
            1, 1, TimeUnit.HOURS
        );
    }
    
    private void checkLogRotation() {
        logTailers.forEach((serviceName, tailer) -> {
            try {
                LogRotationPolicy policy = rotationPolicies.get(serviceName);
                if (policy != null && tailer.getFileSize() > policy.getMaxSize()) {
                    log.info("Rotating log file for service: {}", serviceName);
                    rotateLogFile(serviceName, tailer, policy);
                }
            } catch (Exception e) {
                log.error("Error checking log rotation for service: {}", serviceName, e);
            }
        });
    }
    
    private void rotateLogFile(String serviceName, LogTailer tailer, LogRotationPolicy policy) {
        try {
            String logPath = tailer.getLogPath();
            String rotatedPath = logPath + "." + System.currentTimeMillis();
            
            // Stop tailer
            tailer.stop();
            
            // Rename current log file
            Files.move(Paths.get(logPath), Paths.get(rotatedPath));
            
            // Compress old file if configured
            if (policy.isCompressOldFiles()) {
                compressLogFile(rotatedPath);
            }
            
            // Clean up old log files
            cleanupOldLogFiles(logPath, policy.getMaxFiles());
            
            // Restart tailer
            LogTailer newTailer = new LogTailer(logPath, getLogProcessor(serviceName));
            newTailer.start();
            logTailers.put(serviceName, newTailer);
            
            log.info("Log rotation completed for service: {}", serviceName);
            
        } catch (Exception e) {
            log.error("Error rotating log file for service: {}", serviceName, e);
        }
    }
    
    private void compressLogFile(String logPath) {
        try {
            ProcessBuilder pb = new ProcessBuilder("gzip", logPath);
            Process process = pb.start();
            process.waitFor();
        } catch (Exception e) {
            log.warn("Failed to compress log file: {}", logPath, e);
        }
    }
    
    private void cleanupOldLogFiles(String logPath, int maxFiles) {
        try {
            Path logDir = Paths.get(logPath).getParent();
            String logFileName = Paths.get(logPath).getFileName().toString();
            
            // Find all log files for this service
            List<Path> logFiles = Files.list(logDir)
                .filter(path -> path.getFileName().toString().startsWith(logFileName))
                .sorted((a, b) -> {
                    try {
                        return Files.getLastModifiedTime(b).compareTo(Files.getLastModifiedTime(a));
                    } catch (IOException e) {
                        return 0;
                    }
                })
                .collect(java.util.stream.Collectors.toList());
            
            // Remove excess files
            if (logFiles.size() > maxFiles) {
                for (int i = maxFiles; i < logFiles.size(); i++) {
                    Files.deleteIfExists(logFiles.get(i));
                    log.debug("Deleted old log file: {}", logFiles.get(i));
                }
            }
            
        } catch (Exception e) {
            log.error("Error cleaning up old log files", e);
        }
    }
    
    // Log processing methods
    private void processContainerdLog(String logLine) {
        // Process containerd log lines
        if (logLine.contains("ERROR") || logLine.contains("FATAL")) {
            log.error("Containerd error: {}", logLine);
        } else if (logLine.contains("WARN")) {
            log.warn("Containerd warning: {}", logLine);
        }
    }
    
    private void processDockerdLog(String logLine) {
        // Process dockerd log lines
        if (logLine.contains("ERROR") || logLine.contains("FATAL")) {
            log.error("Dockerd error: {}", logLine);
        } else if (logLine.contains("WARN")) {
            log.warn("Dockerd warning: {}", logLine);
        }
    }
    
    private void processSupervisorLog(String logLine) {
        // Process supervisor log lines
        if (logLine.contains("ERROR") || logLine.contains("FATAL")) {
            log.error("Supervisor error: {}", logLine);
        } else if (logLine.contains("WARN")) {
            log.warn("Supervisor warning: {}", logLine);
        }
    }
    
    private Consumer<String> getLogProcessor(String serviceName) {
        switch (serviceName) {
            case "containerd":
                return this::processContainerdLog;
            case "dockerd":
                return this::processDockerdLog;
            case "supervisor":
                return this::processSupervisorLog;
            default:
                return logLine -> log.debug("{}: {}", serviceName, logLine);
        }
    }
    
    // Public API methods
    public List<String> getRecentLogs(String serviceName, int lines) {
        LogTailer tailer = logTailers.get(serviceName);
        if (tailer != null) {
            return tailer.getRecentLines(lines);
        }
        return Collections.emptyList();
    }
    
    public void logInfo(String message, Object... args) {
        String formattedMessage = String.format(message, args);
        log.info(formattedMessage);
        writeToSupervisorLog("INFO", formattedMessage);
    }
    
    public void logWarn(String message, Object... args) {
        String formattedMessage = String.format(message, args);
        log.warn(formattedMessage);
        writeToSupervisorLog("WARN", formattedMessage);
    }
    
    public void logError(String message, Object... args) {
        String formattedMessage = String.format(message, args);
        log.error(formattedMessage);
        writeToSupervisorLog("ERROR", formattedMessage);
    }
    
    public void logCritical(String message, Object... args) {
        String formattedMessage = String.format(message, args);
        log.error("CRITICAL: " + formattedMessage);
        writeToSupervisorLog("CRITICAL", formattedMessage);
    }
    
    private void writeToSupervisorLog(String level, String message) {
        try {
            String timestamp = Instant.now().toString();
            String logEntry = String.format("[%s] [%s] %s%n", timestamp, level, message);
            Files.write(Paths.get(LOG_DIR + "/supervisor.log"), 
                       logEntry.getBytes(), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            log.error("Failed to write to supervisor log", e);
        }
    }
    
    @lombok.Data
    @lombok.Builder
    public static class LogRotationPolicy {
        private long maxSize;
        private int maxFiles;
        private boolean compressOldFiles;
        private String datePattern;
    }
    
    /**
     * Simple log tailer implementation
     */
    private static class LogTailer {
        private final String logPath;
        private final Consumer<String> logProcessor;
        private final List<String> recentLines = new ArrayList<>();
        private final int maxRecentLines = 1000;
        
        private volatile boolean running = false;
        private Thread tailerThread;
        private long lastPosition = 0;
        
        public LogTailer(String logPath, Consumer<String> logProcessor) {
            this.logPath = logPath;
            this.logProcessor = logProcessor;
        }
        
        public void start() {
            if (running) {
                return;
            }
            
            running = true;
            tailerThread = new Thread(this::tailLogFile);
            tailerThread.setName("LogTailer-" + Paths.get(logPath).getFileName());
            tailerThread.setDaemon(true);
            tailerThread.start();
        }
        
        public void stop() {
            running = false;
            if (tailerThread != null) {
                tailerThread.interrupt();
                try {
                    tailerThread.join(5000);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }
        
        private void tailLogFile() {
            try {
                Path path = Paths.get(logPath);
                
                // If file doesn't exist, wait for it
                while (!Files.exists(path) && running) {
                    Thread.sleep(1000);
                }
                
                if (!running) {
                    return;
                }
                
                // Start from end of file
                lastPosition = Files.size(path);
                
                while (running) {
                    try {
                        long currentSize = Files.size(path);
                        
                        if (currentSize > lastPosition) {
                            // New content available - simplified reading
                            List<String> lines = Files.readAllLines(path);
                            for (int i = (int) lastPosition; i < lines.size() && running; i++) {
                                String line = lines.get(i);
                                if (!line.isEmpty()) {
                                    processLogLine(line);
                                }
                            }
                            lastPosition = currentSize;
                        }
                        
                        Thread.sleep(1000); // Check every second
                        
                    } catch (IOException e) {
                        log.error("Error reading log file: {}", logPath, e);
                        Thread.sleep(5000); // Wait longer on error
                    }
                }
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (Exception e) {
                log.error("Error in log tailer for: {}", logPath, e);
            }
        }
        
        private void processLogLine(String line) {
            // Add to recent lines
            synchronized (recentLines) {
                recentLines.add(line);
                if (recentLines.size() > maxRecentLines) {
                    recentLines.remove(0);
                }
            }
            
            // Process the line
            if (logProcessor != null) {
                logProcessor.accept(line);
            }
        }
        
        public List<String> getRecentLines(int count) {
            synchronized (recentLines) {
                int start = Math.max(0, recentLines.size() - count);
                return new ArrayList<>(recentLines.subList(start, recentLines.size()));
            }
        }
        
        public long getFileSize() {
            try {
                return Files.size(Paths.get(logPath));
            } catch (IOException e) {
                return 0;
            }
        }
        
        public String getLogPath() {
            return logPath;
        }
    }
}
