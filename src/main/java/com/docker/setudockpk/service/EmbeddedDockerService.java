package com.docker.setudockpk.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

@Slf4j
@Service
public class EmbeddedDockerService {

    public boolean isEmbeddedDockerAvailable() {
        try {
            log.debug(" Checking Docker availability...");
            
            // Check if Docker is available in PATH
            Process process = Runtime.getRuntime().exec("docker --version");
            int exitCode = process.waitFor();
            
            if (exitCode == 0) {
                log.info(" Docker is available in PATH");
                return true;
            }
            
            log.debug("Docker not available in PATH (exit code: {}), checking common locations...", exitCode);
            
            // Check common installation paths
            String[] possiblePaths = {
                "C:\\Program Files\\Docker\\Docker\\resources\\bin\\docker.exe",
                "C:\\Program Files\\Docker\\Docker\\resources\\cli-plugins\\docker.exe",
                "C:\\ProgramData\\DockerDesktop\\version-bin\\docker.exe",
                "C:\\Users\\" + System.getProperty("user.name") + "\\AppData\\Local\\Docker\\cli-plugins\\docker.exe"
            };
            
            for (String path : possiblePaths) {
                if (Files.exists(Paths.get(path))) {
                    log.info(" Found Docker at: {}", path);
                    return true;
                } else {
                    log.debug(" Docker not found at: {}", path);
                }
            }
            
            // Check if docker.exe exists in any PATH directory
            String pathEnv = System.getenv("PATH");
            if (pathEnv != null) {
                log.debug(" Checking PATH directories for docker.exe...");
                String[] pathDirs = pathEnv.split(";");
                for (String dir : pathDirs) {
                    if (dir.trim().isEmpty()) continue;
                    Path dockerPath = Paths.get(dir, "docker.exe");
                    if (Files.exists(dockerPath)) {
                        log.info(" Found Docker in PATH directory: {}", dockerPath);
                        return true;
                    }
                }
                log.debug(" Docker not found in any PATH directory");
            }
            
            log.debug("Docker not found in any expected location");
            return false;
            
        } catch (Exception e) {
            log.debug("Docker availability check failed: {}", e.getMessage());
            return false;
        }
    }
    
    public boolean setupEmbeddedDocker(ProgressCallback callback) {
        try {
            log.info(" Checking Docker availability...");
            
            callback.onProgress(10, "Checking Docker availability...", 0, 0);
            
            // Check if Docker is already available
            if (isEmbeddedDockerAvailable()) {
                callback.onProgress(100, "Docker is already available!", 0, 0);
                log.info(" Docker is already available!");
                return true;
            }
            
            callback.onProgress(20, "Docker not found, installing Docker Engine...", 0, 0);
            
            // Try to find Docker in common installation paths first
            String[] possiblePaths = {
                "C:\\Program Files\\Docker\\Docker CLI\\docker.exe",
                "C:\\Program Files\\Docker\\Docker\\resources\\bin\\docker.exe",
                "C:\\ProgramData\\chocolatey\\lib\\docker\\tools\\docker.exe"
            };
            
            for (String path : possiblePaths) {
                if (Files.exists(Paths.get(path))) {
                    callback.onProgress(100, "Found Docker installation!", 0, 0);
                    log.info(" Found Docker at: {}", path);
                    return true;
                }
            }
            
            // Docker not found, install it automatically
            callback.onProgress(30, "Installing Docker Engine using winget...", 0, 0);
            
            // Create a callback wrapper that captures error messages
            ErrorCapturingCallback errorCallback = new ErrorCapturingCallback(callback);
            
            boolean installSuccess = setupDockerBackend(errorCallback);
            if (installSuccess) {
                callback.onProgress(100, "Docker Engine installed successfully!", 0, 0);
                log.info(" Docker Engine installed successfully!");
                return true;
            } else {
                // Use the captured error message if available
                String errorMsg = errorCallback.getLastErrorMessage();
                if (errorMsg.isEmpty()) {
                    errorMsg = "Docker Engine installation failed - check logs for details";
                }
                
                callback.onProgress(0, errorMsg, 0, 0);
                log.error(" {}", errorMsg);
                return false;
            }
            
        } catch (Exception e) {
            String errorMsg = "Setup failed: " + e.getMessage();
            log.error(" {}", errorMsg, e);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
        }
    }

    private boolean setupDockerBackend(ProgressCallback callback) {
        try {
            callback.onProgress(40, "Setting up embedded Docker from Git...", 0, 0);
            
            // Use manually cloned Docker repositories
            log.info(" Setting up embedded Docker from manually cloned repositories...");
            callback.onProgress(50, "Using manually cloned Docker repositories...", 0, 0);
            
            // Setup embedded Docker from manual clones
            return setupEmbeddedDockerFromGit(callback);
            
        } catch (Exception e) {
            String errorMsg = String.format("Failed to setup embedded Docker: %s", e.getMessage());
            log.error(" {}", errorMsg, e);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
        }
    }

    private boolean setupEmbeddedDockerFromGit(ProgressCallback callback) {
        try {
            log.info(" Setting up embedded Docker from Git repositories...");
            callback.onProgress(60, "Setting up embedded Docker from Git...", 0, 0);
            
            // Create embedded Docker directory
            String embeddedDir = createEmbeddedDockerDirectory();
            if (embeddedDir == null) {
                String errorMsg = "Failed to create embedded Docker directory";
                log.error(" {}", errorMsg);
                callback.onProgress(0, errorMsg, 0, 0);
                return false;
            }
            
            callback.onProgress(65, "Using manually cloned Docker CLI...", 0, 0);
            
            // Use manually cloned Docker CLI
            if (!downloadDockerCLIFromGit(embeddedDir, callback)) {
                String errorMsg = "Failed to access manually cloned Docker CLI";
                log.error(" {}", errorMsg);
                callback.onProgress(0, errorMsg, 0, 0);
                return false;
            }
            
            callback.onProgress(75, "Using manually cloned Docker Engine...", 0, 0);
            
            // Use manually cloned Docker Engine
            if (!downloadDockerEngineFromGit(embeddedDir, callback)) {
                String errorMsg = "Failed to access manually cloned Docker Engine";
                log.error(" {}", errorMsg);
                callback.onProgress(0, errorMsg, 0, 0);
                return false;
            }
            
            callback.onProgress(85, "Setting up embedded Docker daemon...", 0, 0);
            
            // Setup and start embedded Docker daemon
            if (!setupEmbeddedDockerDaemon(embeddedDir, callback)) {
                String errorMsg = "Failed to setup embedded Docker daemon";
                log.error(" {}", errorMsg);
                callback.onProgress(0, errorMsg, 0, 0);
                return false;
            }
            
            callback.onProgress(100, "Embedded Docker setup completed successfully!", 0, 0);
            log.info(" Embedded Docker setup completed successfully!");
            return true;
            
        } catch (Exception e) {
            String errorMsg = "Failed to setup embedded Docker from Git: " + e.getMessage();
            log.error(" {}", errorMsg, e);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
        }
    }
    
    private boolean installDockerDaemonInWSL2(ProgressCallback callback) {
        try {
            callback.onProgress(75, "Starting WSL2 Ubuntu and installing Docker daemon...", 0, 0);
            
            // First, start WSL2 Ubuntu distribution
            log.info(" Starting WSL2 Ubuntu distribution...");
            ProcessBuilder startWsl = new ProcessBuilder("wsl", "--distribution", "Ubuntu");
            startWsl.start();
            
            // Wait a moment for WSL2 to start up
            Thread.sleep(5000);
            
            callback.onProgress(78, "WSL2 Ubuntu started, testing connection...", 0, 0);
            
            // Test WSL2 connection first
            if (!testWSL2Connection()) {
                callback.onProgress(79, "WSL2 connection issue detected, attempting to fix...", 0, 0);
                
                // Try to fix common WSL2 issues
                if (fixWSL2Issues(callback)) {
                    callback.onProgress(80, "WSL2 issues fixed, testing connection again...", 0, 0);
                    if (!testWSL2Connection()) {
                        String errorMsg = "WSL2 Ubuntu is not responding properly after fixes. Please restart WSL2 manually.";
                        log.error(" {}", errorMsg);
                        callback.onProgress(0, errorMsg, 0, 0);
                        return false;
                    }
                } else {
                    String errorMsg = "WSL2 Ubuntu is not responding properly. Please restart WSL2.";
                    log.error(" {}", errorMsg);
                    callback.onProgress(0, errorMsg, 0, 0);
                    return false;
                }
            }
            
            callback.onProgress(80, "WSL2 connection verified, installing Docker daemon...", 0, 0);
            
            // Try multiple installation methods with better error handling
            if (installDockerMethod1(callback)) {
                return true;
            }
            
            callback.onProgress(85, "First method failed, trying alternative installation...", 0, 0);
            
            if (installDockerMethod2(callback)) {
                return true;
            }
            
            // All methods failed
            String errorMsg = "WSL2 issues persist. Please try these steps manually:\n" +
                            "1. Open PowerShell as Administrator\n" +
                            "2. Run: wsl --shutdown\n" +
                            "3. Run: wsl --update\n" +
                            "4. Restart your computer\n" +
                            "5. Try Docker setup again";
            log.error(" {}", errorMsg);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
            
        } catch (Exception e) {
            String errorMsg = "Failed to install Docker daemon in WSL2: " + e.getMessage();
            log.error(" {}", errorMsg, e);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
        }
    }
    
    private boolean testWSL2Connection() {
        try {
            // First test basic connection
            if (!testBasicWSL2Connection()) {
                log.debug("Basic WSL2 connection failed");
                return false;
            }
            
            // Then test with --exec flag
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "echo", "WSL2 is ready"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for a reasonable time
            boolean completed = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                return false;
            }
            
            // Finally test sudo access
            return testSudoAccess();
            
        } catch (Exception e) {
            log.debug("WSL2 connection test failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean testSudoAccess() {
        try {
            // Test if sudo works in WSL2
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "sudo", "echo", "sudo access confirmed"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for a reasonable time
            boolean completed = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("Sudo access test failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean fixWSL2Issues(ProgressCallback callback) {
        try {
            log.info(" Attempting to fix WSL2 service issues...");
            
            // Method 1: Try to terminate and restart WSL2
            callback.onProgress(79, "Terminating WSL2 Ubuntu...", 0, 0);
            ProcessBuilder terminate = new ProcessBuilder("wsl", "--terminate", "Ubuntu");
            terminate.start().waitFor();
            
            // Wait a moment
            Thread.sleep(3000);
            
            // Method 2: Try to shutdown WSL completely
            callback.onProgress(79, "Shutting down WSL completely...", 0, 0);
            ProcessBuilder shutdown = new ProcessBuilder("wsl", "--shutdown");
            shutdown.start().waitFor();
            
            // Wait longer for complete shutdown
            Thread.sleep(5000);
            
            // Method 3: Try to start WSL2 again
            callback.onProgress(79, "Starting WSL2 Ubuntu...", 0, 0);
            ProcessBuilder start = new ProcessBuilder("wsl", "--distribution", "Ubuntu");
            start.start();
            
            // Wait for startup
            Thread.sleep(8000);
            
            // Method 4: Test with a simple command first
            callback.onProgress(79, "Testing WSL2 connection...", 0, 0);
            if (testBasicWSL2Connection()) {
                log.info(" Basic WSL2 connection restored");
                return true;
            }
            
            // Method 5: Try to restart WSL service via PowerShell
            callback.onProgress(79, "Restarting WSL service...", 0, 0);
            if (restartWSLService()) {
                Thread.sleep(5000);
                return testBasicWSL2Connection();
            }
            
            // Method 6: Last resort - try to reset WSL2 completely
            callback.onProgress(79, "Attempting WSL2 reset...", 0, 0);
            if (resetWSL2Completely()) {
                Thread.sleep(10000); // Wait longer for reset
                return testBasicWSL2Connection();
            }
            
            log.warn(" All WSL2 recovery methods failed");
            return false;
            
        } catch (Exception e) {
            log.warn(" Failed to fix WSL2 issues: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean testBasicWSL2Connection() {
        try {
            // Test with a very basic command that doesn't require complex execution
            ProcessBuilder pb = new ProcessBuilder("wsl", "--distribution", "Ubuntu", "echo", "test");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for a reasonable time
            boolean completed = process.waitFor(15, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("Basic WSL2 connection test failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean restartWSLService() {
        try {
            // Try to restart WSL service using PowerShell
            ProcessBuilder pb = new ProcessBuilder(
                "powershell", "-Command", 
                "Get-Service -Name LxssManager | Restart-Service"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for service restart
            boolean completed = process.waitFor(30, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("WSL service restart failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean resetWSL2Completely() {
        try {
            log.info(" Attempting complete WSL2 reset...");
            
            // Method 1: Try to unregister and re-register Ubuntu
            ProcessBuilder unregister = new ProcessBuilder(
                "wsl", "--unregister", "Ubuntu"
            );
            unregister.start().waitFor();
            
            // Wait for unregistration
            Thread.sleep(5000);
            
            // Method 2: Try to install Ubuntu again
            ProcessBuilder install = new ProcessBuilder(
                "wsl", "--install", "-d", "Ubuntu"
            );
            install.start().waitFor();
            
            // Wait for installation
            Thread.sleep(15000);
            
            log.info(" WSL2 Ubuntu reset completed");
            return true;
            
        } catch (Exception e) {
            log.warn(" WSL2 reset failed: {}", e.getMessage());
            return false;
        }
    }
    
    private String createEmbeddedDockerDirectory() {
        try {
            // Use existing manually cloned repositories
            String appDir = System.getProperty("user.dir");
            
            // Check if cli and moby directories exist
            Path cliPath = Paths.get(appDir, "cli");
            Path enginePath = Paths.get(appDir, "moby");
            
            if (!Files.exists(cliPath)) {
                log.error(" Docker CLI directory not found. Please clone https://github.com/docker/cli.git to 'cli' folder");
                return null;
            }
            
            if (!Files.exists(enginePath)) {
                log.error(" Docker Engine directory not found. Please clone https://github.com/moby/moby.git to 'moby' folder");
                return null;
            }
            
            log.info(" Found manually cloned Docker repositories");
            return appDir; // Return root directory since repos are already there
            
        } catch (Exception e) {
            log.error(" Failed to verify Docker repositories: {}", e.getMessage());
            return null;
        }
    }
    
    private boolean downloadDockerCLIFromGit(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Using manually cloned Docker CLI...");
            
            // Use existing Docker CLI repository
            String cliDir = embeddedDir + File.separator + "cli";
            Path cliPath = Paths.get(cliDir);
            
            if (Files.exists(cliPath)) {
                log.info(" Using manually cloned Docker CLI from: {}", cliDir);
                callback.onProgress(67, "Using manually cloned Docker CLI...", 0, 0);
                return true;
            } else {
                log.error(" Docker CLI directory not found at: {}", cliDir);
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to access Docker CLI repository: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean downloadDockerEngineFromGit(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Using manually cloned Docker Engine...");
            
            // Use existing Docker Engine repository
            String engineDir = embeddedDir + File.separator + "moby";
            Path enginePath = Paths.get(engineDir);
            
            if (Files.exists(enginePath)) {
                log.info(" Using manually cloned Docker Engine from: {}", engineDir);
                callback.onProgress(77, "Using manually cloned Docker Engine...", 0, 0);
                return true;
            } else {
                log.error(" Docker Engine directory not found at: {}", engineDir);
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to access Docker Engine repository: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean setupEmbeddedDockerDaemon(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Setting up embedded Docker daemon...");
            
            callback.onProgress(87, "Checking for pre-built Docker binaries...", 0, 0);
            
            // Try to use pre-built binaries first (faster)
            if (usePrebuiltDockerBinaries(embeddedDir, callback)) {
                callback.onProgress(95, "Starting embedded Docker daemon...", 0, 0);
                
                // Start embedded Docker daemon
                if (!startEmbeddedDockerDaemon(embeddedDir, callback)) {
                    log.error(" Failed to start embedded Docker daemon");
                    return false;
                }
                
                log.info(" Embedded Docker daemon setup completed with pre-built binaries");
                return true;
            }
            
            String errorMsg = "Pre-built Docker binaries are required. Source compilation is disabled in this build.";
            log.error(" {}", errorMsg);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
            
        } catch (Exception e) {
            log.error(" Failed to setup embedded Docker daemon: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean buildDockerCLI(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Building Docker CLI...");
            
            String cliDir = embeddedDir + File.separator + "cli";
            
            // Check if we're on Windows and use appropriate build command
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // Use Windows build commands
                ProcessBuilder pb = new ProcessBuilder(
                    "cmd", "/c", "cd", cliDir, "&&", "go", "build", "-o", "docker.exe", "."
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                
                boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
                if (!completed) {
                    process.destroyForcibly();
                    return false;
                }
                
                return process.exitValue() == 0;
            } else {
                // Use Unix build commands
                ProcessBuilder pb = new ProcessBuilder(
                    "bash", "-c", "cd " + cliDir + " && go build -o docker ."
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                
                boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
                if (!completed) {
                    process.destroyForcibly();
                    return false;
                }
                
                return process.exitValue() == 0;
            }
            
        } catch (Exception e) {
            log.error(" Failed to build Docker CLI: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean buildDockerEngine(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Building Docker Engine...");
            
            String engineDir = embeddedDir + File.separator + "moby";
            
            // Check if we're on Windows and use appropriate build commands
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                // Use Windows build commands
                ProcessBuilder pb = new ProcessBuilder(
                    "cmd", "/c", "cd", engineDir, "&&", "go", "build", "-o", "dockerd.exe", "."
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                
                boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
                if (!completed) {
                    process.destroyForcibly();
                    return false;
                }
                
                return process.exitValue() == 0;
            } else {
                // Use Unix build commands
                ProcessBuilder pb = new ProcessBuilder(
                    "bash", "-c", "cd " + engineDir + " && go build -o dockerd ."
                );
                pb.redirectErrorStream(true);
                Process process = pb.start();
                
                boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
                if (!completed) {
                    process.destroyForcibly();
                    return false;
                }
                
                return process.exitValue() == 0;
            }
            
        } catch (Exception e) {
            log.error(" Failed to build Docker Engine: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean startEmbeddedDockerDaemon(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Starting embedded Docker daemon...");
            
            String dockerdPath = embeddedDir + File.separator + "moby" + File.separator;
            if (System.getProperty("os.name").toLowerCase().contains("windows")) {
                dockerdPath += "dockerd.exe";
            } else {
                dockerdPath += "dockerd";
            }
            
            // Start the embedded Docker daemon
            ProcessBuilder pb = new ProcessBuilder(dockerdPath);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait a moment for daemon to start
            Thread.sleep(5000);
            
            // Test if daemon is running
            if (testEmbeddedDockerDaemon()) {
                log.info(" Embedded Docker daemon started successfully");
                return true;
            } else {
                log.error(" Embedded Docker daemon failed to start");
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to start embedded Docker daemon: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean testEmbeddedDockerDaemon() {
        try {
            // Test if embedded Docker daemon is responding
            ProcessBuilder pb = new ProcessBuilder("docker", "info");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            boolean completed = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            return process.exitValue() == 0;
            
        } catch (Exception e) {
            log.debug("Embedded Docker daemon test failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isGoAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("go", "version");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            boolean completed = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                log.info(" Go compiler found and available");
                return true;
            } else {
                log.warn(" Go compiler not working properly");
                return false;
            }
            
        } catch (Exception e) {
            log.debug("Go availability check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean usePrebuiltDockerBinaries(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Attempting to use pre-built Docker binaries...");
            
            // Check if we have pre-built binaries in the repositories
            String cliDir = embeddedDir + File.separator + "cli";
            String engineDir = embeddedDir + File.separator + "moby";
            
            // Look for pre-built binaries
            Path dockerExe = Paths.get(cliDir, "docker.exe");
            Path dockerdExe = Paths.get(engineDir, "dockerd.exe");
            
            if (Files.exists(dockerExe) && Files.exists(dockerdExe)) {
                log.info(" Found pre-built Docker binaries");
                callback.onProgress(90, "Using pre-built Docker binaries...", 0, 0);
                return true;
            }
            
            // Try to download pre-built binaries
            callback.onProgress(88, "Downloading pre-built Docker binaries...", 0, 0);
            
            if (downloadPrebuiltDockerBinaries(embeddedDir, callback)) {
                log.info(" Downloaded pre-built Docker binaries");
                callback.onProgress(90, "Pre-built Docker binaries ready...", 0, 0);
                return true;
            }
            
            log.info(" Pre-built binaries not available, will build from source");
            return false;
            
        } catch (Exception e) {
            log.warn(" Pre-built binary setup failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean downloadPrebuiltDockerBinaries(String embeddedDir, ProgressCallback callback) {
        try {
            log.info(" Downloading pre-built Docker binaries...");
            
            // Create binaries directory
            String binariesDir = embeddedDir + File.separator + "binaries";
            Path binariesPath = Paths.get(binariesDir);
            if (!Files.exists(binariesPath)) {
                Files.createDirectories(binariesPath);
            }
            
            callback.onProgress(89, "Downloading Docker CLI binary...", 0, 0);
            
            // Download Docker CLI binary for Windows
            String cliUrl = "https://download.docker.com/win/static/stable/x86_64/docker-24.0.7.zip";
            String cliZip = binariesDir + File.separator + "docker-cli.zip";
            
            if (downloadFile(cliUrl, cliZip, callback)) {
                // Extract and copy docker.exe to cli folder
                if (extractDockerBinary(cliZip, embeddedDir + File.separator + "cli", "docker.exe")) {
                    log.info(" Docker CLI binary downloaded and extracted");
                    return true;
                }
            }
            
            log.warn(" Failed to download pre-built Docker binaries");
            return false;
            
        } catch (Exception e) {
            log.warn(" Pre-built binary download failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean downloadFile(String url, String targetPath, ProgressCallback callback) {
        try {
            // Simple file download implementation
            // In a real implementation, you'd want to use a proper HTTP client
            log.info(" Downloading: {}", url);
            callback.onProgress(89, "Downloading Docker binary...", 0, 0);
            
            // For now, return false to indicate download not implemented
            // This would need a proper HTTP client implementation
            return false;
            
        } catch (Exception e) {
            log.warn(" File download failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean extractDockerBinary(String zipPath, String targetDir, String binaryName) {
        try {
            // Simple extraction implementation
            // In a real implementation, you'd want to use a proper ZIP library
            log.info(" Extracting: {} to {}", zipPath, targetDir);
            
            // For now, return false to indicate extraction not implemented
            // This would need a proper ZIP extraction implementation
            return false;
            
        } catch (Exception e) {
            log.warn(" Binary extraction failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean installDockerMethod1(ProgressCallback callback) {
        try {
            log.info(" Trying Docker installation method 1: get.docker.com script...");
            
            // Method 1: Use the official get.docker.com script
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "bash", "-c",
                "curl -fsSL https://get.docker.com -o get-docker.sh && chmod +x get-docker.sh && sudo sh get-docker.sh"
            );
            
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for installation with timeout
            boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                log.warn(" Method 1 timed out");
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                callback.onProgress(90, "Docker daemon installed via method 1, starting service...", 0, 0);
                return startDockerServiceInWSL2(callback);
            } else {
                log.warn(" Method 1 failed with exit code: {}", exitCode);
                return false;
            }
            
        } catch (Exception e) {
            log.warn(" Method 1 failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean installDockerMethod2(ProgressCallback callback) {
        try {
            log.info(" Trying Docker installation method 2: apt package manager...");
            
            // Method 2: Use apt package manager
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "bash", "-c",
                "sudo apt-get update && sudo apt-get install -y docker.io"
            );
            
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for installation with timeout
            boolean completed = process.waitFor(600, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                log.warn(" Method 2 timed out");
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                callback.onProgress(90, "Docker daemon installed via method 2, starting service...", 0, 0);
                return startDockerServiceInWSL2(callback);
            } else {
                log.warn(" Method 2 failed with exit code: {}", exitCode);
                return false;
            }
            
        } catch (Exception e) {
            log.warn(" Method 2 failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean startDockerServiceInWSL2(ProgressCallback callback) {
        try {
            callback.onProgress(95, "Starting Docker service in WSL2...", 0, 0);
            
            // Start Docker service in WSL2
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "sudo", "service", "docker", "start"
            );
            
            pb.redirectErrorStream(true);
            Process process = pb.start();
            int exitCode = process.waitFor();
            
            if (exitCode == 0) {
                callback.onProgress(100, "Docker daemon running in WSL2! Ready to use.", 0, 0);
                log.info(" Docker daemon successfully started in WSL2");
                return true;
            } else {
                String errorMsg = "Failed to start Docker service in WSL2";
                log.error(" {}", errorMsg);
                callback.onProgress(0, errorMsg, 0, 0);
                return false;
            }
            
        } catch (Exception e) {
            String errorMsg = "Failed to start Docker service in WSL2: " + e.getMessage();
            log.error(" {}", errorMsg, e);
            callback.onProgress(0, errorMsg, 0, 0);
            return false;
        }
    }
    
    private boolean isDockerRunningInWSL2() {
        try {
            // Check if Docker is running in WSL2
            ProcessBuilder pb = new ProcessBuilder(
                "wsl", "--distribution", "Ubuntu", "--exec", "docker", "info"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for a reasonable time
            boolean completed = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("Docker WSL2 check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isWSL2Available() {
        try {
            // Check if WSL2 is available and has distributions
            ProcessBuilder pb = new ProcessBuilder("wsl", "--list", "--verbose");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Capture output to check for WSL2 distributions
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            int exitCode = process.waitFor();
            String outputStr = output.toString();
            
            // Check if we have any WSL2 distributions
            if (exitCode == 0 && outputStr.contains("2")) {
                log.info(" WSL2 is available with distributions");
                return true;
            } else {
                log.warn(" WSL2 not available or no distributions found: {}", outputStr);
                return false;
            }
            
        } catch (Exception e) {
            log.debug("WSL2 availability check failed: {}", e.getMessage());
            return false;
        }
    }

    private boolean addDockerToPath() {
        try {
            log.info(" Attempting to add Docker to system PATH...");
            
            // Get the Docker installation path from winget
            String dockerPath = "C:\\Users\\" + System.getProperty("user.name") + 
                              "\\AppData\\Local\\Microsoft\\WinGet\\Packages\\Docker.DockerCLI_Microsoft.Winget.Source_8wekyb3d8bbwe\\docker";
            
            Path dockerExePath = Paths.get(dockerPath, "docker.exe");
            if (!Files.exists(dockerExePath)) {
                log.warn(" Docker executable not found at expected path: {}", dockerExePath);
                return false;
            }
            
            log.info(" Found Docker at: {}", dockerExePath);
            
            // Get current PATH
            String currentPath = System.getenv("PATH");
            if (currentPath == null) {
                currentPath = "";
            }
            
            // Check if Docker path is already in PATH
            if (currentPath.contains(dockerPath)) {
                log.info(" Docker path already in PATH");
                return true;
            }
            
            // Add Docker path to PATH
            String newPath = currentPath + ";" + dockerPath;
            
            // Try to update system PATH using setx command
            try {
                ProcessBuilder pb = new ProcessBuilder(
                    "setx", "PATH", newPath
                );
                Process process = pb.start();
                int exitCode = process.waitFor();
                
                if (exitCode == 0) {
                    log.info(" Successfully updated system PATH using setx");
                    return true;
                } else {
                    log.error(" Failed to update system PATH using setx, exit code: {}", exitCode);
                    return false;
                }
                
            } catch (Exception setxError) {
                log.error(" Failed to update system PATH: {}", setxError.getMessage());
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Failed to add Docker to PATH: {}", e.getMessage(), e);
            return false;
        }
    }

    private boolean isDockerDaemonRunning() {
        try {
            // Try to run a simple Docker command that requires daemon
            ProcessBuilder pb = new ProcessBuilder("docker", "info");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Wait for a reasonable time
            boolean completed = process.waitFor(10, java.util.concurrent.TimeUnit.SECONDS);
            
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("Docker daemon check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private String getDockerInstallationStatus() {
        if (!isEmbeddedDockerAvailable()) {
            return "Docker CLI not found";
        }
        
        if (!isDockerDaemonRunning()) {
            return "Docker CLI found but daemon not running";
        }
        
        return "Docker fully functional";
    }

    public String getDockerCommand() {
        return "docker"; // Use system PATH
    }

    public interface ProgressCallback {
        void onProgress(int percentage, String status, long bytesDownloaded, long totalBytes);
    }
    
    // Helper class to capture error messages from the installation process
    private static class ErrorCapturingCallback implements ProgressCallback {
        private final ProgressCallback originalCallback;
        private String lastErrorMessage = "";
        
        public ErrorCapturingCallback(ProgressCallback originalCallback) {
            this.originalCallback = originalCallback;
        }
        
        @Override
        public void onProgress(int percentage, String status, long bytesDownloaded, long totalBytes) {
            // Forward the progress to the original callback
            originalCallback.onProgress(percentage, status, bytesDownloaded, totalBytes);
            
            // Capture error messages (when percentage is 0, it usually means an error)
            if (percentage == 0 && status != null && !status.isEmpty()) {
                lastErrorMessage = status;
            }
        }
        
        public String getLastErrorMessage() {
            return lastErrorMessage;
        }
    }
}
