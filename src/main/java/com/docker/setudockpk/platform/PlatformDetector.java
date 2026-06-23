package com.docker.setudockpk.platform;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Paths;

/**
 * Platform detection service for SetuDockPK
 * Detects the current platform and determines the appropriate execution method
 */
@Component
@Slf4j
public class PlatformDetector {
    
    public enum Platform {
        WINDOWS_WSL2("Windows WSL2"),
        UNSUPPORTED("Unsupported");
        
        private final String description;
        
        Platform(String description) {
            this.description = description;
        }
        
        public String getDescription() {
            return description;
        }
    }
    
    /**
     * Detect the current platform
     */
    public Platform detectPlatform() {
        String osName = System.getProperty("os.name").toLowerCase();
        String osArch = System.getProperty("os.arch").toLowerCase();
        
        log.info("Detecting platform - OS: {}, Arch: {}", osName, osArch);
        
        if (osName.contains("windows")) {
            log.info("Windows environment detected");
            return Platform.WINDOWS_WSL2;
        }
        
        log.warn("Unsupported platform: {}. SetuDockPK only supports Windows with WSL2", osName);
        return Platform.UNSUPPORTED;
    }
    
    
}
