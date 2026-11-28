package com.docker.setudockpk.supervision;

import com.docker.setudockpk.platform.PlatformDetector;
import com.docker.setudockpk.platform.PlatformManager;
import com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.net.Socket;
import java.net.InetSocketAddress;


/**
 * Process management service for SetuDockPK
 * Handles starting, stopping, and monitoring container runtime processes
 */
@Component
@Slf4j
public class ProcessManager {
    
    private final Map<String, ProcessInfo> processes = new ConcurrentHashMap<>();
    private final PlatformDetector platformDetector;
    private final Map<PlatformDetector.Platform, PlatformManager> platformManagers;
    private ProcessHealthMonitor healthMonitor;
    private RestartManager restartManager;
    private PlatformManager platformManager;
    
    public ProcessManager(PlatformDetector platformDetector,
                         WindowsWSL2PlatformManager windowsManager) {
        this.platformDetector = platformDetector;
        
        // Initialize platform managers
        this.platformManagers = new ConcurrentHashMap<>();
        this.platformManagers.put(PlatformDetector.Platform.WINDOWS_WSL2, windowsManager);
    }
    
    @Autowired
    public void setHealthMonitor(ProcessHealthMonitor healthMonitor) {
        this.healthMonitor = healthMonitor;
        // Start monitoring for unhealthy processes
        startHealthBasedRestartMonitoring();
    }
    
    @Autowired
    public void setRestartManager(RestartManager restartManager) {
        this.restartManager = restartManager;
    }
    
    private void startHealthBasedRestartMonitoring() {
        // This will be called after healthMonitor is set
        // We'll check for unhealthy processes and restart them
        new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(10000); // Check every 10 seconds
                    checkAndRestartUnhealthyProcesses();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }).start();
    }
    
    private void checkAndRestartUnhealthyProcesses() {
        processes.forEach((processName, processInfo) -> {
            ProcessInfo healthInfo = healthMonitor.getProcessInfo(processName);
            if (healthInfo != null && 
                healthInfo.getHealthStatus() == ProcessInfo.HealthStatus.UNHEALTHY &&
                healthInfo.getConsecutiveFailures() >= 3) {
                
                // Check if restart is allowed by policy
                if (restartManager != null && restartManager.canRestart(processName)) {
                    log.warn("Restarting unhealthy process: {}", processName);
                    restartProcess(processName);
                    restartManager.recordRestart(processName);
                } else {
                    log.warn("Restart not allowed for process: {} (policy limits or cooldown)", processName);
                }
            }
        });
    }
    
    private PlatformManager getPlatformManager() {
        if (platformManager == null) {
            PlatformDetector.Platform platform = platformDetector.detectPlatform();
            platformManager = platformManagers.get(platform);
            if (platformManager == null) {
                throw new RuntimeException("No platform manager found for: " + platform);
            }
        }
        return platformManager;
    }
    
    public void startAllProcesses() {
        log.info("Starting all processes...");
        
        // Start containerd first
        if (startContainerd()) {
            // Wait for containerd to be ready
            if (waitForContainerd()) {
                // Start dockerd
                if (startDockerd()) {
                    // Wait for dockerd to be ready
                    if (waitForDockerd()) {
                        log.info("All processes started successfully");
                    } else {
                        log.error("Dockerd failed to become ready");
                    }
                } else {
                    log.warn("Dockerd could not be started - this may be due to WSL2 limitations");
                    log.warn("Containerd is running and available for container operations");
                    log.info("For full Docker support, please install Docker Desktop for Windows");
                }
            } else {
                log.error("Containerd failed to become ready");
            }
        } else {
            log.error("Failed to start containerd");
        }
    }
    
    public void stopAllProcesses() {
        log.info("Stopping all processes...");
        
        // Stop dockerd first
        stopProcess("dockerd");
        
        // Stop containerd
        stopProcess("containerd");
        
        log.info("All processes stopped");
    }
    
    public boolean startContainerd() {
        log.info("Starting containerd...");
        
        try {
            // Verify binary exists before attempting to start
            if (!verifyBinaryExists("containerd")) {
                log.error("Containerd binary not found in WSL2");
                return false;
            }
            
            String binaryPath = getPlatformManager().getBinaryPath("containerd");
            if (binaryPath == null) {
                log.error("Containerd binary path is null");
                return false;
            }
            
            // Create containerd config
            createContainerdConfig();
            
            // For WSL2, also create config in WSL2 filesystem
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                createWSL2ContainerdConfig();
            }
            
            // Start containerd process - handle WSL2 execution properly
            ProcessBuilder pb;
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                // For WSL2, we need to execute the binary inside WSL2
                String wslConfigPath = "/var/lib/setudockpk/config/containerd.toml";
                String distro = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
                if (distro == null || distro.trim().isEmpty()) {
                    log.error("No WSL distribution detected, cannot start containerd");
                    return false;
                }
                pb = new ProcessBuilder(
                    "wsl", "-d", distro, "-u", "root", "--",
                    "/var/lib/setudockpk/bin/containerd",
                    "--config", wslConfigPath
                );
            } else {
                // For native Linux/macOS
                pb = new ProcessBuilder(
                    binaryPath,
                    "--config", getContainerdConfigPath()
                );
            }
            
            // Don't set working directory for WSL2 - let WSL handle path resolution
            if (!(getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager)) {
                // Only set working directory for native platforms
                String workingDir = getPlatformManager().getDataDirectory();
                pb.directory(new File(workingDir));
            }
            
            // Redirect output to log file - use Windows path for WSL2
            String logFile = getPlatformManager().getLogDirectory() + "/containerd.log";
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                logFile = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "logs" + File.separator + "containerd.log";
                // Ensure log directory exists
                Path logDir = Paths.get(logFile).getParent();
                if (!Files.exists(logDir)) {
                    Files.createDirectories(logDir);
                    log.info("Created log directory: {}", logDir);
                }
            }
            pb.redirectOutput(new File(logFile));
            pb.redirectErrorStream(true);
            
            Process process = pb.start();
            
            // Create process info
            ProcessInfo processInfo = ProcessInfo.builder()
                .name("containerd")
                .process(process)
                .pid(process.pid())
                .socketPath(getPlatformManager().getContainerdSocket())
                .configPath(getContainerdConfigPath())
                .logPath(logFile)
                .healthStatus(ProcessInfo.HealthStatus.STARTING)
                .startTime(System.currentTimeMillis())
                .build();
            
            processes.put("containerd", processInfo);
            healthMonitor.registerProcess(processInfo);
            
            log.info("Containerd started with PID: {}", process.pid());
            return true;
            
        } catch (Exception e) {
            log.error("Failed to start containerd", e);
            return false;
        }
    }
    
    public boolean startDockerd() {
        log.info("Starting dockerd...");
        
        try {
            // For WSL2, we'll use Lima VM instead of running Docker directly
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                log.info("Using Lima VM for Docker Engine (WSL2 mode)");
                // Docker will be available via Lima VM, so we consider it "started"
                return true;
            }
            
            // Verify binary exists before attempting to start
            if (!verifyBinaryExists("dockerd")) {
                log.error("Dockerd binary not found");
                return false;
            }
            
            String binaryPath = getPlatformManager().getBinaryPath("dockerd");
            if (binaryPath == null) {
                log.error("Dockerd binary path is null");
                return false;
            }
            
            // Create dockerd config
            createDockerdConfig();
            
            // For WSL2, also create config in WSL2 filesystem
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                createWSL2DockerdConfig();
            }
            
            // Start dockerd process - handle WSL2 execution properly
            ProcessBuilder pb;
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                // For WSL2, we need to execute the binary inside WSL2
                String wslConfigPath = "/var/lib/setudockpk/config/dockerd.json";
                String distro = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
                if (distro == null || distro.trim().isEmpty()) {
                    log.error("No WSL distribution detected, cannot start dockerd");
                    return false;
                }
                pb = new ProcessBuilder(
                    "wsl", "-d", distro, "-u", "root", "--",
                    "/var/lib/setudockpk/bin/dockerd",
                    "--config-file", wslConfigPath
                );
            } else {
                // For native Linux/macOS
                pb = new ProcessBuilder(
                    binaryPath,
                    "--config-file", getDockerdConfigPath()
                );
            }
            
            // Don't set working directory for WSL2 - let WSL handle path resolution
            if (!(getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager)) {
                // Only set working directory for native platforms
                String workingDir = getPlatformManager().getDataDirectory();
                pb.directory(new File(workingDir));
            }
            
            // Redirect output to log file - use Windows path for WSL2
            String logFile = getPlatformManager().getLogDirectory() + "/dockerd.log";
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                logFile = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "logs" + File.separator + "dockerd.log";
                // Ensure log directory exists
                Path logDir = Paths.get(logFile).getParent();
                if (!Files.exists(logDir)) {
                    Files.createDirectories(logDir);
                    log.info("Created log directory: {}", logDir);
                }
            }
            pb.redirectOutput(new File(logFile));
            pb.redirectErrorStream(true);
            
            Process process = pb.start();
            
            // Create process info
            // For WSL2, use TCP socket for health monitoring
            String dockerSocket = getPlatformManager().getDockerSocket();
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                dockerSocket = "tcp://127.0.0.1:2375";
            }
            
            ProcessInfo processInfo = ProcessInfo.builder()
                .name("dockerd")
                .process(process)
                .pid(process.pid())
                .socketPath(dockerSocket)
                .configPath(getDockerdConfigPath())
                .logPath(logFile)
                .healthStatus(ProcessInfo.HealthStatus.STARTING)
                .startTime(System.currentTimeMillis())
                .build();
            
            processes.put("dockerd", processInfo);
            healthMonitor.registerProcess(processInfo);
            
            log.info("Dockerd started with PID: {}", process.pid());
            return true;
            
        } catch (Exception e) {
            log.error("Failed to start dockerd", e);
            return false;
        }
    }
    
    public void stopProcess(String processName) {
        log.info("Stopping process: {}", processName);
        
        ProcessInfo processInfo = processes.get(processName);
        if (processInfo != null && processInfo.getProcess().isAlive()) {
            try {
                // Graceful shutdown
                processInfo.getProcess().destroy();
                
                // Wait for graceful shutdown
                boolean terminated = processInfo.getProcess().waitFor(10, TimeUnit.SECONDS);
                
                if (!terminated) {
                    // Force kill if not terminated
                    log.warn("Process {} did not terminate gracefully, forcing kill", processName);
                    processInfo.getProcess().destroyForcibly();
                    processInfo.getProcess().waitFor(5, TimeUnit.SECONDS);
                }
                
                processInfo.setHealthStatus(ProcessInfo.HealthStatus.STOPPING);
                healthMonitor.unregisterProcess(processName);
                processes.remove(processName);
                
                log.info("Process {} stopped", processName);
                
            } catch (Exception e) {
                log.error("Error stopping process: {}", processName, e);
            }
        }
    }
    
    public ProcessInfo getProcessInfo(String processName) {
        return processes.get(processName);
    }
    
    public List<ProcessInfo> getAllProcesses() {
        return new ArrayList<>(processes.values());
    }
    
    private boolean waitForContainerd() {
        log.info("Waiting for containerd to be ready...");
        
        int maxAttempts = 30;
        int attempt = 0;
        
        while (attempt < maxAttempts) {
            try {
                if (isContainerdReady()) {
                    log.info("Containerd is ready");
                    return true;
                }
                
                Thread.sleep(1000);
                attempt++;
                log.debug("Waiting for containerd... ({}/{})", attempt, maxAttempts);
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        log.error("Containerd did not become ready within timeout");
        return false;
    }
    
    private boolean waitForDockerd() {
        log.info("Waiting for dockerd to be ready...");
        
        int maxAttempts = 30;
        int attempt = 0;
        
        while (attempt < maxAttempts) {
            try {
                if (isDockerdReady()) {
                    log.info("Dockerd is ready");
                    return true;
                }
                
                Thread.sleep(1000);
                attempt++;
                log.debug("Waiting for dockerd... ({}/{})", attempt, maxAttempts);
                
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        
        log.error("Dockerd did not become ready within timeout");
        return false;
    }
    
    private boolean isContainerdReady() {
        try {
            String socketPath = getPlatformManager().getContainerdSocket();
            log.info("Checking containerd readiness at {}", socketPath);
    
            if (socketPath.startsWith("unix://")) {
                String path = socketPath.substring(7);
                
                // For WSL2, check if socket exists inside WSL2
                if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                    String distro = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
                    if (distro != null && !distro.trim().isEmpty()) {
                        ProcessBuilder pb = new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--", "test", "-S", path);
                        Process process = pb.start();
                        int exitCode = process.waitFor();
                        return exitCode == 0;
                    }
                } else {
                    // For native platforms, check local filesystem
                    return Files.exists(Paths.get(path));
                }
            } else if (socketPath.startsWith("tcp://")) {
                String hostPort = socketPath.substring(6);
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress(
                        hostPort.split(":")[0],
                        Integer.parseInt(hostPort.split(":")[1])
                    ), 1000);
                    return true;
                }
            }
            return false;
        } catch (Exception e) {
            log.debug("Containerd readiness check failed", e);
            return false;
        }
    }
    
    private boolean isDockerdReady() {
        try {
            // For WSL2, check the TCP socket that dockerd is actually listening on
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                // Check if dockerd is listening on TCP port 2375
                try (Socket socket = new Socket()) {
                    socket.connect(new InetSocketAddress("127.0.0.1", 2375), 1000);
                    return true;
                }
            } else {
                // For other platforms, check the configured socket
                String socketPath = getPlatformManager().getDockerSocket();
                if (socketPath.startsWith("unix://")) {
                    String path = socketPath.substring(7);
                    return Files.exists(Paths.get(path));
                } else if (socketPath.startsWith("tcp://")) {
                    // For TCP, assume ready if process is running
                    return getPlatformManager().isProcessRunning("dockerd");
                }
            }
            return false;
        } catch (Exception e) {
            log.debug("Dockerd readiness check failed", e);
            return false;
        }
    }
    
    private void createContainerdConfig() {
        try {
            String configPath = getContainerdConfigPath();
            
            // Ensure the config directory exists
            Path configDir = Paths.get(configPath).getParent();
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
                log.info("Created config directory: {}", configDir);
            }
            // Use WSL2 paths for the actual data storage
            String dataDir = getPlatformManager().getDataDirectory();
            String binDir = getPlatformManager().getDataDirectory() + "/bin";
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                dataDir = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getWSL2DataDirectory();
                binDir = dataDir + "/bin";
            }
            
            String config = String.format("""
                version = 2
                root = "%s/containerd"
                state = "/run/containerd"
                
                [grpc]
                  address = "%s"
                  uid = 0
                  gid = 0
                
                [ttrpc]
                  address = "/run/containerd/containerd-ttrpc.sock"
                  uid = 0
                  gid = 0
                
                [plugins."io.containerd.grpc.v1.cri"]
                  [plugins."io.containerd.grpc.v1.cri".containerd]
                    [plugins."io.containerd.grpc.v1.cri".containerd.runtimes]
                      [plugins."io.containerd.grpc.v1.cri".containerd.runtimes.runc]
                        runtime_type = "io.containerd.runc.v2"
                        [plugins."io.containerd.grpc.v1.cri".containerd.runtimes.runc.options]
                          BinaryName = "%s/runc"
                """,
                dataDir,
                getPlatformManager().getContainerdSocket().replace("unix://", "").replace("tcp://", ""),
                binDir
            );
            
            Files.writeString(Paths.get(configPath), config);
            log.debug("Containerd config created: {}", configPath);
            
        } catch (Exception e) {
            log.error("Failed to create containerd config", e);
            throw new RuntimeException("Containerd config creation failed", e);
        }
    }
    
    private void createDockerdConfig() {
        try {
            String configPath = getDockerdConfigPath();
    
            // Ensure the config directory exists
            Path configDir = Paths.get(configPath).getParent();
            if (!Files.exists(configDir)) {
                Files.createDirectories(configDir);
                log.info("Created config directory: {}", configDir);
            }
    
            String dataDir = getPlatformManager().getDataDirectory();
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                dataDir = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager())
                        .getWSL2DataDirectory();
            }
    
            String hostsConfig = "[\"" + getPlatformManager().getDockerSocket() + "\"]";
    
            // Get containerd socket path without unix:// prefix for dockerd
            String containerdSocket = getPlatformManager().getContainerdSocket();
            if (containerdSocket.startsWith("unix://")) {
                containerdSocket = containerdSocket.substring(7);
            }
            
            String config = String.format("""
                    {
                      "hosts": %s,
                      "containerd": "%s",
                      "storage-driver": "overlay2",
                      "iptables": false,
                      "bridge": "none",
                      "userland-proxy": false,
                      "data-root": "%s/docker",
                      "exec-root": "/var/run/setudockpk",
                      "pidfile": "/var/run/setudockpk/dockerd.pid"
                    }
                    """,
                    hostsConfig,
                    containerdSocket,
                    dataDir
            );
    
            Files.writeString(Paths.get(configPath), config);
            log.debug("Dockerd config created: {}", configPath);
    
        } catch (Exception e) {
            log.error("Failed to create dockerd config", e);
            throw new RuntimeException("Dockerd config creation failed", e);
        }
    }
    
    private void copyFileToWSL2(String distro, String wslPath, String content) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(
            "wsl", "-d", distro, "-u", "root", "--", "tee", wslPath
        );
        Process process = pb.start();
    
        // Write content directly to stdin of WSL process
        try (var writer = new java.io.OutputStreamWriter(process.getOutputStream())) {
            writer.write(content);
        }
    
        int exitCode = process.waitFor();
        if (exitCode == 0) {
            log.info("Successfully copied file to WSL2: {}", wslPath);
            
            // Read back and print the file content to verify it was copied correctly
            ProcessBuilder readFilePb = new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--", "cat", wslPath);
            Process readFileProcess = readFilePb.start();
            
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(readFileProcess.getInputStream()))) {
                StringBuilder actualFileContent = new StringBuilder();
                String line;
                while ((line = reader.readLine()) != null) {
                    actualFileContent.append(line).append("\n");
                }
                log.info("=== WSL2 file content: {} ===", wslPath);
                log.info("{}", actualFileContent.toString());
                log.info("=== End of WSL2 file content: {} ===", wslPath);
            }
            
            int readExitCode = readFileProcess.waitFor();
            if (readExitCode != 0) {
                log.warn("Failed to read back WSL2 file: {} (exit code: {})", wslPath, readExitCode);
            }
        } else {
            log.error("Failed to copy file to WSL2: {} (exit code: {})", wslPath, exitCode);
        }
    }
    
    private void createWSL2ContainerdConfig() {
        try {
            String distro = ((WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
            if (distro == null || distro.trim().isEmpty()) {
                log.error("No WSL distribution detected, cannot create containerd config");
                return;
            }
    
            // Load template from resources
            String configContent;
            try (var inputStream = getClass().getClassLoader().getResourceAsStream("containerd.toml")) {
                if (inputStream == null) {
                    log.error("containerd.toml not found in resources");
                    return;
                }
                configContent = new String(inputStream.readAllBytes());
            }
    
            // Ensure dir exists
            new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--",
                "mkdir", "-p", "/var/lib/setudockpk/config").start().waitFor();
    
            copyFileToWSL2(distro, "/var/lib/setudockpk/config/containerd.toml", configContent);
    
        } catch (Exception e) {
            log.error("Failed to create WSL2 containerd config", e);
        }
    }
    
    private void createWSL2DockerdConfig() {
        try {
            String distro = ((WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
            if (distro == null || distro.trim().isEmpty()) {
                log.error("No WSL distribution detected, cannot create dockerd config");
                return;
            }
    
            String configContent = String.format("""
                {
                  "hosts": ["tcp://127.0.0.1:2375", "unix:///var/run/docker.sock"],
                  "data-root": "%s/docker",
                  "exec-root": "/var/run/setudockpk",
                  "pidfile": "/var/run/setudockpk/dockerd.pid",
                  "containerd": "%s",
                  "live-restore": true,
                  "log-driver": "json-file",
                  "log-opts": {
                    "max-size": "10m",
                    "max-file": "3"
                  },
                  "storage-driver": "overlay2",
                  "iptables": false,
                  "bridge": "none"
                }
                """, ((WindowsWSL2PlatformManager) getPlatformManager()).getWSL2DataDirectory(), "/run/containerd/containerd.sock");
    
            new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--",
                "mkdir", "-p", "/var/lib/setudockpk/config").start().waitFor();
    
            copyFileToWSL2(distro, "/var/lib/setudockpk/config/dockerd.json", configContent);
    
        } catch (Exception e) {
            log.error("Failed to create WSL2 dockerd config", e);
        }
    }
    
    private boolean canDockerRunInWSL2() {
        try {
            String distro = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
            if (distro == null || distro.trim().isEmpty()) {
                log.warn("No WSL distribution detected, cannot check Docker compatibility");
                return false;
            }
            
            // Try to run dockerd --version to see if it works
            ProcessBuilder pb = new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--", 
                "/var/lib/setudockpk/bin/dockerd", "--version");
            Process process = pb.start();
            
            // Wait for process to complete with timeout
            boolean finished = process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS);
            if (!finished) {
                process.destroyForcibly();
                log.debug("Dockerd version check timed out");
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                log.debug("Dockerd can run in WSL2");
                return true;
            } else {
                log.debug("Dockerd cannot run in WSL2 (exit code: {})", exitCode);
                return false;
            }
        } catch (Exception e) {
            log.debug("Failed to check Docker compatibility in WSL2", e);
            return false;
        }
    }
    
    private boolean verifyBinaryExists(String binaryName) {
        try {
            if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
                // For WSL2, check if binary exists in WSL2 filesystem
                String checkCommand = String.format("test -f /var/lib/setudockpk/bin/%s && echo 'EXISTS'", binaryName);
                String distro = ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).getDetectedWSLDistro();
                if (distro == null || distro.trim().isEmpty()) {
                    log.warn("No WSL distribution detected, cannot verify binary existence");
                    return false;
                }
                ProcessBuilder pb = new ProcessBuilder("wsl", "-d", distro, "-u", "root", "--", "bash", "-c", checkCommand);
                Process process = pb.start();
                
                // Read output
                try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))) {
                    String line = reader.readLine();
                    boolean exists = "EXISTS".equals(line);
                    if (!exists) {
                        log.warn("Binary {} not found in WSL2, attempting to deploy...", binaryName);
                        // Trigger binary deployment
                        ((com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) getPlatformManager()).deployBinaries();
                        // Check again
                        process = pb.start();
                        try (var reader2 = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()))) {
                            line = reader2.readLine();
                            exists = "EXISTS".equals(line);
                        }
                    }
                    return exists;
                }
            } else {
                // For native platforms, check local filesystem
                String binaryPath = getPlatformManager().getBinaryPath(binaryName);
                return new File(binaryPath).exists();
            }
        } catch (Exception e) {
            log.error("Error verifying binary existence: {}", binaryName, e);
            return false;
        }
    }
    
    private String getContainerdConfigPath() {
        String configDir = getPlatformManager().getDataDirectory() + File.separator + "config";
        if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
            configDir = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "config";
        }
        String configPath = configDir + File.separator + "containerd.toml";
        log.info("Containerd config path: {}", configPath);
        return configPath;
    }
    
    private String getDockerdConfigPath() {
        String configDir = getPlatformManager().getDataDirectory() + File.separator + "config";
        if (getPlatformManager() instanceof com.docker.setudockpk.platform.impl.WindowsWSL2PlatformManager) {
            configDir = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "config";
        }
        String configPath = configDir + File.separator + "dockerd.json";
        log.info("Dockerd config path: {}", configPath);
        return configPath;
    }
    
    public boolean restartProcess(String processName) {
        log.info("Restarting process: {}", processName);
        
        try {
            // Stop the process
            stopProcess(processName);
            
            // Wait a moment
            Thread.sleep(2000);
            
            // Start the process
            boolean started = false;
            switch (processName) {
                case "containerd":
                    started = startContainerd();
                    break;
                case "dockerd":
                    started = startDockerd();
                    break;
                default:
                    log.error("Unknown process type: {}", processName);
                    return false;
            }
            
            if (started) {
                log.info("Successfully restarted process: {}", processName);
                return true;
            } else {
                log.error("Failed to restart process: {}", processName);
                return false;
            }
            
        } catch (Exception e) {
            log.error("Error restarting process: {}", processName, e);
            return false;
        }
    }
    
    public boolean stopContainerd() {
        log.info("Stopping containerd...");
        stopProcess("containerd");
        return true;
    }
    
    public boolean stopDockerd() {
        log.info("Stopping dockerd...");
        stopProcess("dockerd");
        return true;
    }
    
}
