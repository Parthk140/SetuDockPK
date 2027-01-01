package com.docker.setudockpk.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
public class MobyManager {

    private Process dockerdProcess;
    private Process containerdProcess;
    private boolean isRunning = false;
    private String mobyDataDir;
    private String dockerSocketPath;
    private String daemonConfigPath;
    
    /**
     * Check if dockerd is already running by checking the Docker socket
     */
    public boolean isDockerdAlreadyRunning() {
        try {
            log.info(" Checking if dockerd is already running...");
            
            // Check if Docker socket exists
            ProcessBuilder checkSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/var/run/docker.sock");
            int socketResult = checkSocket.start().waitFor();
            
            if (socketResult == 0) {
                log.info(" Docker socket found at /var/run/docker.sock");
                
                // Check if dockerd process is actually running
                ProcessBuilder checkProcess = new ProcessBuilder("wsl", "-u", "root", "pgrep", "-f", "dockerd");
                int processResult = checkProcess.start().waitFor();
                
                if (processResult == 0) {
                    log.info(" Dockerd process is running");
                    
                    // Try to connect to Docker API to verify it's working
                    try {
                        // Simple HTTP ping to Docker API
                        ProcessBuilder pingDocker = new ProcessBuilder("wsl", "-u", "root", "curl", "-s", "http://localhost:2375/version");
                        int pingResult = pingDocker.start().waitFor();
                        if (pingResult == 0) {
                            log.info(" Docker API is responding - dockerd is running and healthy");
                            return true;
                        } else {
                            log.warn(" Docker socket exists but API is not responding");
                            return false;
                        }
                    } catch (Exception e) {
                        log.warn(" Docker socket exists but API is not responding: " + e.getMessage());
                        return false;
                    }
                } else {
                    log.warn(" Docker socket exists but dockerd process is not running");
                    return false;
                }
            } else {
                log.info(" Docker socket not found - dockerd is not running");
                return false;
            }
        } catch (Exception e) {
            log.warn(" Error checking dockerd status: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Start dockerd directly without shell script
     */
    private boolean startDockerdDirectly() {
        try {
            log.info(" Starting dockerd directly...");
            
            // Start dockerd with minimal configuration
            ProcessBuilder dockerdProcess = new ProcessBuilder(
                "wsl", "-u", "root", "bash", "-c",
                "cd /root/dist && " +
                "nohup ./dockerd " +
                "--host=unix:///var/run/docker.sock " +
                "--host=tcp://127.0.0.1:2375 " +
                "--storage-driver=vfs " +
                "--userland-proxy=false " +
                "> /var/log/dockerd.log 2>&1 &"
            );
            
            Process process = dockerdProcess.start();
            int exitCode = process.waitFor();
            
            if (exitCode == 0) {
                log.info(" Dockerd start command executed successfully");
                
                // Wait for dockerd to start
                Thread.sleep(5000);
                
                // Check if dockerd is now running
                if (isDockerdAlreadyRunning()) {
                    log.info(" Dockerd is now running");
                    return true;
                } else {
                    log.warn(" Dockerd start command succeeded but dockerd is not responding");
                    return false;
                }
            } else {
                log.error(" Dockerd start command failed with exit code: " + exitCode);
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to start dockerd directly: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Start containerd and dockerd using the shell script
     */
    private boolean startDockerdWithScript() {
        try {
            log.info(" Starting containerd and dockerd using shell script...");
            log.info("  You will be prompted for your WSL2 password in the terminal window that opens...");
            log.info(" The script will:");
            log.info("   1. Start containerd (if not running)");
            log.info("   2. Set permissions for dockerd");
            log.info("   3. Start dockerd");
            log.info("   4. Verify both services are running");
            
            // Run the shell script that starts both services
            ProcessBuilder scriptProcess = new ProcessBuilder("wsl", "bash", "start-dockerd-manual.sh");
            
            // Set up process to handle password input interactively
            scriptProcess.redirectInput(ProcessBuilder.Redirect.INHERIT);
            scriptProcess.redirectOutput(ProcessBuilder.Redirect.INHERIT);
            scriptProcess.redirectError(ProcessBuilder.Redirect.INHERIT);
            
            Process process = scriptProcess.start();
            
            // Wait for the script to complete
            int exitCode = process.waitFor();
            
            if (exitCode == 0) {
                log.info(" Shell script completed successfully");
                
                // Wait a moment for both services to fully start
                Thread.sleep(8000);
                
                // Check if both services are now running
                if (isDockerdAlreadyRunning()) {
                    log.info(" Both containerd and dockerd are now running after script execution");
                    return true;
                } else {
                    log.warn(" Script completed but dockerd is not running");
                    return false;
                }
            } else {
                log.error(" Shell script failed with exit code: " + exitCode);
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to run shell script: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Handle dockerd startup errors and provide recovery strategies
     */
    private boolean handleDockerdStartupError(String errorMessage, String logFile) {
        log.error(" Dockerd startup failed: " + errorMessage);
        
        // Check if it's a permission error
        if (errorMessage.toLowerCase().contains("permission denied") || 
            errorMessage.toLowerCase().contains("permission denied")) {
            
            log.error("🔒 PERMISSION DENIED ERROR DETECTED");
            log.error("═══════════════════════════════════════════════════════════════");
            log.error("Dockerd requires root privileges to start. Here are your options:");
            log.error("");
            log.error("OPTION 1 (Recommended): Let the application handle it automatically");
            log.error("  The application will automatically run a shell script that prompts for password.");
            log.error("  Just run the application normally and enter your password when prompted.");
            log.error("");
            log.error("OPTION 2: Pre-start dockerd manually");
            log.error("  Run these commands in WSL2 terminal:");
            log.error("  wsl");
            log.error("  sudo chmod +x /root/dist/dockerd");
            log.error("  sudo /root/dist/dockerd --host=unix:///var/run/docker.sock --storage-driver=vfs --containerd=/run/containerd/containerd.sock --userland-proxy=false");
            log.error("  (Press Ctrl+C to stop it, then run with & to background)");
            log.error("");
            log.error("OPTION 3: Run Java application with sudo");
            log.error("  Run this command in WSL2 terminal:");
            log.error("  wsl");
            log.error("  sudo java -jar your-app.jar");
            log.error("");
            log.error("OPTION 4: Configure passwordless sudo (one-time setup)");
            log.error("  Run these commands in WSL2 terminal:");
            log.error("  wsl");
            log.error("  sudo visudo");
            log.error("  Add this line: %sudo ALL=(ALL) NOPASSWD: /root/dist/dockerd");
            log.error("");
            log.error("After choosing an option, restart the Java application.");
            log.error("═══════════════════════════════════════════════════════════════");
            return false;
        }
        
        // For non-permission errors, check dockerd logs
        log.error(" Checking dockerd logs for debugging...");
        try {
            ProcessBuilder showLogs = new ProcessBuilder("wsl", "-u", "root", "cat", logFile);
            Process logsProcess = showLogs.start();
            logsProcess.waitFor();
        } catch (Exception e) {
            log.warn(" Could not read dockerd logs: " + e.getMessage());
        }
        
        return false;
    }
    private String containerdConfigPath;

    public MobyManager() {
        initializePaths();
    }

    private void initializePaths() {
        try {
            // Create application data directory
            Path appDataDir = Paths.get(System.getProperty("user.home"), ".setudock");
            Files.createDirectories(appDataDir);
            
            mobyDataDir = appDataDir.resolve("moby-data").toString();
            dockerSocketPath = getDockerSocketPath();
            daemonConfigPath = appDataDir.resolve("daemon.json").toString();
            containerdConfigPath = appDataDir.resolve("containerd.toml").toString();
            
            // Create data directory and subdirectories with proper permissions
            createDirectories();
            
            // Create configuration files
            createDaemonConfig();
            createContainerdConfig();
            
            log.info(" Moby paths initialized:");
            log.info("  - Data directory: {}", mobyDataDir);
            log.info("  - Docker socket: {}", dockerSocketPath);
            log.info("  - Daemon config: {}", daemonConfigPath);
            log.info("  - Containerd config: {}", containerdConfigPath);
            
        } catch (Exception e) {
            log.error(" Failed to initialize Moby paths: {}", e.getMessage());
        }
    }

    public String getDockerSocketPath() {
        String os = System.getProperty("os.name").toLowerCase();
        if (os.contains("windows")) {
            // Check if we're using WSL2
            String dockerHost = System.getenv("DOCKER_HOST");
            if (dockerHost != null && dockerHost.startsWith("tcp://")) {
                // WSL2 setup - use TCP connection
                log.info(" Using WSL2 Docker API via TCP: {}", dockerHost);
                return dockerHost;
            } else {
                // Default to WSL2 TCP connection
                log.info(" Using default WSL2 Docker API via TCP: tcp://localhost:2375");
                return "tcp://localhost:2375";
            }
        } else {
            // On Linux/macOS, use Unix socket
            return "unix:///var/run/docker.sock";
        }
    }

    private void createDaemonConfig() throws IOException {
        String daemonConfig;
        if (System.getProperty("os.name").toLowerCase().contains("windows")) {
            // Windows-compatible configuration
            daemonConfig = """
                {
                    "hosts": ["%s"],
                    "data-root": "%s",
                    "log-driver": "json-file",
                    "log-opts": {
                        "max-size": "10m",
                        "max-file": "3"
                    },
                    "experimental": false,
                    "debug": false,
                    "shutdown-timeout": 15,
                    "max-concurrent-downloads": 3,
                    "max-concurrent-uploads": 5,
                    "max-download-attempts": 5
                }
                """.formatted(dockerSocketPath, mobyDataDir.replace("\\", "\\\\"));
        } else {
            // Linux configuration
            daemonConfig = """
            {
                "hosts": ["%s"],
                "data-root": "%s",
                "storage-driver": "overlay2",
                "log-driver": "json-file",
                "log-opts": {
                    "max-size": "10m",
                    "max-file": "3"
                },
                "experimental": false,
                "debug": false,
                "live-restore": true,
                "userland-proxy": false,
                "no-new-privileges": false,
                "selinux-enabled": false,
                "ipv6": false,
                "iptables": true,
                "ip-forward": true,
                "ip-masq": true,
                "shutdown-timeout": 15,
                "max-concurrent-downloads": 3,
                "max-concurrent-uploads": 5,
                "max-download-attempts": 5,
                    "default-address-pools": [],
                    "cluster-store": null,
                    "cluster-advertise": null,
                    "swarm-default-advertise-addr": null,
                    "api-cors-header": null
                }
                """.formatted(dockerSocketPath, mobyDataDir.replace("\\", "\\\\"));
        }
        
        Files.writeString(Paths.get(daemonConfigPath), daemonConfig);
    }

    private void createDirectories() throws IOException {
        // Create moby data directories with proper permissions
        Path mobyDataPath = Paths.get(mobyDataDir);
        Path containerdPath = mobyDataPath.resolve("containerd");
        Path containerdStatePath = mobyDataPath.resolve("containerd-state");
        Path cniBinPath = mobyDataPath.resolve("cni").resolve("bin");
        Path cniConfPath = mobyDataPath.resolve("cni").resolve("conf");
        
        Files.createDirectories(containerdPath);
        Files.createDirectories(containerdStatePath);
        Files.createDirectories(cniBinPath);
        Files.createDirectories(cniConfPath);
        
        // Set permissions on Windows (if possible)
        try {
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // On Windows, try to set permissions
                Runtime.getRuntime().exec("icacls \"" + containerdPath + "\" /grant Everyone:(OI)(CI)F").waitFor();
                Runtime.getRuntime().exec("icacls \"" + containerdStatePath + "\" /grant Everyone:(OI)(CI)F").waitFor();
            }
        } catch (Exception e) {
            log.warn("Could not set directory permissions: {}", e.getMessage());
        }
        
        log.info("Created Moby data directories: {}", mobyDataPath);
    }

    private void createContainerdConfig() throws IOException {
        String containerdConfig = """
            version = 2
            root = "%s"
            state = "%s"
            
            [grpc]
              address = "%s"
              uid = 0
              gid = 0
            
            [plugins]
              [plugins."io.containerd.grpc.v1.cri"]
                sandbox_image = "k8s.gcr.io/pause:3.7"
                [plugins."io.containerd.grpc.v1.cri".cni]
                  bin_dir = "%s/cni/bin"
                  conf_dir = "%s/cni/conf"
                [plugins."io.containerd.grpc.v1.cri".containerd]
                  snapshotter = "windows"
                  default_runtime_name = "runc"
                  [plugins."io.containerd.grpc.v1.cri".containerd.runtimes]
                    [plugins."io.containerd.grpc.v1.cri".containerd.runtimes.runc]
                      runtime_type = "io.containerd.runc.v2"
            """.formatted(
                mobyDataDir.replace("\\", "/") + "/containerd",
                mobyDataDir.replace("\\", "/") + "/containerd-state",
                mobyDataDir.replace("\\", "/") + "/containerd/containerd.sock",
                mobyDataDir.replace("\\", "/"),
                mobyDataDir.replace("\\", "/")
            );
        
        Files.writeString(Paths.get(containerdConfigPath), containerdConfig);
    }

    public boolean startMobyEngine() {
        try {
            if (isRunning) {
                log.info("🐳 Moby engine is already running");
                return true;
            }

            log.info("🐳 Starting Moby engine...");

            // Check if we're using WSL2 setup
            String dockerHost = System.getenv("DOCKER_HOST");
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                log.info(" Windows detected - starting Moby in WSL2...");
                
                // First, try to start Moby in WSL2
                if (startMobyInWSL2()) {
                    // Wait for Moby to be ready
                    if (waitForDockerdReady()) {
                        isRunning = true;
                        log.info(" Moby engine started successfully in WSL2");
                        return true;
                    } else {
                        log.error(" Moby engine started but not responding");
                return false;
            }
                } else {
                    log.error(" Failed to start Moby engine in WSL2");
                return false;
            }
            } else {
                // Linux/macOS - use Unix socket
                log.info(" Using Unix socket: unix:///var/run/docker.sock");
            if (waitForDockerdReady()) {
                isRunning = true;
                    log.info(" Connected to Docker engine successfully");
                return true;
            } else {
                    log.error(" Failed to connect to Docker engine");
                return false;
                }
            }
            
        } catch (Exception e) {
            log.error(" Failed to start Moby engine: {}", e.getMessage());
            return false;
        }
    }

    private boolean startMobyInWSL2() {
        try {
            log.info(" Starting Moby Docker daemon in WSL2...");
            
            // Show detailed information about Moby binaries
            log.info(" Checking Moby binary setup...");
            try {
                ProcessBuilder listBinaries = new ProcessBuilder("wsl", "-u", "root", "ls", "-la", "/root/dist/");
                Process listProc = listBinaries.start();
                listProc.waitFor();
                log.info(" Moby binaries directory listing completed");
            } catch (Exception e) {
                log.warn(" Could not list Moby binaries: " + e.getMessage());
            }
            
            // First, check if dockerd is already running
            if (isDockerdAlreadyRunning()) {
                log.info(" Dockerd is already running, connecting to existing instance...");
                return true;
            }
            
            // If dockerd is not running, try to start it directly
            log.info(" Dockerd is not running, attempting to start it directly...");
            if (startDockerdDirectly()) {
                log.info(" Dockerd started successfully");
                return true;
            } else {
                log.warn(" Failed to start dockerd directly, trying shell script...");
                if (startDockerdWithScript()) {
                    log.info(" Dockerd started successfully using shell script");
                    return true;
                } else {
                    log.warn(" Failed to start dockerd using shell script");
                }
            }
            
            // Check if Moby dockerd binary is available in WSL2
            ProcessBuilder checkCustom = new ProcessBuilder("wsl", "-u", "root", "test", "-f", "/root/dist/dockerd");
            int customResult = checkCustom.start().waitFor();
            log.info(" Dockerd binary check result: " + customResult);
            
            if (customResult != 0) {
                log.error(" Moby dockerd binary not found at /root/dist/dockerd");
                log.error(" Please run the build script first to setup Moby binaries");
                return false;
            }
            
            log.info(" Moby dockerd binary found in WSL2");
            
            // Kill any existing Docker processes in WSL2
            log.info(" Stopping any existing Docker processes...");
            ProcessBuilder killProcess = new ProcessBuilder("wsl", "-u", "root", "pkill", "-f", "dockerd");
            killProcess.start();
            Thread.sleep(2000);
            
            // Setup containerd directories first
            log.info(" Setting up containerd directories...");
            ProcessBuilder setupDirs = new ProcessBuilder(
                "wsl", "-u", "root", "bash", "-c", 
                "mkdir -p /etc/containerd && " +
                "mkdir -p /var/lib/containerd && " +
                "mkdir -p /run/containerd"
            );
            int dirsResult = setupDirs.start().waitFor();
            if (dirsResult != 0) {
                log.warn(" Failed to setup containerd directories, continuing anyway...");
            }
            
            // Start containerd first (use ONLY Moby containerd)
            log.info(" Starting containerd...");
            
            // Check if Moby containerd binary exists
            ProcessBuilder checkCustomContainerd = new ProcessBuilder("wsl", "-u", "root", "test", "-f", "/root/dist/containerd");
            int customContainerdResult = checkCustomContainerd.start().waitFor();
            log.info(" Containerd binary check result: " + customContainerdResult);
            
            if (customContainerdResult != 0) {
                log.error(" Moby containerd binary not found at /root/dist/containerd");
                log.error(" Please run the build script first to setup Moby binaries");
                return false;
            }
            
            // Check if Moby runc binary exists
            ProcessBuilder checkCustomRunc = new ProcessBuilder("wsl", "-u", "root", "test", "-f", "/root/dist/runc");
            int customRuncResult = checkCustomRunc.start().waitFor();
            log.info(" Runc binary check result: " + customRuncResult);
            
            if (customRuncResult != 0) {
                log.error(" Moby runc binary not found at /root/dist/runc");
                log.error(" Please run the build script first to setup Moby binaries");
                return false;
            }
            
            // Show binary versions for debugging
            log.info(" Getting Moby binary versions...");
            try {
                ProcessBuilder containerdVersion = new ProcessBuilder("wsl", "-u", "root", "/root/dist/containerd", "--version");
                Process versionProc = containerdVersion.start();
                versionProc.waitFor();
                log.info(" Containerd version check completed");
            } catch (Exception e) {
                log.warn(" Could not get containerd version: " + e.getMessage());
            }
            
            try {
                ProcessBuilder runcVersion = new ProcessBuilder("wsl", "-u", "root", "/root/dist/runc", "--version");
                Process runcVersionProc = runcVersion.start();
                runcVersionProc.waitFor();
                log.info(" Runc version check completed");
            } catch (Exception e) {
                log.warn(" Could not get runc version: " + e.getMessage());
            }
            
            // Remove existing config file and try starting containerd without config first
            log.info(" Removing existing config file to test without config...");
            ProcessBuilder removeConfig = new ProcessBuilder("wsl", "-u", "root", "rm", "-f", "/etc/containerd/config.toml");
            removeConfig.start().waitFor();
            
            String containerdCmd = "nohup /root/dist/containerd >/var/log/containerd.log 2>&1 &";
            log.info(" Using Moby containerd binary without config (testing)");
            log.info(" Containerd command: " + containerdCmd);
            
            ProcessBuilder containerdProcess = new ProcessBuilder(
                "wsl", "-u", "root", "bash", "-c", containerdCmd
            );
            log.info(" Starting containerd process...");
            Process containerdProc = containerdProcess.start();
            log.info(" Containerd process started, waiting 8 seconds...");
            Thread.sleep(8000); // Wait longer for containerd to start
            log.info(" Containerd startup wait completed");
            
            // Check if containerd started successfully by checking the socket
            log.info(" Checking containerd socket at /run/containerd/containerd.sock...");
            ProcessBuilder checkContainerdSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/run/containerd/containerd.sock");
            int containerdStartResult = checkContainerdSocket.start().waitFor();
            log.info(" Socket check result: " + containerdStartResult);
            
            if (containerdStartResult != 0) {
                log.warn(" Socket not found, checking for containerd process...");
                // Fallback to process check
                ProcessBuilder checkContainerdProcess = new ProcessBuilder("wsl", "-u", "root", "pgrep", "-f", "containerd");
                int processResult = checkContainerdProcess.start().waitFor();
                log.info(" Process check result: " + processResult);
                
                if (processResult != 0) {
                    log.error(" Containerd failed to start without config - no socket or process found");
                    log.error(" Socket check result: " + containerdStartResult);
                    log.error(" Process check result: " + processResult);
                    
                    // Show containerd logs for debugging
                    log.info(" Reading containerd logs...");
                    try {
                        ProcessBuilder showLogs = new ProcessBuilder("wsl", "-u", "root", "tail", "-30", "/var/log/containerd.log");
                        Process logsProcess = showLogs.start();
                        logsProcess.waitFor();
                    } catch (Exception e) {
                        log.warn(" Could not read containerd logs: " + e.getMessage());
                    }
                    
                    // Try with minimal config as fallback
                    log.info(" Trying with minimal config as fallback...");
                    ProcessBuilder createMinimalConfig = new ProcessBuilder(
                        "wsl", "-u", "root", "bash", "-c",
                        "cat > /etc/containerd/config.toml << 'EOF'\n" +
                        "version = 2\n" +
                        "root = \"/var/lib/containerd\"\n" +
                        "state = \"/run/containerd\"\n" +
                        "[grpc]\n" +
                        "  address = \"/run/containerd/containerd.sock\"\n" +
                        "EOF"
                    );
                    createMinimalConfig.start().waitFor();
                    
                    // Stop any existing containerd and try again
                    ProcessBuilder killContainerd = new ProcessBuilder("wsl", "-u", "root", "pkill", "-f", "containerd");
                    killContainerd.start();
                    Thread.sleep(2000);
                    
                    String minimalContainerdCmd = "nohup /root/dist/containerd --config /etc/containerd/config.toml >/var/log/containerd.log 2>&1 &";
                    log.info(" Trying containerd with minimal config: " + minimalContainerdCmd);
                    
                    ProcessBuilder minimalContainerdProcess = new ProcessBuilder(
                        "wsl", "-u", "root", "bash", "-c", minimalContainerdCmd
                    );
                    minimalContainerdProcess.start();
                    Thread.sleep(8000);
                    
                    // Check again
                    ProcessBuilder checkMinimalSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/run/containerd/containerd.sock");
                    int minimalSocketResult = checkMinimalSocket.start().waitFor();
                    
                    if (minimalSocketResult == 0) {
                        log.info(" Containerd started successfully with minimal config");
                    } else {
                        log.error(" Containerd failed even with minimal config");
                        return false;
                    }
                } else {
                    log.info(" Containerd process found (socket check failed but process exists)");
                }
            } else {
                log.info(" Containerd socket found - containerd is running");
            }
            log.info(" Containerd started successfully");
            
            // Start Moby Docker daemon in WSL2 with storage driver
            String dockerdCmd = "nohup /root/dist/dockerd --host=tcp://127.0.0.1:2375 --host=unix:///var/run/docker.sock --iptables=false --bridge=none --tls=false --containerd=/run/containerd/containerd.sock --storage-driver=overlay2 >/var/log/dockerd.log 2>&1 &";
            log.info(" Starting Moby Docker daemon...");
            log.info(" Dockerd command: " + dockerdCmd);
            
            ProcessBuilder startProcess = new ProcessBuilder(
                "wsl", "-u", "root", "bash", "-c", dockerdCmd
            );
            
            log.info(" Starting dockerd process...");
            log.info("  If prompted for password, please enter it in the terminal window that opens...");
            
            try {
                // Set up process to handle password input interactively
                startProcess.redirectInput(ProcessBuilder.Redirect.INHERIT);
                startProcess.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                startProcess.redirectError(ProcessBuilder.Redirect.INHERIT);
                
                Process process = startProcess.start();
                
                // Wait a moment for the process to start and show any password prompt
                Thread.sleep(2000);
                
                // Check if the process is still running (not failed due to permission)
                if (!process.isAlive()) {
                    int exitCode = process.exitValue();
                    if (exitCode != 0) {
                        log.error(" Dockerd process exited with code: " + exitCode);
                        return handleDockerdStartupError("Process exited with code " + exitCode, "/var/log/dockerd.log");
                    }
                }
                
            } catch (Exception e) {
                if (e.getMessage().toLowerCase().contains("permission denied")) {
                    return handleDockerdStartupError(e.getMessage(), "/var/log/dockerd.log");
                }
                log.error(" Failed to start dockerd: " + e.getMessage());
                return false;
            }
            log.info(" Dockerd process started, waiting 10 seconds for initialization...");
            // Don't wait for dockerd - it's a long-running daemon
            // Just start it and check if it's running later
            
            // Give dockerd a moment to start
            Thread.sleep(10000);
            log.info(" Dockerd initialization wait completed");
            log.info(" Moby Docker daemon started in WSL2");
            // Wait longer for the daemon to initialize
            Thread.sleep(10000);
            
            // Check if both containerd and dockerd are running
            log.info(" Final check - verifying both services are running...");
            
            ProcessBuilder checkContainerdSocketFinal = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/run/containerd/containerd.sock");
            int containerdResult = checkContainerdSocketFinal.start().waitFor();
            log.info(" Final containerd socket check result: " + containerdResult);
            
            ProcessBuilder checkDockerdSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/var/run/docker.sock");
            int dockerdResult = checkDockerdSocket.start().waitFor();
            log.info(" Final dockerd socket check result: " + dockerdResult);
            
            if (containerdResult == 0 && dockerdResult == 0) {
                log.info(" Both containerd and Moby Docker daemon are running");
                log.info(" Containerd socket: OK");
                log.info(" Dockerd socket: OK");
                return true;
            } else {
                log.error(" Services not running - containerd socket: {}, dockerd socket: {}", 
                         containerdResult == 0 ? "available" : "not available (" + containerdResult + ")",
                         dockerdResult == 0 ? "available" : "not available (" + dockerdResult + ")");
                
                // Show logs for debugging
                log.error(" Containerd logs:");
                try {
                    ProcessBuilder showContainerdLogs = new ProcessBuilder("wsl", "-u", "root", "tail", "-20", "/var/log/containerd.log");
                    Process logsProc = showContainerdLogs.start();
                    logsProc.waitFor();
                } catch (Exception e) {
                    log.error(" Could not read containerd logs: {}", e.getMessage());
                }
                
                log.error(" Dockerd logs:");
                try {
                    ProcessBuilder showDockerdLogs = new ProcessBuilder("wsl", "-u", "root", "cat", "/var/log/dockerd.log");
                    Process logsProc = showDockerdLogs.start();
                    logsProc.waitFor();
                } catch (Exception e) {
                    log.error(" Could not read dockerd logs: {}", e.getMessage());
                }
                
                // Also check if dockerd process is running
                log.info(" Checking if dockerd process is running...");
                try {
                    ProcessBuilder checkDockerdProcess = new ProcessBuilder("wsl", "-u", "root", "pgrep", "-f", "dockerd");
                    int dockerdProcessResult = checkDockerdProcess.start().waitFor();
                    log.info(" Dockerd process check result: " + dockerdProcessResult);
                } catch (Exception e) {
                    log.warn(" Could not check dockerd process: " + e.getMessage());
                }
                
                // Try fallback with different storage driver
                log.info(" Trying dockerd with vfs storage driver as fallback...");
                try {
                    ProcessBuilder killDockerd = new ProcessBuilder("wsl", "-u", "root", "pkill", "-f", "dockerd");
                    killDockerd.start();
                    Thread.sleep(2000);
                    
                    String fallbackDockerdCmd = "nohup /root/dist/dockerd --host=tcp://127.0.0.1:2375 --host=unix:///var/run/docker.sock --iptables=false --bridge=none --tls=false --containerd=/run/containerd/containerd.sock --storage-driver=vfs >/var/log/dockerd-fallback.log 2>&1 &";
                    log.info(" Fallback dockerd command: " + fallbackDockerdCmd);
                    
                    ProcessBuilder fallbackProcess = new ProcessBuilder(
                        "wsl", "-u", "root", "bash", "-c", fallbackDockerdCmd
                    );
                    
                    try {
                        // Set up process to handle password input interactively
                        fallbackProcess.redirectInput(ProcessBuilder.Redirect.INHERIT);
                        fallbackProcess.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        fallbackProcess.redirectError(ProcessBuilder.Redirect.INHERIT);
                        
                        Process fallbackProc = fallbackProcess.start();
                        
                        // Wait a moment for the process to start and show any password prompt
                        Thread.sleep(2000);
                        
                        // Check if the process is still running (not failed due to permission)
                        if (!fallbackProc.isAlive()) {
                            int exitCode = fallbackProc.exitValue();
                            if (exitCode != 0) {
                                log.error(" Fallback dockerd process exited with code: " + exitCode);
                                return handleDockerdStartupError("Fallback process exited with code " + exitCode, "/var/log/dockerd-fallback.log");
                            }
                        }
                        
                    } catch (Exception e) {
                        if (e.getMessage().toLowerCase().contains("permission denied")) {
                            return handleDockerdStartupError(e.getMessage(), "/var/log/dockerd-fallback.log");
                        }
                        log.error(" Failed to start fallback dockerd: " + e.getMessage());
                    }
                    Thread.sleep(10000);
                    
                    ProcessBuilder checkFallbackSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/var/run/docker.sock");
                    int fallbackSocketResult = checkFallbackSocket.start().waitFor();
                    
                    if (fallbackSocketResult == 0) {
                        log.info(" Dockerd started successfully with vfs storage driver");
                        return true;
                    } else {
                        log.error(" Dockerd failed even with vfs storage driver");
                        log.info(" Fallback dockerd logs:");
                        try {
                            ProcessBuilder showFallbackLogs = new ProcessBuilder("wsl", "-u", "root", "cat", "/var/log/dockerd-fallback.log");
                            Process fallbackLogsProcess = showFallbackLogs.start();
                            fallbackLogsProcess.waitFor();
                        } catch (Exception e) {
                            log.warn(" Could not read fallback dockerd logs: " + e.getMessage());
                        }
                    }
                } catch (Exception e) {
                    log.warn(" Fallback dockerd attempt failed: " + e.getMessage());
                }
                
                // Try with minimal options as last resort
                log.info(" Trying dockerd with minimal options as last resort...");
                try {
                    ProcessBuilder killDockerd2 = new ProcessBuilder("wsl", "-u", "root", "pkill", "-f", "dockerd");
                    killDockerd2.start();
                    Thread.sleep(2000);
                    
                    String minimalDockerdCmd = "nohup /root/dist/dockerd --host=tcp://127.0.0.1:2375 --host=unix:///var/run/docker.sock --containerd=/run/containerd/containerd.sock >/var/log/dockerd-minimal.log 2>&1 &";
                    log.info(" Minimal dockerd command: " + minimalDockerdCmd);
                    
                    ProcessBuilder minimalProcess = new ProcessBuilder(
                        "wsl", "-u", "root", "bash", "-c", minimalDockerdCmd
                    );
                    
                    try {
                        // Set up process to handle password input interactively
                        minimalProcess.redirectInput(ProcessBuilder.Redirect.INHERIT);
                        minimalProcess.redirectOutput(ProcessBuilder.Redirect.INHERIT);
                        minimalProcess.redirectError(ProcessBuilder.Redirect.INHERIT);
                        
                        Process minimalProc = minimalProcess.start();
                        
                        // Wait a moment for the process to start and show any password prompt
                        Thread.sleep(2000);
                        
                        // Check if the process is still running (not failed due to permission)
                        if (!minimalProc.isAlive()) {
                            int exitCode = minimalProc.exitValue();
                            if (exitCode != 0) {
                                log.error(" Minimal dockerd process exited with code: " + exitCode);
                                return handleDockerdStartupError("Minimal process exited with code " + exitCode, "/var/log/dockerd-minimal.log");
                            }
                        }
                        
                    } catch (Exception e) {
                        if (e.getMessage().toLowerCase().contains("permission denied")) {
                            return handleDockerdStartupError(e.getMessage(), "/var/log/dockerd-minimal.log");
                        }
                        log.error(" Failed to start minimal dockerd: " + e.getMessage());
                    }
                    Thread.sleep(10000);
                    
                    ProcessBuilder checkMinimalSocket = new ProcessBuilder("wsl", "-u", "root", "test", "-S", "/var/run/docker.sock");
                    int minimalSocketResult = checkMinimalSocket.start().waitFor();
                    
                    if (minimalSocketResult == 0) {
                        log.info(" Dockerd started successfully with minimal options");
                        return true;
                    } else {
                        log.error(" Dockerd failed even with minimal options");
                        log.info(" Minimal dockerd logs:");
                        try {
                            ProcessBuilder showMinimalLogs = new ProcessBuilder("wsl", "-u", "root", "cat", "/var/log/dockerd-minimal.log");
                            Process minimalLogsProcess = showMinimalLogs.start();
                            minimalLogsProcess.waitFor();
                        } catch (Exception e) {
                            log.warn(" Could not read minimal dockerd logs: " + e.getMessage());
                        }
                    }
                } catch (Exception e) {
                    log.warn(" Minimal dockerd attempt failed: " + e.getMessage());
                }
                
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Error starting Moby in WSL2: {}", e.getMessage());
            return false;
        }
    }

    private boolean startContainerd() {
        try {
            log.info(" Starting containerd...");
            
            String containerdBinary = getContainerdBinaryPath();
            if (containerdBinary == null) {
                log.error(" Containerd binary not found");
                return false;
            }
            
            ProcessBuilder pb = new ProcessBuilder(
                containerdBinary,
                "--config", containerdConfigPath
            );
            
            // Redirect output to log files
            Path logDir = Paths.get(System.getProperty("user.home"), ".setudock", "logs");
            Files.createDirectories(logDir);
            
            pb.redirectOutput(logDir.resolve("containerd.log").toFile());
            pb.redirectError(logDir.resolve("containerd-error.log").toFile());
            
            containerdProcess = pb.start();
            
            // Wait for containerd to start
            Thread.sleep(1000);
            
            log.info(" Containerd started");
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start containerd: {}", e.getMessage());
            return false;
        }
    }

    private boolean startDockerd() {
        try {
            log.info(" Starting dockerd...");
            
            String dockerdBinary = getDockerdBinaryPath();
            if (dockerdBinary == null) {
                log.error(" Dockerd binary not found");
                return false;
            }
            
            ProcessBuilder pb = new ProcessBuilder(
                dockerdBinary,
                "--config-file", daemonConfigPath
            );
            
            // Redirect output to log files
            Path logDir = Paths.get(System.getProperty("user.home"), ".setudock", "logs");
            Files.createDirectories(logDir);
            
            pb.redirectOutput(logDir.resolve("dockerd.log").toFile());
            pb.redirectError(logDir.resolve("dockerd-error.log").toFile());
            
            dockerdProcess = pb.start();
            
            log.info(" Dockerd started");
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to start dockerd: {}", e.getMessage());
            return false;
        }
    }

    public boolean stopMobyEngine() {
        try {
            if (!isRunning) {
                log.info(" Moby engine is not running");
                return true;
            }

            log.info("🛑 Stopping Moby engine...");
            
            // Stop dockerd first
            if (dockerdProcess != null && dockerdProcess.isAlive()) {
                dockerdProcess.destroy();
                if (!dockerdProcess.waitFor(30, TimeUnit.SECONDS)) {
                    dockerdProcess.destroyForcibly();
                }
            }
            
            // Stop containerd
            if (containerdProcess != null && containerdProcess.isAlive()) {
                containerdProcess.destroy();
                if (!containerdProcess.waitFor(30, TimeUnit.SECONDS)) {
                    containerdProcess.destroyForcibly();
                }
            }
            
            isRunning = false;
            log.info(" Moby engine stopped successfully");
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to stop Moby engine: {}", e.getMessage());
            return false;
        }
    }

    public boolean isMobyRunning() {
        if (!isRunning) {
            return false;
        }
        
        try {
            // Check if dockerd is still alive
            if (dockerdProcess == null || !dockerdProcess.isAlive()) {
                isRunning = false;
                return false;
            }
            
            // Check if Docker API is responding
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // On Windows, check WSL2 Docker API directly
                Process process = Runtime.getRuntime().exec("curl -s http://localhost:2375/_ping");
                int exitCode = process.waitFor();
                return exitCode == 0;
            } else {
                // On Linux/macOS, use docker info
                Process process = Runtime.getRuntime().exec("docker info");
                int exitCode = process.waitFor();
                return exitCode == 0;
            }
        } catch (Exception e) {
            log.debug("Moby engine status check failed: {}", e.getMessage());
            return false;
        }
    }

    public String getDockerdBinaryPath() {
        String path = getMobyBinaryPath("dockerd");
        if (path != null && path.startsWith("wsl2://")) {
            // On Windows, Moby runs in WSL2, so return a descriptive message
            return "Moby runs in WSL2 (no local binary needed)";
        }
        return path;
    }

    private String getContainerdBinaryPath() {
        return getMobyBinaryPath("containerd");
    }

    private String getMobyBinaryPath(String binaryName) {
        String os = System.getProperty("os.name").toLowerCase();
        
        if (os.contains("windows")) {
            // On Windows, Moby runs in WSL2, so we don't need local binaries
            log.info(" Windows detected - Moby runs in WSL2, no local binary needed");
            return "wsl2://" + binaryName; // Special indicator for WSL2
        } else if (os.contains("linux")) {
            // On Linux, try to find binary in project root moby-binaries directory
            String projectRoot = System.getProperty("user.dir");
            String binaryPath = String.format("%s/moby-binaries/linux/%s", projectRoot, binaryName);
            
            File binaryFile = new File(binaryPath);
            if (binaryFile.exists() && binaryFile.canExecute()) {
                log.info(" Found Moby binary: {}", binaryPath);
                return binaryPath;
        } else {
                log.error(" Moby binary not found or not executable: {}", binaryPath);
                log.error(" File exists: {}, Can execute: {}", binaryFile.exists(), binaryFile.canExecute());
            }
            
            // Fallback to system PATH
            try {
                Process process = Runtime.getRuntime().exec(binaryName + " --version");
                int exitCode = process.waitFor();
                if (exitCode == 0) {
                    log.info(" Using system binary: {}", binaryName);
                    return binaryName;
                }
            } catch (Exception e) {
                log.debug("System binary not available: {}", binaryName);
            }
            
            log.error(" Binary not found: {}", binaryName);
            return null;
        } else if (os.contains("mac")) {
            // On macOS, try to find binary in project root moby-binaries directory
        String projectRoot = System.getProperty("user.dir");
            String binaryPath = String.format("%s/moby-binaries/darwin/%s", projectRoot, binaryName);
        
        File binaryFile = new File(binaryPath);
        if (binaryFile.exists() && binaryFile.canExecute()) {
            log.info(" Found Moby binary: {}", binaryPath);
            return binaryPath;
        } else {
            log.error(" Moby binary not found or not executable: {}", binaryPath);
            log.error(" File exists: {}, Can execute: {}", binaryFile.exists(), binaryFile.canExecute());
        }
        
        // Fallback to system PATH
        try {
            Process process = Runtime.getRuntime().exec(binaryName + " --version");
            int exitCode = process.waitFor();
            if (exitCode == 0) {
                log.info(" Using system binary: {}", binaryName);
                return binaryName;
            }
        } catch (Exception e) {
            log.debug("System binary not available: {}", binaryName);
        }
        
        log.error(" Binary not found: {}", binaryName);
        return null;
        } else {
            log.error(" Unsupported operating system: {}", os);
            return null;
        }
    }

    private boolean waitForDockerdReady() {
        int maxAttempts = 30;
        int attempt = 0;
        
        while (attempt < maxAttempts) {
            try {
                // Try to connect to Docker daemon using the correct host
                String dockerHost = System.getenv("DOCKER_HOST");
                if (dockerHost == null) {
                    dockerHost = "tcp://localhost:2375";
                }
                
                log.debug(" Attempt {}: Testing Docker connection to {}", attempt + 1, dockerHost);
                
                // Use curl to test the Docker API directly
                ProcessBuilder pb = new ProcessBuilder("curl", "-s", dockerHost.replace("tcp://", "http://") + "/_ping");
                Process process = pb.start();
                int exitCode = process.waitFor();
                
                if (exitCode == 0) {
                    log.info(" Moby engine is ready and responding");
                    return true;
                }
                
                Thread.sleep(1000);
                attempt++;
                
            } catch (Exception e) {
                log.debug("Dockerd readiness check failed: {}", e.getMessage());
                try {
                    Thread.sleep(1000);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return false;
                }
                attempt++;
            }
        }
        
        log.error(" Moby engine did not become ready within 30 seconds");
        return false;
    }


    public boolean isRunning() {
        return isRunning;
    }

    private void stopContainerd() {
        try {
            if (containerdProcess != null && containerdProcess.isAlive()) {
                log.info("🛑 Stopping containerd...");
                containerdProcess.destroy();
                containerdProcess.waitFor(10, TimeUnit.SECONDS);
                if (containerdProcess.isAlive()) {
                    containerdProcess.destroyForcibly();
                }
                containerdProcess = null;
                log.info(" Containerd stopped");
            }
        } catch (Exception e) {
            log.error(" Failed to stop containerd: {}", e.getMessage());
        }
    }

    public String getMobyDataDir() {
        return mobyDataDir;
    }

    public String getMobyStatus() {
        StringBuilder status = new StringBuilder();
        
        status.append("Moby Engine Status:\n");
        status.append("- Running: ").append(isMobyRunning() ? " Yes" : " No").append("\n");
        status.append("- Data Directory: ").append(mobyDataDir).append("\n");
        status.append("- Docker Socket: ").append(dockerSocketPath).append("\n");
        status.append("- Daemon Config: ").append(daemonConfigPath).append("\n");
        status.append("- Containerd Config: ").append(containerdConfigPath).append("\n");
        
        if (isMobyRunning()) {
            try {
                Process process = Runtime.getRuntime().exec("docker version");
                int exitCode = process.waitFor();
                if (exitCode == 0) {
                    status.append("- Docker API:  Available\n");
                } else {
                    status.append("- Docker API:  Not Available\n");
                }
            } catch (Exception e) {
                status.append("- Docker API:  Error - ").append(e.getMessage()).append("\n");
            }
        }
        
        return status.toString();
    }
}
