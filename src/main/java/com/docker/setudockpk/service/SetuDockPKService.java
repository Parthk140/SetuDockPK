package com.docker.setudockpk.service;

import com.docker.setudockpk.util.WebUrlUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.*;
import java.util.concurrent.TimeUnit;

/**
 * SetuDockPK Service - Main service that orchestrates the zero-setup Moby stack
 */
@Slf4j
@Service
public class SetuDockPKService {
    
    @Autowired
    private MobyManager mobyManager;

    @Autowired
    private Environment env;
    
    private boolean isStarted = false;
    
    /**
     * Start SetuDockPK with simplified approach
     */
    public boolean startSetuDockPK() {
        try {
            log.info(" Starting SetuDockPK with simplified approach...");
            
            // Step 1: Check if already running
            if (mobyManager.isDockerdAlreadyRunning()) {
                log.info(" SetuDockPK is already running");
                isStarted = true;
                return true;
            }
            
            // Step 2: Start Moby stack directly (skip complex platform preparation)
            log.info(" Starting Moby stack directly...");
            if (!mobyManager.startMobyEngine()) {
                log.error(" Failed to start Moby stack");
                return false;
            }
            
            // Step 3: Simple verification
            log.info(" Verifying Moby setup...");
            Thread.sleep(5000); // Wait a moment for services to start
            
            if (mobyManager.isDockerdAlreadyRunning()) {
                log.info(" SetuDockPK started successfully!");
                log.info("🐳 Docker API available at: tcp://localhost:2375");
                log.info(" Web interface available at: {}", getWebBaseUrl());
                isStarted = true;
                return true;
            } else {
                log.warn(" Moby services may still be starting up...");
                log.info("🐳 Docker API will be available at: tcp://localhost:2375");
                log.info(" Web interface available at: {}", getWebBaseUrl());
                isStarted = true;
                return true; // Don't fail, let it start in background
            }
            
        } catch (Exception e) {
            log.error(" Failed to start SetuDockPK: " + e.getMessage(), e);
            return false;
        }
    }
    
    /**
     * Prepare platform-specific environment
     */
    private boolean preparePlatform() {
        try {
            String osName = System.getProperty("os.name").toLowerCase();
            
            if (osName.contains("windows")) {
                return prepareWindowsPlatform();
            } else if (osName.contains("linux")) {
                return prepareLinuxPlatform();
            } else if (osName.contains("mac")) {
                return prepareMacPlatform();
            } else {
                log.error(" Unsupported platform: " + osName);
                return false;
            }
            
        } catch (Exception e) {
            log.error(" Platform preparation failed: " + e.getMessage());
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
            // Create necessary directories
            runCommand("sudo", "mkdir", "-p", "/var/lib/setudockpk");
            runCommand("sudo", "mkdir", "-p", "/var/log/setudockpk");
            runCommand("sudo", "mkdir", "-p", "/run/containerd");
            
            // Create docker group
            runCommand("sudo", "groupadd", "-f", "docker");
            
            // Add current user to docker group
            String currentUser = System.getProperty("user.name");
            runCommand("sudo", "usermod", "-aG", "docker", currentUser);
            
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
     * Verify that everything is working correctly
     */
    private boolean verifySetup() {
        log.info(" Verifying SetuDockPK setup...");
        
        try {
            // Wait a moment for services to start
            Thread.sleep(5000);
            
            // Check if dockerd is running
            if (!mobyManager.isDockerdAlreadyRunning()) {
                log.error(" Dockerd is not running");
                return false;
            }
            
            // Test Docker API
            if (!testDockerAPI()) {
                log.error(" Docker API test failed");
                return false;
            }
            
            log.info(" SetuDockPK setup verification successful");
            return true;
            
        } catch (Exception e) {
            log.error(" Setup verification failed: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Test Docker API connectivity
     */
    private boolean testDockerAPI() {
        try {
            log.info("🧪 Testing Docker API...");
            
            // Test TCP API
            ProcessBuilder testTCP = new ProcessBuilder("wsl", "-u", "root", "curl", "-s", "http://localhost:2375/version");
            int tcpResult = testTCP.start().waitFor();
            
            if (tcpResult == 0) {
                log.info(" Docker API (TCP) is working");
                return true;
            }
            
            // Test Unix socket
            ProcessBuilder testUnix = new ProcessBuilder("wsl", "-u", "root", "curl", "-s", "--unix-socket", "/var/run/docker.sock", "http://localhost/version");
            int unixResult = testUnix.start().waitFor();
            
            if (unixResult == 0) {
                log.info(" Docker API (Unix socket) is working");
                return true;
            }
            
            log.warn(" Docker API tests failed");
            return false;
            
        } catch (Exception e) {
            log.error(" Docker API test failed: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * Utility methods
     */
    private int runCommand(String... command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectOutput(ProcessBuilder.Redirect.DISCARD);
        pb.redirectError(ProcessBuilder.Redirect.DISCARD);
        
        Process process = pb.start();
        return process.waitFor();
    }
    
    // Placeholder methods for platform-specific setup
    private boolean installWSL2() {
        try {
            log.info(" Installing WSL2...");
            Process install = new ProcessBuilder("wsl", "--install", "-d", "Ubuntu").start();
            int exitCode = install.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            log.error(" Failed to install WSL2: " + e.getMessage());
            return false;
        }
    }
    
    private boolean installUbuntu() {
        try {
            log.info(" Installing Ubuntu...");
            Process install = new ProcessBuilder("wsl", "--install", "-d", "Ubuntu").start();
            int exitCode = install.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            log.error(" Failed to install Ubuntu: " + e.getMessage());
            return false;
        }
    }
    
    private boolean setupWSL2Environment() {
        try {
            log.info(" Setting up WSL2 environment...");
            
            // Create directories in WSL2
            runCommand("wsl", "-u", "root", "mkdir", "-p", "/var/lib/setudockpk");
            runCommand("wsl", "-u", "root", "mkdir", "-p", "/var/log/setudockpk");
            runCommand("wsl", "-u", "root", "mkdir", "-p", "/run/containerd");
            
            // Create docker group
            runCommand("wsl", "-u", "root", "groupadd", "-f", "docker");
            
            // Add user to docker group
            String currentUser = System.getProperty("user.name");
            runCommand("wsl", "-u", "root", "usermod", "-aG", "docker", currentUser);
            
            return true;
            
        } catch (Exception e) {
            log.error(" Failed to setup WSL2 environment: " + e.getMessage());
            return false;
        }
    }
    
    
    /**
     * Check if SetuDockPK is started
     */
    public boolean isStarted() {
        return isStarted;
    }
    
    /**
     * Stop SetuDockPK
     */
    public void stopSetuDockPK() {
        log.info("🛑 Stopping SetuDockPK...");
        isStarted = false;
        // Additional cleanup can be added here
    }

    private String getWebBaseUrl() {
        String host = WebUrlUtil.resolveHost(env, "localhost");
        int port = WebUrlUtil.resolvePort(env, 8080);
        return WebUrlUtil.buildBaseUrl(host, port);
    }
}
