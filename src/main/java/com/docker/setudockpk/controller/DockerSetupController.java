package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.WSLDistroSetupService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/docker")
@RequiredArgsConstructor
public class DockerSetupController {

    private final WSLDistroSetupService wslService;
    private final DockerApiService dockerApi;

    @GetMapping("/system-info")
    public ResponseEntity<Map<String, Object>> getSystemInfo() {
        try {
            log.info("🔍 Checking system status...");
            
            // Simple checks: WSL availability, distro existence, and Docker readiness
            boolean wslAvailable = checkWSLAvailability();
            boolean distroExists = wslService.isDistroExists();
            boolean dockerReady = false;
            
            // Only check Docker if distro exists
            if (distroExists) {
                try {
                    dockerReady = dockerApi.isDockerReady();
                } catch (Exception e) {
                    log.warn("Docker not ready: {}", e.getMessage());
                }
            }
            
            boolean setupRequired = !(wslAvailable && distroExists && dockerReady);
            
            log.info("📊 Status: WSL={}, Distro={}, Docker={}, SetupRequired={}", 
                    wslAvailable, distroExists, dockerReady, setupRequired);
            
            Map<String, Object> response = new HashMap<>();
            response.put("wslAvailable", wslAvailable);
            response.put("setupRequired", setupRequired);
            response.put("setuDockInstalled", !setupRequired);
            
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            log.error("❌ Error checking system status: {}", e.getMessage());
            Map<String, Object> errorResponse = new HashMap<>();
            errorResponse.put("wslAvailable", false);
            errorResponse.put("setupRequired", true);
            errorResponse.put("setuDockInstalled", false);
            return ResponseEntity.ok(errorResponse);
        }
    }
    
    private boolean checkWSLAvailability() {
        try {
            ProcessBuilder pb = new ProcessBuilder("wsl", "--status");
            Process process = pb.start();
            int exitCode = process.waitFor();
            boolean available = exitCode == 0;
            log.info("🔍 WSL Availability Check: {}", available ? "Available" : "Not Available");
            return available;
        } catch (Exception e) {
            log.warn("❌ WSL Availability Check failed: {}", e.getMessage());
            return false;
        }
    }
    

    @GetMapping("/system-detail")
    public ResponseEntity<Map<String, Object>> getSystemDetail() {
        Map<String, Object> out = new HashMap<>();
        boolean distroExists = wslService.isDistroExists();
        out.put("distroName", wslService.getDistroName());
        out.put("distroExists", distroExists);

        String containerdStatus = "unknown";
        String dockerdStatus = "unknown";
        if (distroExists) {
            containerdStatus = wslService.isContainerdRunning() ? "running" : "stopped";
            dockerdStatus = wslService.isDockerdRunning() ? "running" : "stopped";
        }
        out.put("containerdStatus", containerdStatus);
        out.put("dockerdStatus", dockerdStatus);

        boolean dockerReady = false;
        String dockerVersion = "unknown";
        int containerCount = 0;
        
        // Only check Docker API if distro exists
        if (distroExists) {
            try {
                dockerReady = dockerApi.isDockerReady();
                dockerVersion = dockerApi.getDockerVersion();
                
        try {
            var list = dockerApi.listContainers();
            containerCount = list != null ? list.size() : 0;
        } catch (Exception ignored) {}
            } catch (Exception e) {
                // Docker API not ready yet
                dockerReady = false;
                dockerVersion = "not available";
            }
        }
        
        out.put("dockerApiReady", dockerReady);
        out.put("dockerVersion", dockerVersion);
        out.put("containerCount", containerCount);

        return ResponseEntity.ok(out);
    }
}
