package com.docker.setudockpk.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Service
public class WSL2Troubleshooter {

    /**
     * Comprehensive WSL2 health check
     */
    public WSL2HealthReport checkWSL2Health() {
        WSL2HealthReport report = new WSL2HealthReport();
        
        try {
            // Check Windows version
            report.setWindowsVersion(getWindowsVersion());
            
            // Check WSL feature status
            report.setWslFeatureEnabled(isWSLFeatureEnabled());
            
            // Check WSL2 availability
            report.setWsl2Available(isWSL2Available());
            
            // Check for Ubuntu distribution
            report.setUbuntuDistributionAvailable(isUbuntuDistributionAvailable());
            
            // Check WSL2 kernel
            report.setWsl2KernelAvailable(isWSL2KernelAvailable());
            
            // Check virtualization
            report.setVirtualizationEnabled(isVirtualizationEnabled());
            
            // Generate recommendations
            report.setRecommendations(generateRecommendations(report));
            
        } catch (Exception e) {
            log.error("WSL2 health check failed: {}", e.getMessage(), e);
            report.setError("Health check failed: " + e.getMessage());
        }
        
        return report;
    }
    
    /**
     * Attempt to fix common WSL2 issues
     */
    public boolean attemptWSL2Fix(WSL2HealthReport report) {
        try {
            if (!report.isWslFeatureEnabled()) {
                log.info(" Enabling WSL feature...");
                if (enableWSLFeature()) {
                    report.setWslFeatureEnabled(true);
                } else {
                    return false;
                }
            }
            
            if (!report.isWsl2Available()) {
                log.info(" Setting WSL2 as default version...");
                if (setWSL2AsDefault()) {
                    report.setWsl2Available(true);
                } else {
                    return false;
                }
            }
            
            if (!report.isUbuntuDistributionAvailable()) {
                log.info(" Installing Ubuntu distribution...");
                if (installUbuntuDistribution()) {
                    report.setUbuntuDistributionAvailable(true);
                } else {
                    return false;
                }
            }
            
            if (!report.isWsl2KernelAvailable()) {
                log.info(" Installing WSL2 kernel update...");
                if (installWSL2Kernel()) {
                    report.setWsl2KernelAvailable(true);
                } else {
                    return false;
                }
            }
            
            return true;
            
        } catch (Exception e) {
            log.error("WSL2 fix attempt failed: {}", e.getMessage(), e);
            return false;
        }
    }
    
    private String getWindowsVersion() {
        try {
            ProcessBuilder pb = new ProcessBuilder("ver");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            process.waitFor();
            return output.toString().trim();
            
        } catch (Exception e) {
            log.debug("Failed to get Windows version: {}", e.getMessage());
            return "Unknown";
        }
    }
    
    private boolean isWSLFeatureEnabled() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                "powershell", "-Command", 
                "Get-WindowsOptionalFeature -Online -FeatureName Microsoft-Windows-Subsystem-Linux | Select-Object -ExpandProperty State"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            int exitCode = process.waitFor();
            String outputStr = output.toString().trim();
            
            return exitCode == 0 && outputStr.equalsIgnoreCase("Enabled");
            
        } catch (Exception e) {
            log.debug("WSL feature check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isWSL2Available() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--list", "--verbose");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            int exitCode = process.waitFor();
            String outputStr = output.toString();
            
            return exitCode == 0 && outputStr.contains("2");
            
        } catch (Exception e) {
            log.debug("WSL2 availability check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isUbuntuDistributionAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--list", "--verbose");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            int exitCode = process.waitFor();
            String outputStr = output.toString();
            
            return exitCode == 0 && outputStr.toLowerCase().contains("ubuntu");
            
        } catch (Exception e) {
            log.debug("Ubuntu distribution check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isWSL2KernelAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--update");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            int exitCode = process.waitFor();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.debug("WSL2 kernel check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean isVirtualizationEnabled() {
        try {
            ProcessBuilder pb = new ProcessBuilder(
                "powershell", "-Command", 
                "Get-ComputerInfo -Property 'HyperVRequirementVirtualizationFirmwareEnabled' | Select-Object -ExpandProperty HyperVRequirementVirtualizationFirmwareEnabled"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            StringBuilder output = new StringBuilder();
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            
            int exitCode = process.waitFor();
            String outputStr = output.toString().trim();
            
            return exitCode == 0 && outputStr.equalsIgnoreCase("True");
            
        } catch (Exception e) {
            log.debug("Virtualization check failed: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean enableWSLFeature() {
        try {
            log.info(" Enabling WSL feature using dism...");
            
            ProcessBuilder pb = new ProcessBuilder(
                "dism.exe", "/online", "/enable-feature", "/featurename:Microsoft-Windows-Subsystem-Linux", "/all", "/norestart"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            boolean completed = process.waitFor(300, java.util.concurrent.TimeUnit.SECONDS);
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            return process.exitValue() == 0;
            
        } catch (Exception e) {
            log.error("Failed to enable WSL feature: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean setWSL2AsDefault() {
        try {
            log.info(" Setting WSL2 as default version...");
            
            ProcessBuilder pb = new ProcessBuilder("wsl", "--set-default-version", "2");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            int exitCode = process.waitFor();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.error("Failed to set WSL2 as default: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean installUbuntuDistribution() {
        try {
            log.info(" Installing Ubuntu distribution...");
            
            ProcessBuilder pb = new ProcessBuilder(
                "winget", "install", "Canonical.Ubuntu.2204"
            );
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            boolean completed = process.waitFor(300, java.util.concurrent.TimeUnit.SECONDS);
            if (!completed) {
                process.destroyForcibly();
                return false;
            }
            
            int exitCode = process.exitValue();
            if (exitCode == 0) {
                // Wait for installation to complete
                Thread.sleep(10000);
                return true;
            }
            
            return false;
            
        } catch (Exception e) {
            log.error("Failed to install Ubuntu distribution: {}", e.getMessage());
            return false;
        }
    }
    
    private boolean installWSL2Kernel() {
        try {
            log.info(" Installing WSL2 kernel update...");
            
            ProcessBuilder pb = new ProcessBuilder("wsl", "--update");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            int exitCode = process.waitFor();
            return exitCode == 0;
            
        } catch (Exception e) {
            log.error("Failed to install WSL2 kernel: {}", e.getMessage());
            return false;
        }
    }
    
    private List<String> generateRecommendations(WSL2HealthReport report) {
        List<String> recommendations = new ArrayList<>();
        
        if (!report.isWslFeatureEnabled()) {
            recommendations.add("Enable WSL feature in Windows Features (Control Panel > Programs > Turn Windows features on or off)");
            recommendations.add("Restart your computer after enabling WSL");
        }
        
        if (!report.isVirtualizationEnabled()) {
            recommendations.add("Enable virtualization in BIOS/UEFI settings (Intel VT-x, AMD-V, or SVM)");
            recommendations.add("Enable Hyper-V in Windows Features");
        }
        
        if (!report.isWsl2Available()) {
            recommendations.add("Update WSL to version 2: wsl --set-default-version 2");
            recommendations.add("Install WSL2 kernel update: wsl --update");
        }
        
        if (!report.isUbuntuDistributionAvailable()) {
            recommendations.add("Install Ubuntu distribution: winget install Canonical.Ubuntu.2204");
            recommendations.add("Or install from Microsoft Store: Ubuntu 22.04.2 LTS");
        }
        
        if (report.isWsl2Available() && report.isUbuntuDistributionAvailable()) {
            recommendations.add("WSL2 setup looks good! Try running the Docker installation again");
        }
        
        return recommendations;
    }
    
    public static class WSL2HealthReport {
        private String windowsVersion;
        private boolean wslFeatureEnabled;
        private boolean wsl2Available;
        private boolean ubuntuDistributionAvailable;
        private boolean wsl2KernelAvailable;
        private boolean virtualizationEnabled;
        private List<String> recommendations;
        private String error;
        
        // Getters and setters
        public String getWindowsVersion() { return windowsVersion; }
        public void setWindowsVersion(String windowsVersion) { this.windowsVersion = windowsVersion; }
        
        public boolean isWslFeatureEnabled() { return wslFeatureEnabled; }
        public void setWslFeatureEnabled(boolean wslFeatureEnabled) { this.wslFeatureEnabled = wslFeatureEnabled; }
        
        public boolean isWsl2Available() { return wsl2Available; }
        public void setWsl2Available(boolean wsl2Available) { this.wsl2Available = wsl2Available; }
        
        public boolean isUbuntuDistributionAvailable() { return ubuntuDistributionAvailable; }
        public void setUbuntuDistributionAvailable(boolean ubuntuDistributionAvailable) { this.ubuntuDistributionAvailable = ubuntuDistributionAvailable; }
        
        public boolean isWsl2KernelAvailable() { return wsl2KernelAvailable; }
        public void setWsl2KernelAvailable(boolean wsl2KernelAvailable) { this.wsl2KernelAvailable = wsl2KernelAvailable; }
        
        public boolean isVirtualizationEnabled() { return virtualizationEnabled; }
        public void setVirtualizationEnabled(boolean virtualizationEnabled) { this.virtualizationEnabled = virtualizationEnabled; }
        
        public List<String> getRecommendations() { return recommendations; }
        public void setRecommendations(List<String> recommendations) { this.recommendations = recommendations; }
        
        public String getError() { return error; }
        public void setError(String error) { this.error = error; }
    }
}
