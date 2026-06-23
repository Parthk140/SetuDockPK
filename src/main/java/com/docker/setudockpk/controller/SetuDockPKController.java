package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.SetuDockPKCoreService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * REST controller for SetuDockPK core functionality
 * Provides endpoints for managing SetuDockPK services
 */
@RestController
@RequestMapping("/api/setudockpk")
@Slf4j
public class SetuDockPKController {
    
    @Autowired
    private SetuDockPKCoreService setuDockPKCoreService;
    
    /**
     * Get SetuDockPK status
     */
    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getStatus() {
        Map<String, Object> status = new HashMap<>();
        
        status.put("running", setuDockPKCoreService.isRunning());
        status.put("platform", setuDockPKCoreService.getPlatform().getDescription());
        status.put("dockerSocket", setuDockPKCoreService.getDockerSocket());
        status.put("containerdSocket", setuDockPKCoreService.getContainerdSocket());
        status.put("detailedStatus", setuDockPKCoreService.getDetailedStatus());
        
        return ResponseEntity.ok(status);
    }
    
    /**
     * Start SetuDockPK services
     */
    @PostMapping("/start")
    public ResponseEntity<Map<String, Object>> startServices() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = setuDockPKCoreService.startServices();
            response.put("success", success);
            
            if (success) {
                response.put("message", "SetuDockPK services started successfully");
                response.put("status", setuDockPKCoreService.getStatus());
            } else {
                response.put("message", "Failed to start SetuDockPK services");
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error starting SetuDockPK services", e);
            response.put("success", false);
            response.put("message", "Error starting services: " + e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
    
    /**
     * Stop SetuDockPK services
     */
    @PostMapping("/stop")
    public ResponseEntity<Map<String, Object>> stopServices() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = setuDockPKCoreService.stopServices();
            response.put("success", success);
            
            if (success) {
                response.put("message", "SetuDockPK services stopped successfully");
            } else {
                response.put("message", "Failed to stop SetuDockPK services");
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error stopping SetuDockPK services", e);
            response.put("success", false);
            response.put("message", "Error stopping services: " + e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
    
    /**
     * Restart SetuDockPK services
     */
    @PostMapping("/restart")
    public ResponseEntity<Map<String, Object>> restartServices() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean success = setuDockPKCoreService.restartServices();
            response.put("success", success);
            
            if (success) {
                response.put("message", "SetuDockPK services restarted successfully");
                response.put("status", setuDockPKCoreService.getStatus());
            } else {
                response.put("message", "Failed to restart SetuDockPK services");
            }
            
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error("Error restarting SetuDockPK services", e);
            response.put("success", false);
            response.put("message", "Error restarting services: " + e.getMessage());
            return ResponseEntity.internalServerError().body(response);
        }
    }
    
    /**
     * Get detailed status information
     */
    @GetMapping("/status/detailed")
    public ResponseEntity<Map<String, Object>> getDetailedStatus() {
        Map<String, Object> response = new HashMap<>();
        
        response.put("status", setuDockPKCoreService.getDetailedStatus());
        response.put("platform", setuDockPKCoreService.getPlatform().getDescription());
        response.put("running", setuDockPKCoreService.isRunning());
        
        return ResponseEntity.ok(response);
    }
    
    /**
     * Health check endpoint
     */
    @GetMapping("/health")
    public ResponseEntity<Map<String, Object>> healthCheck() {
        Map<String, Object> health = new HashMap<>();
        
        health.put("status", setuDockPKCoreService.isRunning() ? "UP" : "DOWN");
        health.put("platform", setuDockPKCoreService.getPlatform().getDescription());
        health.put("timestamp", System.currentTimeMillis());
        
        return ResponseEntity.ok(health);
    }
}
