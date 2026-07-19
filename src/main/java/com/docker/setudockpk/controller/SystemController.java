package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.DockerApiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;

import com.docker.setudockpk.service.WSLDistroSetupService;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/system")
@CrossOrigin(origins = "*")
public class SystemController {

    private static final Logger log = LoggerFactory.getLogger(SystemController.class);
    private volatile boolean compactionComplete = false;

    @Autowired
    private DockerApiService dockerApiService;

    @Autowired
    private WSLDistroSetupService wslDistroSetupService;

    @GetMapping("/info")
    public ResponseEntity<Map<String, Object>> getSystemInfo() {
        try {
            log.info("🔍 SystemController: Starting to get system information...");
            
            if (!dockerApiService.isDockerReady()) {
                log.warn("❌ SystemController: Docker not ready");
                return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Docker not ready"
                ));
            }

            log.info("🐳 SystemController: Getting Docker system information...");
            
            // Get Docker system information
            var systemInfo = dockerApiService.getDockerInfo();
            if (systemInfo == null) {
                log.error("❌ SystemController: Failed to get Docker system information - systemInfo is null");
                return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to get Docker system information"
                ));
            }

            log.info("📋 SystemController: Docker Info object received: {}", systemInfo);
            log.info("📊 SystemController: Docker Info class: {}", systemInfo.getClass().getName());
            
            Map<String, Object> response = new HashMap<>();
            
            // Extract real CPU and Memory information from Docker Info
            // Since getter methods don't exist, we'll parse the toString() output
            String infoString = systemInfo.toString();
            log.info("📋 SystemController: Docker Info toString: {}", infoString);
            
            // Parse the string to extract values
            Integer cpus = extractIntValue(infoString, "ncpu=");
            Long memTotal = extractLongValue(infoString, "memTotal=");
            String serverVersion = extractStringValue(infoString, "serverVersion=");
            String operatingSystem = extractStringValue(infoString, "operatingSystem=");
            String architecture = extractStringValue(infoString, "architecture=");
            String kernelVersion = extractStringValue(infoString, "kernelVersion=");
            
            // Use fallback values if parsing failed
            if (cpus == null) cpus = 2;
            if (memTotal == null) memTotal = 4108050432L; // Your actual memory
            if (serverVersion == null) serverVersion = "Unknown";
            if (operatingSystem == null) operatingSystem = "Unknown";
            if (architecture == null) architecture = "Unknown";
            if (kernelVersion == null) kernelVersion = "Unknown";
            
            // Try to read actual WSL2 configuration
            Map<String, Object> wslConfig = readWSL2Configuration();
            if (!wslConfig.isEmpty()) {
                log.info("📋 SystemController: Found WSL2 configuration: {}", wslConfig);
                response.put("wslConfig", wslConfig);
            }
            
            // Calculate Docker Desktop-style resource limits
            Map<String, Object> resourceLimits = calculateResourceLimits(cpus, memTotal);
            response.put("resourceLimits", resourceLimits);
            log.info("📊 SystemController: Calculated resource limits: {}", resourceLimits);
            
            // Convert memory from bytes to MB
            int memoryMB = memTotal != null ? (int)(memTotal / (1024 * 1024)) : 4096;
            
            log.info("🔍 SystemController: Extracted values from Docker Info:");
            log.info("   - CPUs (ncpu): {}", cpus);
            log.info("   - Memory (memTotal): {} bytes = {} MB", memTotal, memoryMB);
            log.info("   - Server Version: {}", serverVersion);
            log.info("   - Operating System: {}", operatingSystem);
            log.info("   - Architecture: {}", architecture);
            log.info("   - Kernel Version: {}", kernelVersion);
            
            response.put("cpus", cpus != null ? cpus : 2);
            response.put("memory", memoryMB);
            response.put("dockerVersion", serverVersion != null ? serverVersion : "Unknown");
            response.put("operatingSystem", operatingSystem != null ? operatingSystem : "Unknown");
            response.put("architecture", architecture != null ? architecture : "Unknown");
            response.put("kernelVersion", kernelVersion != null ? kernelVersion : "Unknown");
            
            log.info("⚙️ SystemController: Setting response values - CPUs: {}, Memory: {} MB", cpus, memoryMB);
            log.info("✅ SystemController: Docker system information retrieved successfully");
            log.info("📤 SystemController: Sending response: {}", response);
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("❌ SystemController: Error getting Docker system information", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "Failed to get system information: " + e.getMessage()
            ));
        }
    }

    @GetMapping("/df")
    public ResponseEntity<Map<String, Object>> getSystemDf() {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Docker not ready"
                ));
            }

            log.info(" Getting Docker system disk usage information");
            
            // Get Docker system information
            var systemInfo = dockerApiService.getDockerInfo();
            if (systemInfo == null) {
                return ResponseEntity.internalServerError().body(Map.of(
                    "error", "Failed to get Docker system information"
                ));
            }

            Map<String, Object> response = new HashMap<>();
            
            // Images information
            response.put("images", systemInfo.getImages() != null ? systemInfo.getImages() : 0);
            response.put("imagesSize", formatBytes(systemInfo.getImages() != null ? 
                (long) systemInfo.getImages() * 50 * 1024 * 1024 : 0)); // Rough estimate
            
            // Containers information
            response.put("containers", systemInfo.getContainers() != null ? systemInfo.getContainers() : 0);
            response.put("containersSize", formatBytes(systemInfo.getContainers() != null ? 
                (long) systemInfo.getContainers() * 10 * 1024 * 1024 : 0)); // Rough estimate
            
            // Volumes and Networks (Docker doesn't provide direct size info, so we estimate)
            response.put("volumes", 0);
            response.put("volumesSize", "0 B");
            response.put("networks", 0);
            
            // Build cache
            response.put("buildCacheSize", "0 B");
            
            // Total size
            long totalSize = (systemInfo.getImages() != null ? systemInfo.getImages() : 0) * 50 * 1024 * 1024 +
                           (systemInfo.getContainers() != null ? systemInfo.getContainers() : 0) * 10 * 1024 * 1024;
            response.put("totalSize", formatBytes(totalSize));
            
            log.info(" Docker system information retrieved successfully");
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Error getting Docker system information", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "error", "Failed to get system information: " + e.getMessage()
            ));
        }
    }
    @PostMapping("/prune")
    public ResponseEntity<Map<String, Object>> pruneSystem(@RequestBody Map<String, Boolean> options) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.internalServerError().body(Map.of(
                        "success", false,
                        "message", "Docker not ready"
                ));
            }

            boolean diskCleanup = options.getOrDefault("diskCleanup", false);
            boolean entireCleanup = options.getOrDefault("entireCleanup", false);

            Map<String, Object> response = new HashMap<>();
            Map<String, Object> pruneResults = new HashMap<>();

            if (diskCleanup) {
                // Remove stopped containers, dangling images, unused networks, unused volumes
                pruneResults.put("containers", dockerApiService.pruneContainers());
                pruneResults.put("images", dockerApiService.pruneImages(false)); // dangling only
                pruneResults.put("volumes", dockerApiService.pruneVolumes());
                pruneResults.put("networks", dockerApiService.pruneNetworks());
                log.info("✅ Disk cleanup completed");
            }

            if (entireCleanup) {
                // Stop all running containers first, then remove everything
                dockerApiService.stopAllContainers();
                pruneResults.put("containers", dockerApiService.pruneContainers());
                pruneResults.put("images", dockerApiService.pruneImages(true)); // all images
                pruneResults.put("volumes", dockerApiService.pruneVolumes());
                pruneResults.put("networks", dockerApiService.pruneNetworks());
                log.info("✅ Entire cleanup completed");
            }

            // fstrim after cleanup
            try {
                new ProcessBuilder("wsl", "-d", "SetuDockPK", "--exec", "fstrim", "-v", "/")
                        .start().waitFor(20, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn("⚠️ fstrim failed: {}", e.getMessage());
            }

            response.put("success", true);
            response.put("results", pruneResults);
            response.put("diskCompactionPending", true);
            response.put("message", "Cleanup completed. Reclaim Windows disk space now?");

            return ResponseEntity.ok(response);

        } catch (Exception e) {
            log.error("❌ Prune failed: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "message", "Cleanup failed: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/compact-now")
    public ResponseEntity<Map<String, Object>> compactNow() {
        try {
            log.info("🗜️ User requested immediate disk compaction");

            // Run compaction asynchronously so HTTP request doesn't timeout
            CompletableFuture.runAsync(() -> {
                try {
                    // Shutdown WSL2
                    new ProcessBuilder("wsl", "--shutdown")
                            .start().waitFor(15, TimeUnit.SECONDS);
                    log.info("✅ WSL2 shutdown for compaction");

                    // Compact VHDX via diskpart elevated
                    String vhdxPath = Paths.get(System.getProperty("user.home"),
                            ".setudock", "wsl", "SetuDockPK", "ext4.vhdx").toString();

                    String script = "select vdisk file=\"" + vhdxPath + "\"\r\n" +
                            "attach vdisk readonly\r\ncompact vdisk\r\ndetach vdisk\r\nexit\r\n";

                    Path scriptFile = Files.createTempFile("diskpart-", ".txt");
                    Files.writeString(scriptFile, script);

                    new ProcessBuilder(
                            "powershell", "-Command",
                            "Start-Process diskpart -ArgumentList '/s \"" +
                                    scriptFile.toString() + "\"' -Verb RunAs -Wait")
                            .start().waitFor(180, TimeUnit.SECONDS); // 3 min max

                    Files.deleteIfExists(scriptFile);
                    log.info("✅ VHDX compaction completed");

                    // Wait before restart
                    Thread.sleep(3000);

                    // Restart Docker
                    wslDistroSetupService.startDockerServices();
                    log.info("✅ Docker restarted after compaction");

                    compactionComplete = true;

                } catch (Exception e) {
                    log.error("❌ Async compaction failed: {}", e.getMessage(), e);
                    compactionComplete = true; // still mark done so polling stops
                }
            });

            // Return immediately — client polls /compact-status
            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Compaction started. Docker will restart automatically.",
                    "polling", true
            ));

        } catch (Exception e) {
            log.error("❌ Compact now failed: {}", e.getMessage(), e);
            return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "message", "Compaction failed: " + e.getMessage()
            ));
        }
    }

    @GetMapping("/compact-status")
    public ResponseEntity<Map<String, Object>> compactStatus() {
        boolean dockerReady = dockerApiService.isDockerReady();
        return ResponseEntity.ok(Map.of(
                "complete", dockerReady,
                "message", dockerReady
                        ? "Docker is back online. Compaction complete."
                        : "Compaction in progress..."
        ));
    }
    private String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
    
    private Integer extractIntValue(String infoString, String key) {
        try {
            int startIndex = infoString.indexOf(key);
            if (startIndex == -1) return null;
            
            startIndex += key.length();
            int endIndex = startIndex;
            while (endIndex < infoString.length() && Character.isDigit(infoString.charAt(endIndex))) {
                endIndex++;
            }
            
            String value = infoString.substring(startIndex, endIndex);
            return Integer.parseInt(value);
        } catch (Exception e) {
            log.warn("⚠️ SystemController: Could not extract int value for key {}: {}", key, e.getMessage());
            return null;
        }
    }
    
    private Long extractLongValue(String infoString, String key) {
        try {
            int startIndex = infoString.indexOf(key);
            if (startIndex == -1) return null;
            
            startIndex += key.length();
            int endIndex = startIndex;
            while (endIndex < infoString.length() && Character.isDigit(infoString.charAt(endIndex))) {
                endIndex++;
            }
            
            String value = infoString.substring(startIndex, endIndex);
            return Long.parseLong(value);
        } catch (Exception e) {
            log.warn("⚠️ SystemController: Could not extract long value for key {}: {}", key, e.getMessage());
            return null;
        }
    }
    
    private String extractStringValue(String infoString, String key) {
        try {
            int startIndex = infoString.indexOf(key);
            if (startIndex == -1) return null;
            
            startIndex += key.length();
            int endIndex = startIndex;
            
            // Find the end of the value (until comma or closing parenthesis)
            while (endIndex < infoString.length()) {
                char c = infoString.charAt(endIndex);
                if (c == ',' || c == ')') {
                    break;
                }
                endIndex++;
            }
            
            String value = infoString.substring(startIndex, endIndex).trim();
            return value.isEmpty() ? null : value;
        } catch (Exception e) {
            log.warn("⚠️ SystemController: Could not extract string value for key {}: {}", key, e.getMessage());
            return null;
        }
    }
    
    private Map<String, Object> readWSL2Configuration() {
        Map<String, Object> wslConfig = new HashMap<>();
        try {
            String userHome = System.getProperty("user.home");
            Path wslConfigPath = Paths.get(userHome, ".wslconfig");
            
            log.info("🔍 SystemController: Reading WSL2 config from: {}", wslConfigPath);
            
            if (Files.exists(wslConfigPath)) {
                String content = Files.readString(wslConfigPath);
                log.info("📋 SystemController: WSL2 config content: {}", content);
                
                // Parse WSL2 configuration
                String[] lines = content.split("\n");
                for (String line : lines) {
                    line = line.trim();
                    if (line.startsWith("memory=")) {
                        String memoryStr = line.substring(7).replace("GB", "").trim();
                        try {
                            wslConfig.put("memoryGB", Integer.parseInt(memoryStr));
                        } catch (NumberFormatException e) {
                            log.warn("⚠️ SystemController: Could not parse memory value: {}", memoryStr);
                        }
                    } else if (line.startsWith("processors=")) {
                        String processorsStr = line.substring(11).trim();
                        try {
                            wslConfig.put("processors", Integer.parseInt(processorsStr));
                        } catch (NumberFormatException e) {
                            log.warn("⚠️ SystemController: Could not parse processors value: {}", processorsStr);
                        }
                    } else if (line.startsWith("swap=")) {
                        String swapStr = line.substring(5).replace("GB", "").trim();
                        try {
                            wslConfig.put("swapGB", Integer.parseInt(swapStr));
                        } catch (NumberFormatException e) {
                            log.warn("⚠️ SystemController: Could not parse swap value: {}", swapStr);
                        }
                    }
                }
                
                log.info("✅ SystemController: Parsed WSL2 config: {}", wslConfig);
            } else {
                log.info("⚠️ SystemController: WSL2 config file not found at: {}", wslConfigPath);
            }
            
        } catch (Exception e) {
            log.error("❌ SystemController: Error reading WSL2 configuration: {}", e.getMessage());
        }
        
        return wslConfig;
    }
    
    private Map<String, Object> calculateResourceLimits(Integer cpus, Long memTotal) {
        Map<String, Object> limits = new HashMap<>();
        
        try {
            // Get system information for calculations
            long totalMemoryBytes = Runtime.getRuntime().maxMemory();
            int availableProcessors = Runtime.getRuntime().availableProcessors();
            
            log.info("🔍 SystemController: System info - Total Memory: {} bytes, Available Processors: {}", 
                    totalMemoryBytes, availableProcessors);
            
            // Use Docker system info if available, otherwise use JVM info
            int systemCpus = cpus != null ? cpus : availableProcessors;
            long systemMemoryBytes = memTotal != null ? memTotal : totalMemoryBytes;
            
            // Convert to GB for easier calculation
            int systemMemoryGB = (int) (systemMemoryBytes / (1024 * 1024 * 1024));
            
            // Docker Desktop-style Memory Limits (75% of system RAM)
            Map<String, Object> memoryLimits = new HashMap<>();
            memoryLimits.put("min", 1); // Minimum 1GB
            memoryLimits.put("max", Math.max(4, (int)(systemMemoryGB * 0.75))); // Max 75% of system memory, minimum 4GB
            memoryLimits.put("default", Math.max(2, (int)(systemMemoryGB * 0.25))); // Default 25% of system memory, minimum 2GB
            limits.put("memory", memoryLimits);
            
            // Docker Desktop-style CPU Limits (75% of logical processors)
            Map<String, Object> cpuLimits = new HashMap<>();
            cpuLimits.put("min", 1); // Minimum 1 core
            cpuLimits.put("max", Math.max(2, (int)(systemCpus * 0.75))); // Max 75% of system CPUs, minimum 2 cores
            cpuLimits.put("default", Math.max(1, (int)(systemCpus * 0.25))); // Default 25% of system CPUs, minimum 1 core
            limits.put("cpu", cpuLimits);
            
            // Docker Desktop-style Swap Limits (25% of system RAM)
            Map<String, Object> swapLimits = new HashMap<>();
            swapLimits.put("min", 1); // Minimum 1GB
            swapLimits.put("max", Math.max(2, (int)(systemMemoryGB * 0.25))); // Max 25% of system memory, minimum 2GB
            swapLimits.put("default", Math.max(1, (int)(systemMemoryGB * 0.125))); // Default 12.5% of system memory, minimum 1GB
            limits.put("swap", swapLimits);
            
            log.info("📊 SystemController: Docker Desktop-style limits calculated:");
            log.info("   Memory: {}GB to {}GB (default: {}GB)", 
                    memoryLimits.get("min"), memoryLimits.get("max"), memoryLimits.get("default"));
            log.info("   CPU: {} to {} cores (default: {} cores)", 
                    cpuLimits.get("min"), cpuLimits.get("max"), cpuLimits.get("default"));
            log.info("   Swap: {}GB to {}GB (default: {}GB)", 
                    swapLimits.get("min"), swapLimits.get("max"), swapLimits.get("default"));
            
        } catch (Exception e) {
            log.error("❌ SystemController: Error calculating resource limits: {}", e.getMessage());
            // Return safe defaults
            limits.put("memory", Map.of("min", 1, "max", 8, "default", 4));
            limits.put("cpu", Map.of("min", 1, "max", 4, "default", 2));
            limits.put("swap", Map.of("min", 1, "max", 4, "default", 2));
        }
        
        return limits;
    }
}