package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.ContainerDto;
import com.docker.setudockpk.service.DockerApiService;
import com.github.dockerjava.api.model.Container;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/containers")
public class ContainerController {

    @Autowired
    private DockerApiService dockerService;
    
    private long lastDockerNotReadyLogTime = 0;
    private static final long LOG_THROTTLE_INTERVAL = 30000; // 30 seconds
    
    /**
     * Check if Docker is ready and log warning only occasionally
     */
    private boolean checkDockerReadyWithThrottledLogging() {
        if (!dockerService.isDockerReady()) {
            long currentTime = System.currentTimeMillis();
            if (currentTime - lastDockerNotReadyLogTime > LOG_THROTTLE_INTERVAL) {
                log.warn(" Docker not ready (suppressing similar warnings for 30s)");
                lastDockerNotReadyLogTime = currentTime;
            }
            return false;
        }
        return true;
    }

    @GetMapping
    public ResponseEntity<List<ContainerDto>> listContainers() {
        try {
            // Silent check - no logging for polling
            if (!dockerService.isDockerReady()) {
                return ResponseEntity.ok(List.of());
            }
            
            List<Container> containers = dockerService.listContainers();
            List<ContainerDto> containerDtos = ContainerDto.fromApiContainers(containers);
            
            return ResponseEntity.ok(containerDtos);
            
        } catch (Exception e) {
            log.error(" Failed to list containers: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/status")
    public ResponseEntity<Map<String, Object>> getDockerStatus() {
        try {
            boolean dockerReady = dockerService.isDockerReady();
            
            Map<String, Object> status = new HashMap<>();
            status.put("dockerReady", dockerReady);
            status.put("status", dockerReady ? "ready" : "not_ready");
            status.put("message", dockerReady ? "Docker is ready" : "Docker is not ready");
            status.put("timestamp", System.currentTimeMillis());
            
            if (dockerReady) {
                try {
                    List<Container> containers = dockerService.listContainers();
                    status.put("containerCount", containers.size());
                    log.info(" Docker status check: Ready with {} containers", containers.size());
                } catch (Exception e) {
                    status.put("containerCount", 0);
                    status.put("error", "Failed to count containers: " + e.getMessage());
                    log.warn(" Docker ready but failed to count containers: {}", e.getMessage());
                }
            } else {
                status.put("containerCount", 0);
                log.info(" Docker status check: Not ready");
            }
            
            return ResponseEntity.ok(status);
            
        } catch (Exception e) {
            log.error(" Failed to check Docker status: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "dockerReady", false,
                "status", "error",
                "message", "Error checking Docker status: " + e.getMessage(),
                "timestamp", System.currentTimeMillis()
            ));
        }
    }

    @PostMapping("/{id}/start")
    public ResponseEntity<Map<String, Object>> startContainer(@PathVariable String id) {
        try {
            log.info(" Starting container: {}", id);
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            boolean success = dockerService.startContainer(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", success);
            response.put("message", success ? "Container started successfully" : "Failed to start container");
            
            log.info(" Container start result: {}", success);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to start container {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error starting container: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/{id}/stop")
    public ResponseEntity<Map<String, Object>> stopContainer(@PathVariable String id) {
        try {
            log.info(" Stopping container: {}", id);
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            boolean success = dockerService.stopContainer(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", success);
            response.put("message", success ? "Container stopped successfully" : "Failed to stop container");
            
            log.info(" Container stop result: {}", success);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to stop container {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error stopping container: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/{id}/restart")
    public ResponseEntity<Map<String, Object>> restartContainer(@PathVariable String id) {
        try {
            log.info(" Restarting container: {}", id);
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            // Stop then start the container
            boolean stopSuccess = dockerService.stopContainer(id);
            if (!stopSuccess) {
                return ResponseEntity.ok(Map.of(
                    "success", false,
                    "message", "Failed to stop container for restart"
                ));
            }
            
            // Wait a moment for the container to stop
            Thread.sleep(2000);
            
            boolean startSuccess = dockerService.startContainer(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", startSuccess);
            response.put("message", startSuccess ? "Container restarted successfully" : "Failed to restart container");
            
            log.info(" Container restart result: {}", startSuccess);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to restart container {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error restarting container: " + e.getMessage()
            ));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> removeContainer(
            @PathVariable String id,
            @RequestParam(defaultValue = "false") boolean force) {
        try {
            log.info(" Removing container: {} (force: {})", id, force);
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            // For now, we'll ignore the force parameter since the new method doesn't support it
            boolean success = dockerService.removeContainer(id);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", success);
            response.put("message", success ? "Container removed successfully" : "Failed to remove container");
            
            log.info(" Container remove result: {}", success);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to remove container {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error removing container: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/start-all")
    public ResponseEntity<Map<String, Object>> startAllContainers() {
        try {
            log.info(" Starting all containers...");
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            List<Container> containers = dockerService.listContainers();
            int startedCount = 0;
            
            for (Container container : containers) {
                if (!"running".equalsIgnoreCase(container.getState())) {
                    if (dockerService.startContainer(container.getId())) {
                        startedCount++;
                    }
                }
            }
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("startedCount", startedCount);
            response.put("message", "Started " + startedCount + " containers");
            
            log.info(" Started {} containers", startedCount);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to start all containers: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error starting all containers: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/stop-all")
    public ResponseEntity<Map<String, Object>> stopAllContainers() {
        try {
            log.info(" Stopping all containers...");
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            List<Container> containers = dockerService.listContainers();
            int stoppedCount = 0;
            
            for (Container container : containers) {
                if ("running".equalsIgnoreCase(container.getState())) {
                    if (dockerService.stopContainer(container.getId())) {
                        stoppedCount++;
                    }
                }
            }
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("stoppedCount", stoppedCount);
            response.put("message", "Stopped " + stoppedCount + " containers");
            
            log.info(" Stopped {} containers", stoppedCount);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to stop all containers: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error stopping all containers: " + e.getMessage()
            ));
        }
    }

    @DeleteMapping("/remove-stopped")
    public ResponseEntity<Map<String, Object>> removeStoppedContainers() {
        try {
            log.info(" Removing stopped containers...");
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            List<Container> containers = dockerService.listContainers();
            int removedCount = 0;
            
            for (Container container : containers) {
                if ("exited".equalsIgnoreCase(container.getState())) {
                    if (dockerService.removeContainer(container.getId())) {
                        removedCount++;
                    }
                }
            }
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("removedCount", removedCount);
            response.put("message", "Removed " + removedCount + " stopped containers");
            
            log.info(" Removed {} stopped containers", removedCount);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to remove stopped containers: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error removing stopped containers: " + e.getMessage()
            ));
        }
    }

    @DeleteMapping("/cleanup-images")
    public ResponseEntity<Map<String, Object>> cleanupUnusedImages() {
        try {
            log.info(" Cleaning up unused images...");
            
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            // For now, we'll return a placeholder since image cleanup is not implemented
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("clearedCount", 0);
            response.put("message", "Image cleanup not yet implemented");
            
            log.info(" Image cleanup placeholder response");
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to cleanup unused images: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error cleaning up unused images: " + e.getMessage()
            ));
        }
    }

    @PostMapping("/{id}/exec")
    public ResponseEntity<Map<String, Object>> executeCommand(@PathVariable String id, @RequestBody Map<String, String> request) {
        try {
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.internalServerError().body(Map.of(
                    "success", false,
                    "message", "Docker not ready"
                ));
            }

            String command = request.get("command");
            if (command == null || command.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Command is required"
                ));
            }

            log.info(" Executing command '{}' in container {}", command, id);
            
            String output = dockerService.executeCommand(id, command);
            
            Map<String, Object> response = new HashMap<>();
            response.put("success", true);
            response.put("output", output);
            response.put("message", "Command executed successfully");
            
            log.info(" Command executed successfully in container {}", id);
            return ResponseEntity.ok(response);
            
        } catch (Exception e) {
            log.error(" Failed to execute command in container {}: {}", id, e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error executing command: " + e.getMessage()
            ));
        }
    }
}
