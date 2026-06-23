package com.docker.setudockpk.model;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
public class ContainerStatsDto {
    private String containerId;
    private double cpuUsage;        // CPU usage (0.0 - 1.0)
    private long memoryUsage;       // Memory usage in bytes
    private long networkRx;         // Network received bytes
    private long networkTx;         // Network transmitted bytes
    private long timestamp;         // Unix timestamp (millis)
    
    public ContainerStatsDto() {
        this.timestamp = System.currentTimeMillis();
    }
    
    public ContainerStatsDto(String containerId, double cpuUsage, long memoryUsage, 
                           long networkRx, long networkTx) {
        this.containerId = containerId;
        this.cpuUsage = cpuUsage;
        this.memoryUsage = memoryUsage;
        this.networkRx = networkRx;
        this.networkTx = networkTx;
        this.timestamp = System.currentTimeMillis();
    }
}
