package com.docker.setudockpk.platform.impl;

import com.docker.setudockpk.platform.PlatformDetector;
import com.docker.setudockpk.platform.PlatformManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.io.File;

import java.util.concurrent.TimeUnit;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.BufferedReader;

/**
 * Windows WSL2 platform manager for SetuDockPK
 * Handles WSL2 integration on Windows systems
 */
@Component
@Slf4j
public class WindowsWSL2PlatformManager implements PlatformManager {
    
    private static final String DATA_DIR = "/var/lib/setudockpk";
    private static final String LOG_DIR = "/var/log/setudockpk";
    private static final String BIN_DIR = DATA_DIR + "/bin";
    
    // Windows paths for config files (created on Windows, used by WSL2)
    private static final String WINDOWS_CONFIG_DIR = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "config";
    private static final String WINDOWS_DATA_DIR = System.getProperty("user.home") + File.separator + ".setudockpk" + File.separator + "data";
    
    // Dynamic WSL distribution detection
    private String detectedWSLDistro = null;
    
    @Override
    public PlatformDetector.Platform getPlatform() {
        return PlatformDetector.Platform.WINDOWS_WSL2;
    }
    
    
    @Override
public String getDockerSocket() {
    // For WSL2, Docker daemon listens on TCP port 2375
    return "tcp://0.0.0.0:2375";
}

    @Override
    public String getContainerdSocket() {
        // For WSL2, containerd uses Unix socket inside WSL2
        // We'll need to use a different approach for Windows access
        return "unix:///run/containerd/containerd.sock";
    }

    
    @Override
    public void cleanup() {
        log.info("Cleaning up Windows WSL2 environment...");
        // WSL2 cleanup is handled by the WSL2 system
    }
    
    @Override
    public boolean checkPrerequisites() {
        log.info("Checking Windows WSL2 prerequisites...");
        
        try {
            // Check WSL2 installation
            if (!isWSL2Installed()) {
                log.warn("WSL2 not installed - will use Windows-native fallback");
                return false;
            }
            
            // Detect available WSL distributions
            String wslDistro = detectWSLDistribution();
            if (wslDistro == null) {
                log.warn("No WSL distribution found - will use Windows-native fallback");
                return false;
            }
            
            detectedWSLDistro = wslDistro;
            log.info("Windows WSL2 prerequisites check passed - using distro: {}", wslDistro);
            return true;
            
        } catch (Exception e) {
            log.error("Windows WSL2 prerequisites check failed", e);
            return false;
        }
    }
    
    @Override
    public void setupEnvironment() {
        log.info("Setting up Windows WSL2 environment...");
        
        try {
            // Check if WSL2 is available
            if (detectedWSLDistro == null || detectedWSLDistro.trim().isEmpty()) {
                log.warn("No WSL distribution available - skipping WSL2 setup");
                log.info(" To enable Docker functionality, please install WSL2:");
                log.info("   1. Run: wsl --install");
                log.info("   2. Restart your computer");
                log.info("   3. Install Ubuntu: wsl --install -d Ubuntu");
                return;
            }
            
            // Install WSL2 if not present
            if (!isWSL2Installed()) {
                installWSL2();
            }
            
            // Detect and setup WSL distribution
            String wslDistro = detectWSLDistribution();
            if (wslDistro == null) {
                log.warn("No WSL distribution found - installing Ubuntu as default");
                installUbuntu();
                wslDistro = "Ubuntu";
            }
            detectedWSLDistro = wslDistro;
            
            // Setup WSL2 environment
            setupWSL2Environment();
            
            // Setup port forwarding
            setupPortForwarding();
            
            log.info("Windows WSL2 environment setup complete");
            
        } catch (Exception e) {
            log.error("Failed to setup Windows WSL2 environment", e);
            log.warn(" Continuing without WSL2 - Docker functionality will be limited");
        }
    }
    
    @Override
    public String getBinaryPath(String binaryName) {
        // On Windows, binaries run in WSL2 with detected distro
        String distro = detectedWSLDistro != null ? detectedWSLDistro : "Ubuntu";
        return "wsl -d " + distro + " -u root -- " + BIN_DIR + "/" + binaryName;
    }
    
    @Override
    public Process executeCommand(String... command) {
        try {
            // Prepend wsl command for WSL2 execution with detected distro
            String distro = detectedWSLDistro != null ? detectedWSLDistro : "Ubuntu";
            String[] wslCommand = new String[command.length + 4];
            wslCommand[0] = "wsl";
            wslCommand[1] = "-d";
            wslCommand[2] = distro;
            wslCommand[3] = "-u";
            wslCommand[4] = "root";
            wslCommand[5] = "--";
            System.arraycopy(command, 0, wslCommand, 6, command.length);
            
            ProcessBuilder pb = new ProcessBuilder(wslCommand);
            return pb.start();
        } catch (Exception e) {
            log.error("Failed to execute WSL2 command: {}", String.join(" ", command), e);
            return null;
        }
    }
    
    @Override
    public boolean isProcessRunning(String processName) {
        try {
            String distro = detectedWSLDistro != null ? detectedWSLDistro : "Ubuntu";
            Process process = Runtime.getRuntime().exec("wsl -d " + distro + " -u root -- pgrep -f " + processName);
            boolean finished = process.waitFor(5, TimeUnit.SECONDS);
            int exitCode = finished ? process.exitValue() : -1;
            return exitCode == 0;
        } catch (Exception e) {
            log.debug("Process check failed for: {}", processName, e);
            return false;
        }
    }
    
    @Override
    public String getDataDirectory() {
        // Return Windows path for config files, but WSL2 path for actual data
        return WINDOWS_DATA_DIR;
    }
    
    @Override
    public String getLogDirectory() {
        return LOG_DIR;
    }
    
    public String getWSL2DataDirectory() {
        return DATA_DIR;
    }
    
    public String getWSL2LogDirectory() {
        return LOG_DIR;
    }
    
    public String getDetectedWSLDistro() {
        return detectedWSLDistro;
    }
    
    private boolean isWSL2Installed() {
        try {
            Process process = Runtime.getRuntime().exec("wsl --version");
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            int exitCode = finished ? process.exitValue() : -1;
            return exitCode == 0;
        } catch (Exception e) {
            log.debug("WSL2 not installed", e);
            return false;
        }
    }
    
    private void installWSL2() {
        log.info("Installing WSL2...");
        
        try {
            // Enable WSL feature
            Process enableWSL = Runtime.getRuntime().exec("dism.exe /online /enable-feature /featurename:Microsoft-Windows-Subsystem-Linux /all /norestart");
            enableWSL.waitFor(60, TimeUnit.SECONDS);
            
            // Enable Virtual Machine Platform
            Process enableVM = Runtime.getRuntime().exec("dism.exe /online /enable-feature /featurename:VirtualMachinePlatform /all /norestart");
            enableVM.waitFor(60, TimeUnit.SECONDS);
            
            // Install WSL2
            Process installWSL2 = Runtime.getRuntime().exec("wsl --install");
            installWSL2.waitFor(300, TimeUnit.SECONDS);
            
            log.info("WSL2 installation initiated. Please restart your computer.");
            
        } catch (Exception e) {
            log.error("Failed to install WSL2", e);
            throw new RuntimeException("WSL2 installation failed", e);
        }
    }
    
    private String detectWSLDistribution() {
        try {
            log.info("Detecting WSL distributions...");
            Process process = Runtime.getRuntime().exec("wsl -l -q");
            boolean finished = process.waitFor(10, TimeUnit.SECONDS);
            int exitCode = finished ? process.exitValue() : -1;
            
            if (exitCode == 0) {
                // Read output to find available distributions
                try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        line = line.trim();
                        log.debug("WSL output line: '{}'", line);
                        if (!line.isEmpty() && !line.equals("(Default)")) {
                            // Clean up the distribution name - remove any extra spaces and normalize
                            String cleanDistro = line.replaceAll("\\s+", "").replaceAll("[^a-zA-Z0-9.-]", "");
                            log.info("Found WSL distribution: '{}' (cleaned: '{}')", line, cleanDistro);
                            return cleanDistro;
                        }
                    }
                }
                
                // Also try the verbose version to get more info
                log.info("No distributions found with -q flag, trying verbose mode...");
                process = Runtime.getRuntime().exec("wsl -l -v");
                boolean verboseFinished = process.waitFor(10, TimeUnit.SECONDS);
                exitCode = verboseFinished ? process.exitValue() : -1;
                if (exitCode == 0) {
                    try (var reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            line = line.trim();
                            log.debug("WSL verbose output line: '{}'", line);
                            if (!line.isEmpty() && !line.equals("(Default)") && !line.startsWith("NAME")) {
                                // Extract distribution name (first column) and clean it
                                String[] parts = line.split("\\s+");
                                if (parts.length > 0) {
                                    String distro = parts[0].replaceAll("\\s+", "").replaceAll("[^a-zA-Z0-9.-]", "");
                                    log.info("Found WSL distribution (verbose): '{}' (cleaned: '{}')", parts[0], distro);
                                    return distro;
                                }
                            }
                        }
                    }
                }
            }
            
            log.warn("No WSL distributions found. Exit code: {}", exitCode);
            return null;
        } catch (Exception e) {
            log.error("Error detecting WSL distributions", e);
            return null;
        }
    }
    
    private void installUbuntu() {
        log.info("Installing Ubuntu in WSL2...");
        
        try {
            Process process = Runtime.getRuntime().exec("wsl --install -d Ubuntu");
            process.waitFor(300, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.error("Failed to install Ubuntu", e);
            throw new RuntimeException("Ubuntu installation failed", e);
        }
    }
    
    private void setupWSL2Environment()  throws IOException, InterruptedException {
        log.info("Setting up WSL2 environment...");
        
        // Ensure we have a valid distribution before proceeding
        if (detectedWSLDistro == null || detectedWSLDistro.trim().isEmpty()) {
            log.warn("Cannot setup WSL2 environment - no distribution detected");
            log.info(" Skipping WSL2 environment setup - Docker functionality will be limited");
            return;
        }
        
        log.info(" WSL2 environment ready - using pre-configured custom distro");
        log.info("🐳 Docker binaries are pre-installed and configured");
        log.info(" Rancher Desktop approach: Let Docker services start independently");
        
        // Skip complex setup commands - the distro is already configured by setup script
        // This matches Rancher Desktop's approach: minimal runtime setup
        log.info(" WSL2 environment setup complete - Docker will be available shortly");
    }
    
    public void deployBinaries() throws IOException, InterruptedException {
        log.info(" Container runtime binaries already deployed in custom WSL2 distro");
        
        // Skip binary deployment - the custom distro has pre-installed binaries
        // All necessary setup was done during rootfs creation
    }
    
    private void setupPortForwarding() throws IOException, InterruptedException {
        log.info("Setting up port forwarding...");
        
        // Check if we have a valid distribution
        if (detectedWSLDistro == null || detectedWSLDistro.trim().isEmpty()) {
            log.warn("Cannot setup port forwarding - no WSL distribution detected");
            log.info(" Skipping port forwarding setup - Docker functionality will be limited");
            return;
        }
        
        try {
            // Forward Docker API port
            Process dockerForward = Runtime.getRuntime().exec(
                "netsh interface portproxy add v4tov4 listenport=2375 listenaddress=0.0.0.0 connectport=2375 connectaddress=localhost"
            );
            dockerForward.waitFor(10, TimeUnit.SECONDS);
            
            // Forward containerd API port
            Process containerdForward = Runtime.getRuntime().exec(
                "netsh interface portproxy add v4tov4 listenport=2376 listenaddress=0.0.0.0 connectport=2376 connectaddress=localhost"
            );
            containerdForward.waitFor(10, TimeUnit.SECONDS);
            
            log.info("Port forwarding configured");
            
        } catch (Exception e) {
            log.error("Failed to setup port forwarding", e);
            throw new RuntimeException("Port forwarding setup failed", e);
        }
    }
    
    private int executeWSLCommand(String command) throws IOException, InterruptedException {
        // Ensure we have a valid distribution
        if (detectedWSLDistro == null || detectedWSLDistro.trim().isEmpty()) {
            log.warn("Cannot execute WSL command - no distribution detected");
            return -1;
        }
        
        // Clean the distribution name - remove all spaces
        String cleanDistro = detectedWSLDistro.replaceAll("\\s+", "");
        log.info("Executing WSL command: {} (original distro: '{}', cleaned: '{}')", command, detectedWSLDistro, cleanDistro);
        
        // Log the exact command being executed
        String[] cmdArray = {"wsl", "-d", cleanDistro, "-u", "root", "--", "sh", "-c", command};
        log.info("ProcessBuilder command array: {}", java.util.Arrays.toString(cmdArray));
        
        // Use the cleaned distribution name
        ProcessBuilder pb = new ProcessBuilder(cmdArray);
        pb.redirectErrorStream(true);
        Process process = pb.start();
    
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                log.info("[WSL] {}", line);
            }
        }
    
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            log.warn("WSL command failed with exit code {}: {}", exitCode, command);
        } else {
            log.info("WSL command succeeded: {}", command);
        }
        
        return exitCode;
    }
    
    
}

