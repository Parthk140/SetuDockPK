package com.docker.setudockpk.controller;

import com.docker.setudockpk.service.DockerApiService;
import com.docker.setudockpk.service.DockerLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class LogsController {

    private final DockerApiService dockerApiService;
    private final DockerLogService dockerLogService;

    /**
     * Return recent logs for a container as plain text.
     */
    @GetMapping(value = "/{id}", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> getRecentLogs(
            @PathVariable("id") String containerId,
            @RequestParam(name = "tail", defaultValue = "200") int tail
    ) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.ok("");
            }
            // Ensure client is initialized lazily
            dockerLogService.initializeDockerAfterSetup();
            int safeTail = Math.max(0, Math.min(tail, 5000));
            String logs = dockerLogService.readRecentLogs(containerId, safeTail);
            return ResponseEntity.ok(logs == null ? "" : logs);
        } catch (Exception e) {
            log.warn("Failed to read logs for {}: {}", containerId, e.getMessage());
            return ResponseEntity.ok("");
        }
    }
}



