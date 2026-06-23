package com.docker.setudockpk.model;

import java.util.ArrayList;
import java.util.Date;
import java.util.List;

public class ImageDto {
    private String id;
    private List<String> tags;
    private String size;
    private String created;
    private String parentId;
    private List<String> repoDigests;

    // Getters & setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    
    public List<String> getTags() { return tags; }
    public void setTags(List<String> tags) { this.tags = tags; }
    
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    
    public String getCreated() { return created; }
    public void setCreated(String created) { this.created = created; }
    
    public String getParentId() { return parentId; }
    public void setParentId(String parentId) { this.parentId = parentId; }
    
    public List<String> getRepoDigests() { return repoDigests; }
    public void setRepoDigests(List<String> repoDigests) { this.repoDigests = repoDigests; }

    // Static helper to convert Docker-Java Images to our DTOs
    public static List<ImageDto> fromApiImages(List<com.github.dockerjava.api.model.Image> images) {
        List<ImageDto> dtos = new ArrayList<>();
        for (com.github.dockerjava.api.model.Image img : images) {
            ImageDto dto = new ImageDto();
            dto.setId(img.getId());
            
            // Convert tags
            if (img.getRepoTags() != null) {
                dto.setTags(List.of(img.getRepoTags()));
            } else {
                dto.setTags(List.of("<none>:<none>"));
            }
            
            // Convert size
            if (img.getSize() != null) {
                dto.setSize(formatSize(img.getSize()));
            } else {
                dto.setSize("Unknown");
            }
            
            // Convert created timestamp to readable format
            if (img.getCreated() != null) {
                dto.setCreated(new Date(img.getCreated() * 1000L).toString());
            } else {
                dto.setCreated("Unknown");
            }
            
            // Set parent ID
            if (img.getParentId() != null) {
                dto.setParentId(img.getParentId());
            } else {
                dto.setParentId("None");
            }
            
            // Convert repo digests
            if (img.getRepoDigests() != null) {
                dto.setRepoDigests(List.of(img.getRepoDigests()));
            } else {
                dto.setRepoDigests(List.of());
            }
            
            dtos.add(dto);
        }
        return dtos;
    }
    
    private static String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        int exp = (int) (Math.log(bytes) / Math.log(1024));
        String pre = "KMGTPE".charAt(exp-1) + "";
        return String.format("%.1f %sB", bytes / Math.pow(1024, exp), pre);
    }
}
