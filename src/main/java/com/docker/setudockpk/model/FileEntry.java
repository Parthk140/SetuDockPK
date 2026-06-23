package com.docker.setudockpk.model;

import lombok.Getter;
import lombok.Setter;
import lombok.ToString;

@Getter
@Setter
@ToString
public class FileEntry {
    private String name;
    private String path;
    private boolean directory;
    private Long size; // Null for directories
    private String modified; // Modification date
    private String permissions; // File permissions
}
