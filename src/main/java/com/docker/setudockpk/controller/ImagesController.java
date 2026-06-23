package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.ImageDto;
import com.docker.setudockpk.service.DockerApiService;
import com.github.dockerjava.api.model.Image;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/images")
public class ImagesController {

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
    public ResponseEntity<List<ImageDto>> listImages() {
        try {
            // Silent check - no logging for polling
            if (!dockerService.isDockerReady()) {
                return ResponseEntity.ok(List.of());
            }
            
            List<Image> images = dockerService.listImages();
            List<ImageDto> imageDtos = ImageDto.fromApiImages(images);
            
            return ResponseEntity.ok(imageDtos);
            
        } catch (Exception e) {
            log.error(" Failed to list images: {}", e.getMessage());
            return ResponseEntity.internalServerError().build();
        }
    }

    @PostMapping("/{id}/pull")
    public ResponseEntity<Map<String, Object>> pullImage(@PathVariable String id) {
        try {
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            boolean success = dockerService.pullImage(id);
            
            if (success) {
                log.info(" Image pulled successfully: {}", id);
                return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Image pulled successfully"
                ));
            } else {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Failed to pull image"
                ));
            }
            
        } catch (Exception e) {
            log.error(" Failed to pull image: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error pulling image: " + e.getMessage()
            ));
        }
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Map<String, Object>> removeImage(@PathVariable String id, 
                                                          @RequestParam(defaultValue = "false") boolean force) {
        try {
            if (!checkDockerReadyWithThrottledLogging()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Docker is not ready"
                ));
            }
            
            boolean success = dockerService.removeImage(id);
            
            if (success) {
                log.info(" Image removed successfully: {}", id);
                return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Image removed successfully"
                ));
            } else {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Failed to remove image"
                ));
            }
            
        } catch (Exception e) {
            log.error(" Failed to remove image: {}", e.getMessage());
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error removing image: " + e.getMessage()
            ));
        }
    }

    @DeleteMapping("/unused")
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
}
