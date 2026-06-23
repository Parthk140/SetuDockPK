package com.docker.setudockpk.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.stream.Collectors;

/**
 * Zero-Setup Moby Manager - Provides Docker Desktop/Rancher Desktop-like experience
 * with zero manual configuration required from the user.
 */
@Service
public class ZeroSetupMobyManager {
    
    private static final Logger log = LoggerFactory.getLogger(ZeroSetupMobyManager.class);
    
    // Platform detection
    private final String osName = System.getProperty("os.name").toLowerCase();
    private final boolean isWindows = osName.contains("windows");
    private final boolean isLinux = osName.contains("linux");
    private final boolean isMac = osName.contains("mac");
    
    // Paths
    private final String appDir = System.getProperty("user.dir");
    private final String binDir = Paths.get(appDir, "bin", getPlatformName()).toString();
    private final String configDir = Paths.get(appDir, "config").toString();
    private final String dataDir = Paths.get(appDir, "data").toString();
    private final String logDir = Paths.get(appDir, "logs").toString();
    
    // Process management
    private Process containerdProcess;
    private Process dockerdProcess;
    private ScheduledExecutorService processMonitor;
    private boolean servicesStarted = false;
    
    // Configuration
    private final Map<String, String> config = new HashMap<>();
    
    public ZeroSetupMobyManager() {
        initializeDirectories();
        loadConfiguration();
    }
    
    /**
     * Main entry point - starts the complete Moby stack with zero setup
     */
    public boolean startMobyStack() {
        try {
            log.info(" Starting SetuDockPK with zero-setup Moby stack...");
            
            // Phase 1: Platform preparation
            if (!preparePlatform()) {
                log.error(" Platform preparation failed");
                return false;
            }
            
            // Phase 2: Binary preparation
            if (!prepareBinaries()) {
                log.error(" Binary preparation failed");
                return false;
            }
            
            // Phase 3: Service startup
            if (!startServices()) {
                log.error(" Service startup failed");
                return false;
            }
            
            // Phase 4: Process supervision
            startProcessSupervision();
            
            log.info(" SetuDockPK Moby stack started successfully!");
            servicesStarted = true;
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start Moby stack: " + e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * Phase 1: Platform preparation
     */
    private boolean preparePlatform() {
        log.info(" Phase 1: Preparing platform...");
        
        if (isWindows) {
            return prepareWindowsPlatform();
        } else if (isLinux) {
            return prepareLinuxPlatform();
        } else if (isMac) {
            return prepareMacPlatform();
        } else {
            log.error(" Unsupported platform: " + osName);
            return false;
        }
    }
    
    private boolean prepareWindowsPlatform() {
        log.info("🪟 Preparing Windows WSL2 platform...");
        
        try {
            // Check if WSL2 is available
            Process wslCheck = new ProcessBuilder("wsl", "--version").start();
            int exitCode = wslCheck.waitFor();
            
            if (exitCode != 0) {
                log.info(" WSL2 not found, installing...");
                return installWSL2();
            }
            
            // Check if Ubuntu is installed
            Process ubuntuCheck = new ProcessBuilder("wsl", "-l", "-v").start();
            String output = new String(ubuntuCheck.getInputStream().readAllBytes());
            
            if (!output.contains("Ubuntu")) {
                log.info(" Ubuntu not found, installing...");
                return installUbuntu();
            }
            
            // Setup WSL2 environment
            return setupWSL2Environment();
            
        } catch (Exception e) {
            log.error(" Windows platform preparation failed: " + e.getMessage());
            return false;
        }
    }
    
    private boolean prepareLinuxPlatform() {
        log.info("🐧 Preparing Linux platform...");
        
        try {
            // Create docker group
            runCommand("sudo", "groupadd", "-f", "docker");
            
            // Add current user to docker group
            String currentUser = System.getProperty("user.name");
            runCommand("sudo", "usermod", "-aG", "docker", currentUser);
            
            // Setup directories
            runCommand("sudo", "mkdir", "-p", "/var/lib/setudockpk");
            runCommand("sudo", "mkdir", "-p", "/var/log/setudockpk");
            runCommand("sudo", "mkdir", "-p", "/run/containerd");
            
            // Set permissions
            runCommand("sudo", "chown", "-R", currentUser + ":" + currentUser, "/var/lib/setudockpk");
            runCommand("sudo", "chown", "-R", currentUser + ":" + currentUser, "/var/log/setudockpk");
            
            return true;
            
        } catch (Exception e) {
            log.error(" Linux platform preparation failed: " + e.getMessage());
            return false;
        }
    }
    
    private boolean prepareMacPlatform() {
        log.info("🍎 macOS platform not supported by SetuDockPK");
        return false;
    }
    
    /**
     * Phase 2: Binary preparation
     */
    private boolean prepareBinaries() {
        log.info(" Phase 2: Preparing Moby binaries...");
        
        try {
            // Copy binaries to platform-specific location
            if (isWindows) {
                return copyBinariesToWSL2();
            } else if (isLinux) {
                return copyBinariesToLinux();
            } else if (isMac) {
                return false; // macOS not supported
            }
            
            return false;
            
        } catch (Exception e) {
            log.error(" Binary preparation failed: " + e.getMessage());
            return false;
        }
    }
    
    private boolean copyBinariesToWSL2() {
        log.info(" Copying binaries to WSL2...");
        
        try {
            File binDirFile = new File(binDir);
            if (!binDirFile.exists()) {
                log.error(" Binaries directory not found: " + binDir);
                return false;
            }
            
            // Copy each binary to WSL2
            for (File binary : binDirFile.listFiles()) {
                if (binary.isFile() && binary.canExecute()) {
                    String binaryName = binary.getName();
                    log.info(" Copying " + binaryName + "...");
                    
                    // Copy to WSL2
                    runWSLCommand("cp", "/mnt/c/SetuDockPK/bin/linux/" + binaryName, "/var/lib/setudockpk/bin/");
                    runWSLCommand("chmod", "+x", "/var/lib/setudockpk/bin/" + binaryName);
                }
            }
            
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to copy binaries to WSL2: " + e.getMessage());
            return false;
        }
    }
    
    private boolean copyBinariesToLinux() {
        log.info(" Copying binaries to Linux...");
        
        try {
            // Copy binaries to system location
            runCommand("sudo", "cp", binDir + "/*", "/var/lib/setudockpk/bin/");
            runCommand("sudo", "chmod", "+x", "/var/lib/setudockpk/bin/*");
            
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to copy binaries to Linux: " + e.getMessage());
            return false;
        }
    }
    
    
    /**
     * Phase 3: Service startup
     */
    private boolean startServices() {
        log.info(" Phase 3: Starting Moby services...");
        
        try {
            // Start containerd
            if (!startContainerd()) {
                log.error(" Failed to start containerd");
                return false;
            }
            
            // Wait for containerd to be ready
            if (!waitForContainerd()) {
                log.error(" Containerd failed to become ready");
                return false;
            }
            
            // Start dockerd
            if (!startDockerd()) {
                log.error(" Failed to start dockerd");
                return false;
            }
            
            // Wait for dockerd to be ready
            if (!waitForDockerd()) {
                log.error(" Dockerd failed to become ready");
                return false;
            }
            
            return true;
            
        } catch (Exception e) {
            log.error(" Service startup failed: " + e.getMessage());
            return false;
        }
    }
    
    private boolean startContainerd() {
        log.info(" Starting containerd...");
        
        try {
            String containerdBinary = getContainerdBinary();
            String containerdConfig = getContainerdConfig();
            
            ProcessBuilder pb = new ProcessBuilder(containerdBinary, "--config", containerdConfig);
            pb.redirectOutput(new File(logDir, "containerd.log"));
            pb.redirectError(new File(logDir, "containerd.log"));
            
            containerdProcess = pb.start();
            
            // Store PID
            storePID("containerd", containerdProcess.pid());
            
            log.info(" Containerd started with PID: " + containerdProcess.pid());
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start containerd: " + e.getMessage());
            return false;
        }
    }
    
    private boolean startDockerd() {
        log.info(" Starting dockerd...");
        
        try {
            String dockerdBinary = getDockerdBinary();
            String dockerdConfig = getDockerdConfig();
            
            ProcessBuilder pb = new ProcessBuilder(dockerdBinary, "--config-file", dockerdConfig);
            pb.redirectOutput(new File(logDir, "dockerd.log"));
            pb.redirectError(new File(logDir, "dockerd.log"));
            
            dockerdProcess = pb.start();
            
            // Store PID
            storePID("dockerd", dockerdProcess.pid());
            
            log.info(" Dockerd started with PID: " + dockerdProcess.pid());
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start dockerd: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Phase 4: Process supervision
     */
    private void startProcessSupervision() {
        log.info(" Phase 4: Starting process supervision...");
        
        processMonitor = Executors.newScheduledThreadPool(1);
        processMonitor.scheduleAtFixedRate(() -> {
            try {
                monitorProcesses();
            } catch (Exception e) {
                log.error(" Process monitoring error: " + e.getMessage());
            }
        }, 5, 5, TimeUnit.SECONDS);
        
        log.info(" Process supervision started");
    }
    
    private void monitorProcesses() {
        if (!servicesStarted) return;
        
        // Check containerd
        if (containerdProcess != null && !containerdProcess.isAlive()) {
            log.warn(" Containerd process died, restarting...");
            startContainerd();
        }
        
        // Check dockerd
        if (dockerdProcess != null && !dockerdProcess.isAlive()) {
            log.warn(" Dockerd process died, restarting...");
            startDockerd();
        }
        
        // Check socket availability
        if (!isDockerSocketAvailable()) {
            log.warn(" Docker socket not available, checking services...");
            // Additional health checks can be added here
        }
    }
    
    /**
     * Utility methods
     */
    private void initializeDirectories() {
        try {
            Files.createDirectories(Paths.get(binDir));
            Files.createDirectories(Paths.get(configDir));
            Files.createDirectories(Paths.get(dataDir));
            Files.createDirectories(Paths.get(logDir));
        } catch (IOException e) {
            log.error(" Failed to create directories: " + e.getMessage());
        }
    }
    
    private void loadConfiguration() {
        config.put("containerd.socket", "/run/containerd/containerd.sock");
        config.put("docker.socket", "/var/run/docker.sock");
        config.put("docker.tcp", "tcp://localhost:2375");
        config.put("storage.driver", "overlay2");
        config.put("log.level", "info");
    }
    
    private String getPlatformName() {
        if (isWindows) return "windows";
        if (isLinux) return "linux";
        if (isMac) return "darwin";
        return "unknown";
    }
    
    private String getContainerdBinary() {
        if (isWindows) {
            return "wsl";
        } else if (isLinux) {
            return "/var/lib/setudockpk/bin/containerd";
        } else if (isMac) {
            return "limactl shell setudockpk /var/lib/setudockpk/bin/containerd";
        }
        return null;
    }
    
    private String getDockerdBinary() {
        if (isWindows) {
            return "wsl";
        } else if (isLinux) {
            return "/var/lib/setudockpk/bin/dockerd";
        } else if (isMac) {
            return "limactl shell setudockpk /var/lib/setudockpk/bin/dockerd";
        }
        return null;
    }
    
    private String getContainerdConfig() {
        return "/var/lib/setudockpk/config/containerd.toml";
    }
    
    private String getDockerdConfig() {
        return "/var/lib/setudockpk/config/dockerd.json";
    }
    
    private boolean waitForContainerd() {
        log.info(" Waiting for containerd to be ready...");
        
        for (int i = 0; i < 30; i++) {
            if (isContainerdSocketAvailable()) {
                log.info(" Containerd is ready");
                return true;
            }
            
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        log.error(" Containerd failed to become ready within 30 seconds");
        return false;
    }
    
    private boolean waitForDockerd() {
        log.info(" Waiting for dockerd to be ready...");
        
        for (int i = 0; i < 30; i++) {
            if (isDockerSocketAvailable()) {
                log.info(" Dockerd is ready");
                return true;
            }
            
            try {
                Thread.sleep(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        log.error(" Dockerd failed to become ready within 30 seconds");
        return false;
    }
    
    private boolean isContainerdSocketAvailable() {
        try {
            if (isWindows) {
                return runWSLCommand("test", "-S", "/run/containerd/containerd.sock") == 0;
            } else if (isLinux) {
                return Files.exists(Paths.get("/run/containerd/containerd.sock"));
            } else if (isMac) {
                return runCommand("limactl", "shell", "setudockpk", "test", "-S", "/run/containerd/containerd.sock") == 0;
            }
        } catch (Exception e) {
            log.debug("Containerd socket check failed: " + e.getMessage());
        }
        return false;
    }
    
    private boolean isDockerSocketAvailable() {
        try {
            if (isWindows) {
                return runWSLCommand("test", "-S", "/var/run/docker.sock") == 0;
            } else if (isLinux) {
                return Files.exists(Paths.get("/var/run/docker.sock"));
            } else if (isMac) {
                return runCommand("limactl", "shell", "setudockpk", "test", "-S", "/var/run/docker.sock") == 0;
            }
        } catch (Exception e) {
            log.debug("Docker socket check failed: " + e.getMessage());
        }
        return false;
    }
    
    private void storePID(String service, long pid) {
        try {
            String pidFile = Paths.get(dataDir, service + ".pid").toString();
            Files.write(Paths.get(pidFile), String.valueOf(pid).getBytes());
        } catch (IOException e) {
            log.warn(" Failed to store PID for " + service + ": " + e.getMessage());
        }
    }
    
    private int runCommand(String... command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        
        Process process = pb.start();
        return process.waitFor();
    }
    
    private int runWSLCommand(String... command) throws Exception {
        String[] wslCommand = new String[command.length + 2];
        wslCommand[0] = "wsl";
        wslCommand[1] = "-u";
        wslCommand[2] = "root";
        System.arraycopy(command, 0, wslCommand, 3, command.length);
        
        return runCommand(wslCommand);
    }
    
    // Placeholder methods for platform-specific setup
    private boolean installWSL2() { return true; }
    private boolean installUbuntu() { return true; }
    private boolean setupWSL2Environment() { return true; }
    
    /**
     * Cleanup and shutdown
     */
    public void shutdown() {
        log.info("🛑 Shutting down SetuDockPK Moby stack...");
        
        if (processMonitor != null) {
            processMonitor.shutdown();
        }
        
        if (dockerdProcess != null && dockerdProcess.isAlive()) {
            dockerdProcess.destroy();
        }
        
        if (containerdProcess != null && containerdProcess.isAlive()) {
            containerdProcess.destroy();
        }
        
        servicesStarted = false;
        log.info(" SetuDockPK Moby stack shutdown complete");
    }
}
