package com.docker.setudockpk.controller;

import com.docker.setudockpk.model.CpuUsageDto;
import com.docker.setudockpk.service.CpuUsageService;
import com.docker.setudockpk.service.DockerApiService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Slf4j
@RestController
@RequestMapping("/api/cpu-usage")
@RequiredArgsConstructor
public class CpuUsageController {

    private final DockerApiService dockerApiService;
    private final CpuUsageService cpuUsageService;

    @GetMapping("/host")
    public ResponseEntity<CpuUsageDto> getHostCpu() {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.ok(new CpuUsageDto());
            }
            cpuUsageService.initializeDockerAfterSetup();
            CpuUsageDto dto = cpuUsageService.getHostCpuUsage(10);
            return ResponseEntity.ok(dto == null ? new CpuUsageDto() : dto);
        } catch (Exception e) {
            log.warn("host cpu usage failed: {}", e.getMessage());
            return ResponseEntity.ok(new CpuUsageDto());
        }
    }

    @GetMapping("/container/{id}")
    public ResponseEntity<com.docker.setudockpk.model.ContainerStatsDto> getContainerStats(@PathVariable("id") String id) {
        try {
            if (!dockerApiService.isDockerReady()) {
                return ResponseEntity.ok(new com.docker.setudockpk.model.ContainerStatsDto());
            }
            
            // Get container statistics including CPU, memory, and network data
            com.docker.setudockpk.model.ContainerStatsDto stats = dockerApiService.getContainerStatsDto(id);
            return ResponseEntity.ok(stats);
            
        } catch (Exception e) {
            log.warn("container stats failed: {}", e.getMessage());
            return ResponseEntity.ok(new com.docker.setudockpk.model.ContainerStatsDto());
        }
    }
}
