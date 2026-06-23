package com.docker.setudockpk.model;

import java.util.ArrayList;
import java.util.List;

public class ContainerDto {
    private String id;
    private String name;
    private String image;
    private String status;
    private List<String> ports;
    private String created;
    private String size;
    private String command;

    // Getters & setters
    public String getId() { return id; }
    public void setId(String id) { this.id = id; }
    
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    
    public String getImage() { return image; }
    public void setImage(String image) { this.image = image; }
    
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    
    public List<String> getPorts() { return ports; }
    public void setPorts(List<String> ports) { this.ports = ports; }
    
    public String getCreated() { return created; }
    public void setCreated(String created) { this.created = created; }
    
    public String getSize() { return size; }
    public void setSize(String size) { this.size = size; }
    
    public String getCommand() { return command; }
    public void setCommand(String command) { this.command = command; }

    // Static helper to convert Docker-Java Containers to our DTOs
    public static List<ContainerDto> fromApiContainers(List<com.github.dockerjava.api.model.Container> containers) {
        List<ContainerDto> dtos = new ArrayList<>();
        for (com.github.dockerjava.api.model.Container c : containers) {
            ContainerDto dto = new ContainerDto();
            dto.setId(c.getId());
            dto.setName(String.join(",", c.getNames()).replaceFirst("/", ""));
            dto.setImage(c.getImage());
            dto.setStatus(c.getState());
            
            // Convert created timestamp to readable format
            if (c.getCreated() != null) {
                dto.setCreated(new java.util.Date(c.getCreated() * 1000L).toString());
            } else {
                dto.setCreated("Unknown");
            }
            
            // Handle command
            String command = c.getCommand();
            if (command != null && !command.trim().isEmpty()) {
                dto.setCommand(command);
            } else {
                dto.setCommand("N/A");
            }
            
            // Container size is not directly available, use placeholder
            dto.setSize("N/A");
            
            // Extract port mappings using correct API
            List<String> portMappings = new ArrayList<>();
            if (c.getPorts() != null) {
                for (com.github.dockerjava.api.model.ContainerPort port : c.getPorts()) {
                    if (port.getPrivatePort() != null) {
                        if (port.getPublicPort() != null) {
                            portMappings.add(port.getPublicPort() + ":" + port.getPrivatePort() + "/" + port.getType());
                        } else {
                            portMappings.add(port.getPrivatePort() + "/" + port.getType());
                        }
                    }
                }
            }
            dto.setPorts(portMappings);
            
            dtos.add(dto);
        }
        return dtos;
    }
    
}