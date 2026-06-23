package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.WSL2Troubleshooter;
import com.docker.setudockpk.service.WSL2Troubleshooter.WSL2HealthReport;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/wsl2")
@CrossOrigin(origins = "*")
public class WSL2TroubleshooterController {

    @Autowired
    private WSL2Troubleshooter wsl2Troubleshooter;

    /**
     * Get comprehensive WSL2 health report
     */
    @GetMapping("/health")
    public ResponseEntity<WSL2HealthReport> getWSL2Health() {
        try {
            log.info(" Running WSL2 health check...");
            WSL2HealthReport report = wsl2Troubleshooter.checkWSL2Health();
            return ResponseEntity.ok(report);
        } catch (Exception e) {
            log.error("Failed to get WSL2 health report: {}", e.getMessage(), e);
            WSL2HealthReport errorReport = new WSL2HealthReport();
            errorReport.setError("Failed to generate health report: " + e.getMessage());
            return ResponseEntity.internalServerError().body(errorReport);
        }
    }

    /**
     * Attempt to fix WSL2 issues automatically
     */
    @PostMapping("/fix")
    public ResponseEntity<Map<String, Object>> attemptWSL2Fix() {
        try {
            log.info(" Attempting to fix WSL2 issues...");
            
            // First get current health status
            WSL2HealthReport currentHealth = wsl2Troubleshooter.checkWSL2Health();
            
            // Attempt to fix issues
            boolean fixSuccess = wsl2Troubleshooter.attemptWSL2Fix(currentHealth);
            
            // Get updated health status
            WSL2HealthReport updatedHealth = wsl2Troubleshooter.checkWSL2Health();
            
            Map<String, Object> response = new HashMap<>();
            response.put("fixAttempted", true);
            response.put("fixSuccess", fixSuccess);
            response.put("previousHealth", currentHealth);
            response.put("currentHealth", updatedHealth);
            
            if (fixSuccess) {
                response.put("message", "WSL2 issues fixed successfully!");
                log.info(" WSL2 issues fixed successfully!");
            } else {
                response.put("message", "Some WSL2 issues could not be fixed automatically. Check recommendations.");
                log.warn(" Some WSL2 issues could not be fixed automatically");
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Failed to attempt WSL2 fix: {}", e.getMessage(), e);
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("fixAttempted", false);
            errorResponse.put("error", "Failed to attempt fix: " + e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }

    /**
     * Get manual troubleshooting steps
     */
    @GetMapping("/troubleshooting-steps")
    public ResponseEntity<Map<String, Object>> getTroubleshootingSteps() {
        try {
            Map<String, Object> steps = new HashMap<>();
            
            steps.put("step1", "Enable WSL Feature");
            steps.put("step1Details", "Open Control Panel > Programs > Turn Windows features on or off > Check 'Windows Subsystem for Linux'");
            
            steps.put("step2", "Enable Virtualization");
            steps.put("step2Details", "Restart computer and enter BIOS/UEFI > Enable Intel VT-x, AMD-V, or SVM > Save and restart");
            
            steps.put("step3", "Install WSL2 Kernel Update");
            steps.put("step3Details", "Open PowerShell as Administrator > Run: wsl --update");
            
            steps.put("step4", "Set WSL2 as Default");
            steps.put("step4Details", "Open PowerShell as Administrator > Run: wsl --set-default-version 2");
            
            steps.put("step5", "Install Ubuntu Distribution");
            steps.put("step5Details", "Open PowerShell as Administrator > Run: winget install Canonical.Ubuntu.2204");
            
            steps.put("step6", "Verify Installation");
            steps.put("step6Details", "Run: wsl --list --verbose to verify Ubuntu is running on WSL2");
            
            steps.put("commonIssues", new String[]{
                "Exit code 6 usually means insufficient permissions or missing dependencies",
                "WSL2 requires Windows 10 version 2004 or higher (Build 19041 or higher)",
                "Virtualization must be enabled in BIOS/UEFI settings",
                "Some antivirus software may block WSL2 operations"
            });
            
            return ResponseEntity.ok(steps);
            
        } catch (Exception e) {
            log.error("Failed to get troubleshooting steps: {}", e.getMessage(), e);
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("error", "Failed to get troubleshooting steps: " + e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }

    /**
     * Check if system meets WSL2 requirements
     */
    @GetMapping("/requirements-check")
    public ResponseEntity<Map<String, Object>> checkWSL2Requirements() {
        try {
            Map<String, Object> requirements = new HashMap<>();
            
            // Check Windows version
            String windowsVersion = System.getProperty("os.version");
            boolean windowsVersionOk = isWindowsVersionCompatible(windowsVersion);
            requirements.put("windowsVersion", windowsVersion);
            requirements.put("windowsVersionOk", windowsVersionOk);
            
            // Check if running on Windows
            boolean isWindows = System.getProperty("os.name").toLowerCase().contains("windows");
            requirements.put("isWindows", isWindows);
            
            // Check architecture
            String architecture = System.getProperty("os.arch");
            boolean architectureOk = architecture.equals("amd64") || architecture.equals("x86_64");
            requirements.put("architecture", architecture);
            requirements.put("architectureOk", architectureOk);
            
            // Overall compatibility
            boolean overallCompatible = isWindows && windowsVersionOk && architectureOk;
            requirements.put("overallCompatible", overallCompatible);
            
            if (!overallCompatible) {
                requirements.put("incompatibilityReason", getIncompatibilityReason(requirements));
            }
            
            return ResponseEntity.ok(requirements);
            
        } catch (Exception e) {
            log.error("Failed to check WSL2 requirements: {}", e.getMessage(), e);
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("error", "Failed to check requirements: " + e.getMessage());
            return ResponseEntity.internalServerError().body(errorResponse);
        }
    }
    
    private boolean isWindowsVersionCompatible(String version) {
        try {
            // Parse Windows version (e.g., "10.0.22635")
            String[] parts = version.split("\\.");
            if (parts.length >= 2) {
                int major = Integer.parseInt(parts[0]);
                int minor = Integer.parseInt(parts[1]);
                
                // WSL2 requires Windows 10 version 2004 or higher (Build 19041 or higher)
                // This corresponds to major=10, minor=0, build >= 19041
                if (major == 10 && minor == 0) {
                    if (parts.length >= 3) {
                        int build = Integer.parseInt(parts[2]);
                        return build >= 19041;
                    }
                }
            }
            return false;
        } catch (Exception e) {
            log.debug("Failed to parse Windows version: {}", e.getMessage());
            return false;
        }
    }
    
    private String getIncompatibilityReason(Map<String, Object> requirements) {
        if (!(Boolean) requirements.get("isWindows")) {
            return "WSL2 is only available on Windows";
        }
        
        if (!(Boolean) requirements.get("windowsVersionOk")) {
            return "Windows version must be 10.0.19041 or higher for WSL2";
        }
        
        if (!(Boolean) requirements.get("architectureOk")) {
            return "WSL2 requires 64-bit Windows (x64 architecture)";
        }
        
        return "Unknown compatibility issue";
    }
}
