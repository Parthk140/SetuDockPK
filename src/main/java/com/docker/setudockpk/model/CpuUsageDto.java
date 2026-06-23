package com.docker.setudockpk.model;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

import java.util.Arrays;

@Getter
@Setter
@ToString
public class CpuUsageDto {
    private double totalUsage;        // Total CPU usage (0.0 - 1.0)
    private double[] perCoreUsage;    // Per-core usage (0.0 - 1.0) if available
    private Long timestamp;           // Unix timestamp (millis)
}

