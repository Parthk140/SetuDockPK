package com.docker.setudockpk.platform;

// Platform implementations will be injected by Spring
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Platform manager interface for SetuDockPK
 * Provides platform-specific implementations for different operating systems
 */
public interface PlatformManager {
    
    /**
     * Get the platform type
     */
    PlatformDetector.Platform getPlatform();
    
    /**
     * Setup the platform environment
     */
    void setupEnvironment();
    
    /**
     * Get Docker socket path for this platform
     */
    String getDockerSocket();
    
    /**
     * Get containerd socket path for this platform
     */
    String getContainerdSocket();
    
    /**
     * Cleanup platform resources
     */
    void cleanup();
    
    /**
     * Check if platform prerequisites are met
     */
    boolean checkPrerequisites();
    
    /**
     * Get platform-specific binary path
     */
    String getBinaryPath(String binaryName);
    
    /**
     * Execute platform-specific command
     */
    Process executeCommand(String... command);
    
    /**
     * Check if a process is running
     */
    boolean isProcessRunning(String processName);
    
    /**
     * Get platform-specific data directory
     */
    String getDataDirectory();
    
    /**
     * Get platform-specific log directory
     */
    String getLogDirectory();
}
