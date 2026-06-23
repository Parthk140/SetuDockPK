package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.MobyManager;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.Image;
import com.github.dockerjava.api.model.Info;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/docker")
@CrossOrigin(origins = "*")
public class DockerApiController {

    @Autowired
    private DockerApiService dockerApiService;
    
    @Autowired
    private MobyManager mobyManager;

    // Moby Engine Management

    @GetMapping("/moby/status")
    public ResponseEntity<Map<String, Object>> getMobyStatus() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean isRunning = mobyManager.isMobyRunning();
            String status = mobyManager.getMobyStatus();
            
            response.put("success", true);
            response.put("running", isRunning);
            response.put("status", status);
            response.put("dataDir", mobyManager.getMobyDataDir());
            response.put("socketPath", mobyManager.getDockerSocketPath());
            
        } catch (Exception e) {
            log.error(" Failed to get Moby status: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/moby/start")
    public ResponseEntity<Map<String, Object>> startMoby() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean started = mobyManager.startMobyEngine();
            
            if (started) {
                // Initialize Docker API client after Moby starts
                dockerApiService.initializeDockerClient();
            }
            
            response.put("success", started);
            if (started) {
                response.put("message", "Moby engine started successfully");
            } else {
                response.put("message", "Failed to start Moby engine");
            }
            
        } catch (Exception e) {
            log.error(" Failed to start Moby: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/moby/stop")
    public ResponseEntity<Map<String, Object>> stopMoby() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean stopped = mobyManager.stopMobyEngine();
            
            response.put("success", stopped);
            if (stopped) {
                response.put("message", "Moby engine stopped successfully");
            } else {
                response.put("message", "Failed to stop Moby engine");
            }
            
        } catch (Exception e) {
            log.error(" Failed to stop Moby: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    // Container Management

    @GetMapping("/containers")
    public ResponseEntity<Map<String, Object>> listContainers(@RequestParam(defaultValue = "false") boolean all) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            List<Container> containers = all ? 
                dockerApiService.listContainers() : 
                dockerApiService.listRunningContainers();
            
            response.put("success", true);
            response.put("containers", containers);
            response.put("count", containers.size());
            
        } catch (Exception e) {
            log.error(" Failed to list containers: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/containers/create")
    public ResponseEntity<Map<String, Object>> createContainer(
            @RequestParam String image,
            @RequestParam String name,
            @RequestParam(required = false) String[] cmd,
            @RequestParam(required = false) String[] env) {
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            var container = (cmd != null || env != null) ?
                dockerApiService.createContainer(image, name, cmd, env) :
                dockerApiService.createContainer(image, name);
            
            if (container != null) {
                response.put("success", true);
                response.put("container", container);
                response.put("message", "Container created successfully");
            } else {
                response.put("success", false);
                response.put("message", "Failed to create container");
            }
            
        } catch (Exception e) {
            log.error(" Failed to create container: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/containers/{containerId}/start")
    public ResponseEntity<Map<String, Object>> startContainer(@PathVariable String containerId) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean started = dockerApiService.startContainer(containerId);
            
            response.put("success", started);
            if (started) {
                response.put("message", "Container started successfully");
            } else {
                response.put("message", "Failed to start container");
            }
            
        } catch (Exception e) {
            log.error(" Failed to start container: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/containers/{containerId}/stop")
    public ResponseEntity<Map<String, Object>> stopContainer(@PathVariable String containerId) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean stopped = dockerApiService.stopContainer(containerId);
            
            response.put("success", stopped);
            if (stopped) {
                response.put("message", "Container stopped successfully");
            } else {
                response.put("message", "Failed to stop container");
            }
            
        } catch (Exception e) {
            log.error(" Failed to stop container: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/containers/{containerId}/restart")
    public ResponseEntity<Map<String, Object>> restartContainer(@PathVariable String containerId) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean restarted = dockerApiService.restartContainer(containerId);
            
            response.put("success", restarted);
            if (restarted) {
                response.put("message", "Container restarted successfully");
            } else {
                response.put("message", "Failed to restart container");
            }
            
        } catch (Exception e) {
            log.error(" Failed to restart container: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/containers/{containerId}")
    public ResponseEntity<Map<String, Object>> removeContainer(
            @PathVariable String containerId,
            @RequestParam(defaultValue = "false") boolean force) {
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean removed = dockerApiService.removeContainer(containerId, force);
            
            response.put("success", removed);
            if (removed) {
                response.put("message", "Container removed successfully");
            } else {
                response.put("message", "Failed to remove container");
            }
            
        } catch (Exception e) {
            log.error(" Failed to remove container: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    // Image Management

    @GetMapping("/images")
    public ResponseEntity<Map<String, Object>> listImages() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            List<Image> images = dockerApiService.listImages();
            
            response.put("success", true);
            response.put("images", images);
            response.put("count", images.size());
            
        } catch (Exception e) {
            log.error(" Failed to list images: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @PostMapping("/images/pull")
    public ResponseEntity<Map<String, Object>> pullImage(@RequestParam String image) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean pulled = dockerApiService.pullImage(image);
            
            response.put("success", pulled);
            if (pulled) {
                response.put("message", "Image pulled successfully");
            } else {
                response.put("message", "Failed to pull image");
            }
            
        } catch (Exception e) {
            log.error(" Failed to pull image: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/images/{imageId}")
    public ResponseEntity<Map<String, Object>> removeImage(@PathVariable String imageId) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean removed = dockerApiService.removeImage(imageId);
            
            response.put("success", removed);
            if (removed) {
                response.put("message", "Image removed successfully");
            } else {
                response.put("message", "Failed to remove image");
            }
            
        } catch (Exception e) {
            log.error(" Failed to remove image: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    // Utility Endpoints

    @PostMapping("/containers/{containerId}/exec")
    public ResponseEntity<Map<String, Object>> executeCommand(
            @PathVariable String containerId,
            @RequestParam String command) {
        
        Map<String, Object> response = new HashMap<>();
        
        try {
            String output = dockerApiService.executeCommand(containerId, command);
            
            response.put("success", true);
            response.put("output", output);
            
        } catch (Exception e) {
            log.error(" Failed to execute command: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @GetMapping("/containers/{containerId}/logs")
    public ResponseEntity<Map<String, Object>> getContainerLogs(@PathVariable String containerId) {
        Map<String, Object> response = new HashMap<>();
        
        try {
            String logs = dockerApiService.getContainerLogs(containerId);
            
            response.put("success", true);
            response.put("logs", logs);
            
        } catch (Exception e) {
            log.error(" Failed to get container logs: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @GetMapping("/info")
    public ResponseEntity<Map<String, Object>> getDockerInfo() {
        log.info("🔍 DockerApiController: Frontend requested Docker info via /api/docker/info");
        Map<String, Object> response = new HashMap<>();
        
        try {
            log.info("🐳 DockerApiController: Getting Docker info from service...");
            Info info = dockerApiService.getDockerInfo();
            String version = dockerApiService.getDockerVersion();
            
            log.info("📋 DockerApiController: Docker info received: {}", info);
            log.info("📋 DockerApiController: Docker version: {}", version);
            
            response.put("success", true);
            response.put("info", info);
            response.put("version", version);
            
            log.info("✅ DockerApiController: Successfully prepared response for frontend");
            log.info("📤 DockerApiController: Sending response: {}", response);
            
        } catch (Exception e) {
            log.error("❌ DockerApiController: Failed to get Docker info: {}", e.getMessage(), e);
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getDockerStatus() {
        Map<String, Object> response = new HashMap<>();
        
        try {
            boolean mobyRunning = mobyManager.isMobyRunning();
            boolean dockerReady = dockerApiService.isDockerReady();
            
            response.put("success", true);
            response.put("mobyRunning", mobyRunning);
            response.put("dockerReady", dockerReady);
            response.put("status", mobyRunning && dockerReady ? "Ready" : "Not Ready");
            
        } catch (Exception e) {
            log.error(" Failed to get Docker status: {}", e.getMessage());
            response.put("success", false);
            response.put("error", e.getMessage());
        }
        
        return ResponseEntity.ok(response);
    }
}
