package com.docker.setudockpk.model;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class IDELink {
    private String ide;
    private String filePath;
    private int lineNumber;
    private Integer column;
}
